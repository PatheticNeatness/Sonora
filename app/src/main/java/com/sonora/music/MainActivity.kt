package com.sonora.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.sonora.music.ui.TaktRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        (application as TaktApp).container.prefs.syncAutoTheme()
        enableEdgeToEdge()
        setContent {
            TaktRoot()
        }
    }

    override fun onResume() {
        super.onResume()
        (application as TaktApp).container.prefs.syncAutoTheme()
    }
}
