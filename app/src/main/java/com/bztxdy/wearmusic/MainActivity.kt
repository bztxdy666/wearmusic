package com.bztxdy.wearmusic

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.bztxdy.wearmusic.ui.MusicApp
import com.bztxdy.wearmusic.ui.theme.WearMusicTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MusicViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            WearMusicTheme {
                MusicApp(viewModel)
            }
        }
    }
}
