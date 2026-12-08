package org.vaachak.study.core

import android.content.Context

/** Private, profile-scoped display settings; no document text or reading positions. */
internal class EpubDisplayPreferences(context: Context, profile: String) {
    private val prefs = context.getSharedPreferences("study-epub-display-v1", Context.MODE_PRIVATE)
    private val key = ProfileRules.id(profile)
    fun read(): HybridAppearance = prefs.getString(key, null)?.let(EpubDisplayCodec::decode) ?: HybridAppearance()
    fun write(value: HybridAppearance) {
        check(prefs.edit().putString(key, EpubDisplayCodec.encode(value)).commit()) { "Display settings not saved" }
    }
}
