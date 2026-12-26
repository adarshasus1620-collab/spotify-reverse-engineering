package com.tgknight.privatemusic

import android.os.Bundle
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import com.tgknight.privatemusic.feature.navigation.AppViewModel
import com.tgknight.privatemusic.feature.navigation.PrivateMusicApp

class MainActivity : ComponentActivity() {
    private val appViewModel by lazy { ViewModelProvider(this)[AppViewModel::class.java] }
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) appViewModel.playback.background()
        }
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(this, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onResume() {
        super.onResume()
        appViewModel.playback.foreground()
        (application as PrivateMusicApplication).imports.refresh()
    }

    override fun onPause() {
        appViewModel.playback.checkpoint()
        super.onPause()
    }

    override fun onStop() {
        if (!isChangingConfigurations) appViewModel.playback.background()
        unregisterReceiver(screenOff)
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Keep the branded starting window out of the Compose content background.
        setTheme(R.style.Theme_PrivateMusic)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        setContent {
            PrivateMusicApp(appViewModel) { darkTheme ->
                bars.isAppearanceLightStatusBars = !darkTheme
                bars.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
}
