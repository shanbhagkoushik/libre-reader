package com.reader.app.features.reader.ui

import android.content.SharedPreferences

internal data class PaperSettings(
    val haptics: Boolean = true,
) {
    fun save(preferences: SharedPreferences) {
        preferences.edit()
            .putBoolean("page_haptics", haptics)
            .apply()
    }

    companion object {
        fun read(preferences: SharedPreferences): PaperSettings {
            val defaults = PaperSettings()
            return PaperSettings(
                haptics = preferences.getBoolean("page_haptics", defaults.haptics),
            )
        }
    }
}
