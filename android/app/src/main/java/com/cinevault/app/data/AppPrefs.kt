package com.cinevault.app.data

import android.content.Context

class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("cinevault_native_prefs", Context.MODE_PRIVATE)

    var refreshRateMode: String
        get() = prefs.getString("refresh_rate_mode", "auto") ?: "auto"
        set(value) = prefs.edit().putString("refresh_rate_mode", value).apply()

    var dailyReminderEnabled: Boolean
        get() = prefs.getBoolean("daily_reminder_enabled", false)
        set(value) = prefs.edit().putBoolean("daily_reminder_enabled", value).apply()

    var notificationsEnabled: Boolean
        get() = prefs.getBoolean("notifications_enabled", true)
        set(value) = prefs.edit().putBoolean("notifications_enabled", value).apply()

    var pendingGoogleState: String
        get() = prefs.getString("pending_google_state", "") ?: ""
        set(value) = prefs.edit().putString("pending_google_state", value).apply()
}
