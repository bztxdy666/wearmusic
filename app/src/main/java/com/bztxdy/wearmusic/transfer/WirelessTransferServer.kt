package com.bztxdy.wearmusic.transfer

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import com.bztxdy.wearmusic.lyrics.PublicLyricsAccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.Collections
import java.util.Locale

/** 无线传歌（局域网网页上传）的界面状态。 */
data class TransferState(
    val running: Boolean = false,
    val port: Int = 0,
    /** 手表可被访问的 IPv4 地址（wlan 优先）；为空表示手表当前没连 Wi-Fi。 */
    val addresses: List<String> = emptyList(),
    /** 本次开启服务后通过网页收到的文件名（最新在后，最多保留 20 个）。 */
    val savedFiles: List<String> = emptyList(),
    val lastMessage: String? = null,
    val hasStorageAccess: Boolean = false,
)

/**
 * 无线传歌：在手表上起一个轻量 HTTP 服务（纯 JDK ServerSocket，无第三方依赖），
 * 手机连同一个 Wi-Fi 后用浏览器打开 `http://手表IP:端口`，选文件上传即可。
 *
 * - 页面由 [PAGE_HTML] 提供：选中文件后 JS 用 fetch 逐个 POST 到 `/upload?name=文件名`（原始字节，不用解析 multipart）
 * - 音频（mp3/flac/m4a/aac/ogg/wav/opus）和歌词（.lrc/.txt）保存到共享存储的 `/sdcard/Music/`
 *   （需要「所有文件访问权限」，与读取音乐文件夹歌词用的是同一个权限）
 * - 音频保存后触发媒体扫描并通知界面刷新歌曲列表；歌词与歌曲同名同目录即可自动匹配
 */
class WirelessTransferServer(
    private val context: Context,
    private val onFilesChanged: () -> Unit,
) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(TransferState())
    val state: StateFlow<TransferState> = _state.asStateFlow()

    private var job: Job? = null
    private var serverSocket: ServerSocket? = null
    @Volatile private var running = false
    private val savedNames = mutableListOf<String>()

    /** 启动服务（已经在运行则不重复启动，只刷新状态）。 */
    fun start(scope: CoroutineScope) {
        if (running) {
            _state.value = _state.value.copy(hasStorageAccess = PublicLyricsAccess.hasAccess(appContext))
            return
        }
        running = true
        savedNames.clear()
        job = scope.launch(Dispatchers.IO) {
            try {
                val socket = bindPort() ?: throw IOException("端口 8080–8090 都被占用了")
                serverSocket = socket
                _state.value = TransferState(
                    running = true,
                    port = socket.localPort,
                    addresses = localIpv4Addresses(),
                    hasStorageAccess = PublicLyricsAccess.hasAccess(appContext),
                )
                while (isActive && running) {
                    val client = try {
                        socket.accept()
                    } catch (e: Exception) {
                        break
                    }
                    launch(Dispatchers.IO) { handleClient(client) }
                }
            } catch (e: Exception) {
                running = false
                _state.value = _state.value.copy(
                    running = false,
                    lastMessage = "启动失败：${e.message ?: "未知错误"}",
                )
            }
        }
    }

    /** 停止服务并关闭端口。 */
    fun stop() {
        running = false
        job?.cancel()
        job = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        _state.value = _state.value.copy(running = false)
    }

    /** 重启服务（用于刷新 IP 地址 / 端口状态）。 */
    fun restart(scope: CoroutineScope) {
        stop()
        start(scope)
    }

    private fun bindPort(): ServerSocket? {
        for (port in PORT_START..PORT_END) {
            try {
                val socket = ServerSocket()
                socket.reuseAddress = true
                socket.bind(InetSocketAddress("0.0.0.0", port))
                return socket
            } catch (_: Exception) {
                continue
            }
        }
        return null
    }

    /** 手表当前的局域网 IPv4 地址，wlan / wifi 网卡排前面。 */
    private fun localIpv4Addresses(): List<String> {
        val result = mutableListOf<Pair<Int, String>>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList<String>()
            for (ni in Collections.list(interfaces)) {
                if (!ni.isUp || ni.isLoopback) continue
                val priority = if (ni.name.lowercase(Locale.US).startsWith("wlan")) 0 else 1
                for (addr in Collections.list(ni.inetAddresses)) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        addr.hostAddress?.let { result += priority to it }
                    }
                }
            }
        }
        return result.sortedBy { it.first }.map { it.second }.distinct()
    }

    private fun handleClient(socket: Socket) {
        runCatching {
            socket.use { s ->
                s.soTimeout = 15_000
                val input = BufferedInputStream(s.getInputStream())
                val output = s.getOutputStream()
                val headerBytes = readHeaders(input) ?: return@use
                val lines = String(headerBytes, Charsets.ISO_8859_1).split("\r\n")
                val parts = lines.firstOrNull()?.split(" ") ?: return@use
                if (parts.size < 2) return@use
                val method = parts[0]
                val target = parts[1]
                val headers = HashMap<String, String>()
                for (i in 1 until lines.size) {
                    val line = lines[i]
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        headers[line.substring(0, colon).trim().lowercase(Locale.US)] =
                            line.substring(colon + 1).trim()
                    }
                }
                when {
                    method == "GET" && (target == "/" || target.startsWith("/?")) ->
                        respond(output, "200 OK", "text/html; charset=utf-8", PAGE_HTML.toByteArray(Charsets.UTF_8))

                    method == "POST" && target.startsWith("/upload") -> {
                        val nameParam = target.substringAfter("name=", "").substringBefore("&")
                        val rawName = runCatching { URLDecoder.decode(nameParam, "UTF-8") }.getOrDefault("")
                        val length = headers["content-length"]?.toLongOrNull() ?: -1L
                        handleUpload(input, output, rawName, length)
                    }

                    method == "OPTIONS" -> respond(output, "204 No Content", "text/plain", ByteArray(0))
                    else -> respond(output, "404 Not Found", "text/plain; charset=utf-8", "Not Found".toByteArray())
                }
            }
        }
    }

    private fun handleUpload(input: InputStream, output: OutputStream, rawName: String, length: Long) {
        if (!PublicLyricsAccess.hasAccess(appContext)) {
            _state.value = _state.value.copy(hasStorageAccess = false)
            respond(output, "403 Forbidden", "text/plain; charset=utf-8", "手表还没有开启「所有文件访问权限」，请先在手表应用里授权".toByteArray(Charsets.UTF_8))
            return
        }
        val name = rawName.substringAfterLast('/').substringAfterLast('\\').trim()
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        if (name.isEmpty() || name == "." || name == ".." || name.contains('\u0000')) {
            respond(output, "400 Bad Request", "text/plain; charset=utf-8", "文件名无效".toByteArray(Charsets.UTF_8))
            return
        }
        if (ext !in ALLOWED_EXTENSIONS) {
            respond(output, "415 Unsupported Media Type", "text/plain; charset=utf-8", "不支持的文件类型（支持 mp3/flac/m4a/aac/ogg/wav/opus/lrc/txt）".toByteArray(Charsets.UTF_8))
            return
        }
        if (length < 0L || length > MAX_FILE_BYTES) {
            respond(output, "413 Payload Too Large", "text/plain; charset=utf-8", "文件大小无效或超过 300MB".toByteArray(Charsets.UTF_8))
            return
        }
        val dir = File(Environment.getExternalStorageDirectory(), "Music")
        if (!dir.exists() && !dir.mkdirs()) {
            respond(output, "500 Internal Server Error", "text/plain; charset=utf-8", "无法创建 Music 文件夹".toByteArray(Charsets.UTF_8))
            return
        }
        val target = File(dir, name)
        try {
            var remaining = length
            val buffer = ByteArray(64 * 1024)
            target.outputStream().use { out ->
                while (remaining > 0L) {
                    val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                    val read = input.read(buffer, 0, toRead)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    remaining -= read
                }
            }
            if (ext in AUDIO_EXTENSIONS) {
                MediaScannerConnection.scanFile(appContext, arrayOf(target.absolutePath), null, null)
            }
            synchronized(savedNames) {
                savedNames.remove(name)
                savedNames += name
                while (savedNames.size > MAX_SAVED_NAMES) savedNames.removeAt(0)
            }
            _state.value = _state.value.copy(
                savedFiles = synchronized(savedNames) { savedNames.toList() },
                lastMessage = "已接收：$name",
                hasStorageAccess = true,
            )
            respond(output, "200 OK", "text/plain; charset=utf-8", "OK".toByteArray(Charsets.UTF_8))
            runCatching { onFilesChanged() }
        } catch (e: Exception) {
            runCatching { target.delete() }
            runCatching {
                respond(output, "500 Internal Server Error", "text/plain; charset=utf-8", "保存失败：${e.message}".toByteArray(Charsets.UTF_8))
            }
        }
    }

    /** 读取到 \r\n\r\n 为止的请求头（逐字节读，不会多读请求体）。 */
    private fun readHeaders(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        var state = 0
        while (out.size() < MAX_HEADER_BYTES) {
            val b = input.read()
            if (b < 0) return if (out.size() == 0) null else out.toByteArray()
            out.write(b)
            state = when {
                b == '\r'.code && (state == 0 || state == 2) -> state + 1
                b == '\n'.code && (state == 1 || state == 3) -> state + 1
                else -> if (b == '\r'.code) 1 else 0
            }
            if (state == 4) {
                val bytes = out.toByteArray()
                return bytes.copyOfRange(0, bytes.size - 4)
            }
        }
        return null
    }

    private fun respond(output: OutputStream, status: String, contentType: String, body: ByteArray) {
        val header = buildString {
            append("HTTP/1.1 ").append(status).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(body.size).append("\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(Charsets.ISO_8859_1))
        if (body.isNotEmpty()) output.write(body)
        output.flush()
    }

    companion object {
        private const val PORT_START = 8080
        private const val PORT_END = 8090
        private const val MAX_HEADER_BYTES = 32 * 1024
        private const val MAX_FILE_BYTES = 300L * 1024 * 1024
        private const val MAX_SAVED_NAMES = 20
        private val AUDIO_EXTENSIONS = setOf("mp3", "flac", "m4a", "aac", "ogg", "wav", "opus")
        private val ALLOWED_EXTENSIONS = AUDIO_EXTENSIONS + setOf("lrc", "txt")

        private val PAGE_HTML = """
<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>腕上音乐 · 无线传歌</title>
<style>
body{margin:0;padding:20px 16px 40px;background:#120d1d;color:#f2ecff;font-family:system-ui,-apple-system,"PingFang SC","Microsoft YaHei",sans-serif}
h1{font-size:22px;margin:0 0 4px;color:#d0bcff}
.sub{color:#b7abc9;font-size:13px;margin:0 0 18px;line-height:1.5}
.pick{display:block;text-align:center;background:#d0bcff;color:#2b1b4d;font-weight:600;padding:14px;border-radius:999px;margin:0 0 14px;cursor:pointer}
input[type=file]{display:none}
.row{padding:10px 12px;border-radius:14px;background:#241b36;margin-bottom:8px;font-size:14px;word-break:break-all;color:#d9d0ea}
.row.ok{background:#2a2140;color:#b9f6ca}
.row.err{background:#3a1f2a;color:#ffb4ab}
.tip{margin-top:18px;color:#b7abc9;font-size:12px;line-height:1.6}
</style>
</head>
<body>
<h1>腕上音乐 · 无线传歌</h1>
<p class="sub">选择歌曲（mp3 / flac / m4a / aac / ogg / wav / opus）或歌词（.lrc / .txt）上传到手表 /sdcard/Music/，歌词和歌曲同名即可自动匹配。</p>
<label class="pick" for="f">选择歌曲 / 歌词文件</label>
<input id="f" type="file" multiple accept=".mp3,.flac,.m4a,.aac,.ogg,.wav,.opus,.lrc,.txt">
<div id="list"></div>
<p class="tip">传完后回到手表，歌曲列表会自动刷新；同名 .lrc 歌词会自动匹配到对应的歌。</p>
<script>
const pick=document.getElementById('f'), list=document.getElementById('list');
pick.addEventListener('change', async()=>{
  const files=Array.from(pick.files||[]);
  for(const file of files){
    const row=document.createElement('div');
    row.className='row';
    row.textContent='上传中：'+file.name+' …';
    list.appendChild(row);
    try{
      const r=await fetch('/upload?name='+encodeURIComponent(file.name),{method:'POST',headers:{'Content-Type':'application/octet-stream'},body:file});
      const t=await r.text();
      if(r.ok){ row.className='row ok'; row.textContent='✓ '+file.name; }
      else { row.className='row err'; row.textContent='✗ '+file.name+'：'+t; }
    }catch(e){
      row.className='row err'; row.textContent='✗ '+file.name+'：'+e;
    }
  }
  pick.value='';
});
</script>
</body>
</html>
""".trimIndent()
    }
}
