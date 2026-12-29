package com.github.ljarka.meshpic.core.radio

import android.content.SharedPreferences
import androidx.core.content.edit

/** The last radio, kept across restarts. */
internal interface RadioMemory {
    var address: String?
    var paused: Boolean
}

internal class PreferencesRadioMemory(private val preferences: SharedPreferences) : RadioMemory {
    override var address: String?
        get() = preferences.getString("address", null)
        set(value) = preferences.edit { putString("address", value) }

    override var paused: Boolean
        get() = preferences.getBoolean("paused", false)
        set(value) = preferences.edit { putBoolean("paused", value) }
}
