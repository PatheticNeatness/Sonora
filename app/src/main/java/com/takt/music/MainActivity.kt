package com.takt.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.takt.music.ui.TaktRoot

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
        val downloads = (application as TaktApp).container.downloads
        lifecycleScope.launch {
            downloads.indexReady.first { it }
            if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) downloads.resumePending()
        }
        (application as TaktApp).container.prefs.syncAutoTheme()
    }
}
