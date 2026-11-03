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

    companion object {
        const val EXTRA_SOURCE = "qingban_source"
        private const val KEY_STACK = "nav_stack"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installSplashScreen()
        enableEdgeToEdge()
        val app = application as App
        val restored = savedInstanceState?.getString(KEY_STACK)?.let(RouteCodec::decode).orEmpty()
        nav = Navigator(app.api, app.prefs, applicationContext, restored.ifEmpty { listOf(Route.Home) })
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

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_STACK, RouteCodec.encode(nav.stack.map { it.route }))
    }

    override fun onDestroy() {
        if (::nav.isInitialized) nav.dispose()
        super.onDestroy()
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
