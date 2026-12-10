package org.vaachak.study.core.vault

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.core.content.ContextCompat
import java.util.UUID

/** Main-thread Activity adapter; no note data, persisted state or Activity reference is retained. */
class VaultActivityLifecycle(
    context: Context,
    private val lifecycle: VaultLifecycle,
    private val activeProfile: () -> String?,
) {
    private val app = context.applicationContext
    private val power = app.getSystemService(PowerManager::class.java)
    private val keyguard = app.getSystemService(KeyguardManager::class.java)
    private var resumed = false
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action in SCREEN_EVENTS) lifecycle.leaveProtected()
        }
    }

    fun resume(focused: Boolean) {
        if (!resumed) {
            val filter = IntentFilter().apply { SCREEN_EVENTS.forEach { addAction(it) } }
            // The receiver only revokes leases; it never grants access from intent data.
            ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            resumed = true
        }
        focusChanged(focused)
    }

    fun focusChanged(focused: Boolean) {
        if (resumed && focused) lifecycle.foreground(::eligibility) else lifecycle.background()
    }

    fun pause() {
        try {
            lifecycle.background()
        } finally {
            if (resumed) {
                resumed = false
                app.unregisterReceiver(receiver)
            }
        }
    }

    private fun eligibility(): VaultEligibility = VaultEligibility(
        activeProfile()?.let { runCatching { UUID.fromString(it) }.getOrNull() },
        true,
        power?.isInteractive == true,
        keyguard?.let { it.isDeviceLocked || it.isKeyguardLocked } ?: true,
    )

    private companion object {
        val SCREEN_EVENTS = setOf(Intent.ACTION_SCREEN_OFF, Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT)
    }
}
