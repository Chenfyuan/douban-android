package com.tavi.douban

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.tavi.douban.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installSplashScreen()
        enableEdgeToEdge()
        val app = application as App
        val nav = Navigator(app.api, app.prefs, applicationContext)
        setContent {
            AppTheme(app.prefs.themeMode, app.prefs.dynamicColor) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    PredictiveNavHost(nav) { e -> RouteContent(nav, e) }
                }
            }
        }
    }
}
