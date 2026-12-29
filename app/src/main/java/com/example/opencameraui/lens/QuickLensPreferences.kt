package com.example.opencameraui.lens

import android.content.Context
import android.preference.PreferenceManager

/**
 * Stores which physical rear lenses should appear as quick-select buttons, in display order.
 * A missing entry means "use all lenses"; an explicitly empty list means "show none".
 */
class QuickLensPreferences(context: Context) {
    private val preferences = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)

    /** Returns null when the user has never assigned quick lenses for this logical camera. */
    fun getSavedIds(logicalCameraId: String): List<String>? {
        val key = key(logicalCameraId)
        if (!preferences.contains(key)) return null
        val raw = preferences.getString(key, "").orEmpty()
        return if (raw.isEmpty()) emptyList() else raw.split(SEPARATOR).filter { it.isNotBlank() }
    }

    fun saveIds(logicalCameraId: String, physicalIds: List<String>) {
        preferences.edit()
            .putString(key(logicalCameraId), physicalIds.joinToString(SEPARATOR))
            .apply()
    }

    fun clear(logicalCameraId: String) {
        preferences.edit().remove(key(logicalCameraId)).apply()
    }

    private fun key(logicalCameraId: String): String = "quick_back_lenses_$logicalCameraId"

    private companion object {
        const val SEPARATOR = "\u001F"
    }
}
