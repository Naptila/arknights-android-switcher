package me.naptila.arkswitch.core

import android.content.Context

class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("arkswitch_prefs", Context.MODE_PRIVATE)

    var suspendInactive: Boolean
        get() = prefs.getBoolean(KEY_SUSPEND_INACTIVE, false)
        set(value) = prefs.edit().putBoolean(KEY_SUSPEND_INACTIVE, value).apply()

    var autoLaunchAfterSwitch: Boolean
        get() = prefs.getBoolean(KEY_AUTO_LAUNCH, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_LAUNCH, value).apply()

    var lastKnownActive: ServerTarget?
        get() = ServerTarget.fromId(prefs.getString(KEY_LAST_ACTIVE, null))
        set(value) = prefs.edit().putString(KEY_LAST_ACTIVE, value?.id).apply()

    companion object {
        private const val KEY_SUSPEND_INACTIVE = "suspend_inactive"
        private const val KEY_AUTO_LAUNCH = "auto_launch"
        private const val KEY_LAST_ACTIVE = "last_active"
    }
}
