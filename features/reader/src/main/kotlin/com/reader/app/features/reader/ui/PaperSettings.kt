package com.reader.app.features.reader.ui

import android.content.SharedPreferences

internal data class PaperSettings(
    val sounds: Boolean = false,
    val haptics: Boolean = true,
    val edges: Boolean = true,
) {
    fun save(preferences: SharedPreferences) {
        preferences.edit()
            .putBoolean("page_sounds", sounds)
            .putBoolean("page_haptics", haptics)
            .putBoolean("page_edges", edges)
            .apply()
    }

    companion object {
        fun read(preferences: SharedPreferences): PaperSettings {
            val defaults = PaperSettings()
            return PaperSettings(
                sounds = preferences.getBoolean("page_sounds", defaults.sounds),
                haptics = preferences.getBoolean("page_haptics", defaults.haptics),
                edges = preferences.getBoolean("page_edges", defaults.edges),
            )
        }
    }
}
