package com.tavi.douban

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.tavi.douban.data.Stats
import com.tavi.douban.ui.*

class MainActivity : ComponentActivity() {
    private lateinit var nav: Navigator

    companion object { const val EXTRA_SOURCE = "qingban_source" }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installSplashScreen()
        enableEdgeToEdge()
        val app = application as App
        nav = Navigator(app.api, app.prefs, applicationContext)
        app.prefs.recordOncePerDay(Stats.OPEN)
        if (savedInstanceState == null) handle(intent)
        setContent {
            AppTheme(app.prefs.themeMode, app.prefs.dynamicColor) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    PredictiveNavHost(nav) { e -> RouteContent(nav, e) }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        i ?: return
        val text = when (i.action) {
            Intent.ACTION_VIEW -> i.dataString
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        } ?: return
        runCatching { nav.handleIncoming(text, i.getStringExtra(EXTRA_SOURCE) ?: "deeplink") }
    }
}
