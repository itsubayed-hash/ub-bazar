package com.ub.bazar

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.ub.bazar.data.AppSettings
import com.ub.bazar.data.LocaleStore
import com.ub.bazar.reminders.Notifications
import com.ub.bazar.ui.UbBazarRoot
import com.ub.bazar.ui.theme.UbBazarTheme
import java.util.Locale

class MainActivity : ComponentActivity() {

    /** Applies the language chosen in Settings before anything is drawn. */
    override fun attachBaseContext(newBase: Context) {
        val locale = Locale.forLanguageTag(LocaleStore.load(newBase))
        Locale.setDefault(locale)
        val config = Configuration(newBase.resources.configuration)
        config.setLocale(locale)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        val container = (application as UbBazarApp).container
        val startTab = intent?.getIntExtra(Notifications.EXTRA_OPEN_TAB, -1) ?: -1
        setContent {
            val settings by container.settings.settings.collectAsState(initial = AppSettings())
            UbBazarTheme(settings.theme) {
                UbBazarRoot(startTab = startTab)
            }
        }
    }
}
