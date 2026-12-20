package com.igtimer.gray

import android.content.Context

class Prefs(ctx: Context) {
    private val p = ctx.getSharedPreferences("iggray", Context.MODE_PRIVATE)

    var limitMinutes: Int
        get() = p.getInt("limit", 30)
        set(v) = p.edit().putInt("limit", v).apply()

    var enabled: Boolean
        get() = p.getBoolean("enabled", false)
        set(v) = p.edit().putBoolean("enabled", v).apply()

    /** Curbox'taki gri tonlama grubunun id'si. Bos ise Instagram iceren grup otomatik secilir. */
    var groupId: String
        get() = p.getString("group", "") ?: ""
        set(v) = p.edit().putString("group", v).apply()

    var status: String
        get() = p.getString("status", "Henuz calismadi") ?: ""
        set(v) = p.edit().putString("status", v).apply()
}
