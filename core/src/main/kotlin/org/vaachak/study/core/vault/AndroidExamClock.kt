package org.vaachak.study.core.vault

import android.content.Context
import android.os.SystemClock
import android.provider.Settings

/** A reboot or unavailable boot counter cannot silently grant more time. */
class AndroidExamClock(context: Context) : ExamClock {
    private val resolver = context.applicationContext.contentResolver
    override fun now(): ExamMoment {
        val boot = try { Settings.Global.getInt(resolver, Settings.Global.BOOT_COUNT, -1) }
        catch (_: SecurityException) { -1 }
        return ExamMoment(System.currentTimeMillis(), SystemClock.elapsedRealtime(), boot)
    }
}
