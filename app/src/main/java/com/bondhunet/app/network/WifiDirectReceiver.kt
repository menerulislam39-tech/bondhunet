package com.bondhunet.app.network

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Manifest-registered receiver for Wi-Fi Direct broadcasts.
 * The in-app [WifiDirectManager] does the real work; this receiver exists
 * so the system can wake the app's declared component, and it simply
 * forwards to nothing — all handling is in WifiDirectManager's own receiver.
 * Kept minimal and side-effect free.
 */
class WifiDirectReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // No-op: WifiDirectManager registers its own runtime receiver while
        // the app is alive. Manifest receivers cannot safely touch P2P state
        // without the app's channel, so nothing is faked here.
        @Suppress("UNUSED_VARIABLE")
        val action = intent.action
    }
}
