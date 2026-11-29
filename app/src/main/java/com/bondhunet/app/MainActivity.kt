package com.bondhunet.app

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import com.bondhunet.app.data.AppPreferences
import com.bondhunet.app.network.MeshService
import com.bondhunet.app.security.PermissionHelper
import com.bondhunet.app.ui.components.LockScreen
import com.bondhunet.app.ui.navigation.BondhuNetNavHost
import com.bondhunet.app.ui.theme.BondhuNetTheme
import java.util.Locale

/**
 * Single activity. Responsibilities:
 * - apply the saved language (bn/en) at runtime via attachBaseContext,
 * - show the PIN lock screen when a PIN is set and the session is locked,
 * - start the mesh service + location sharing when enabled,
 * - host the Compose navigation.
 */
class MainActivity : FragmentActivity() {

    private lateinit var app: BondhuNetApp
    private lateinit var prefs: AppPreferences
    private var unlocked by mutableStateOf(false)

    override fun attachBaseContext(newBase: Context) {
        val lang = AppPreferences(newBase).language
        super.attachBaseContext(wrapLocale(newBase, lang))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as BondhuNetApp
        prefs = app.prefs
        unlocked = !app.pinLock.isLockEnabled

        // Ask for runtime permissions once, on first launch (location,
        // notifications, mic, camera, Bluetooth, media). Background
        // location is deliberately NOT in this batch — Android requires it
        // to be requested separately, only after fine location is granted
        // (see LiveMapScreen). The result is ignored here; the user can
        // grant missing permissions later from the Privacy screen.
        if (!prefs.permissionsAsked) {
            val permissionLauncher = registerForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { /* no-op */ }
            permissionLauncher.launch(PermissionHelper.allRuntimePermissions())
            prefs.permissionsAsked = true
        }

        // Offline mesh transport runs while the app is alive.
        MeshService.start(this)

        setContent {
            BondhuNetTheme(themeMode = prefs.themeMode) {
                if (unlocked) {
                    BondhuNetNavHost(
                        app = app,
                        onLanguageChanged = { lang ->
                            prefs.language = lang
                            recreate()
                        }
                    )
                } else {
                    LockScreen(
                        app = app,
                        activity = this,
                        onUnlocked = { unlocked = true }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            // Keep the mesh service running in the background so queued
            // messages can still be relayed; the user stops it from Settings
            // by force-stopping the app. (Foreground services are stopped by
            // the system when the app is swiped away only if not sticky.)
        }
    }

    companion object {
        fun wrapLocale(context: Context, lang: String): Context {
            val locale = Locale(lang)
            Locale.setDefault(locale)
            val config = Configuration(context.resources.configuration)
            config.setLocale(locale)
            config.setLayoutDirection(locale)
            return context.createConfigurationContext(config)
        }
    }
}
