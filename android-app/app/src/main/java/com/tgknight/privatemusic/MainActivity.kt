package com.tgknight.privatemusic

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import com.tgknight.privatemusic.feature.navigation.AppViewModel
import com.tgknight.privatemusic.feature.navigation.PrivateMusicApp

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        (application as PrivateMusicApplication).imports.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Keep the branded starting window out of the Compose content background.
        setTheme(R.style.Theme_PrivateMusic)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appViewModel = ViewModelProvider(this)[AppViewModel::class.java]
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        setContent {
            PrivateMusicApp(appViewModel) { darkTheme ->
                bars.isAppearanceLightStatusBars = !darkTheme
                bars.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
}
