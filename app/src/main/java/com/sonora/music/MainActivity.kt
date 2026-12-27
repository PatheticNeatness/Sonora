package com.sonora.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.sonora.music.ui.SonoraRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        (application as SonoraApp).container.prefs.syncAutoTheme()
        enableEdgeToEdge()
        setContent {
            SonoraRoot()
        }
    }

    override fun onResume() {
        super.onResume()
        (application as SonoraApp).container.prefs.syncAutoTheme()
    }
}
