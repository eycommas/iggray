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

    /** Kullanicinin listeden sectigi Curbox gri tonlama grubunun id'si. */
    var groupId: String
        get() = p.getString("group", "") ?: ""
        set(v) = p.edit().putString("group", v).apply()

    /** Limit dolana kadar ACIK tutulacak grup (istege bagli, ornegin "Instagram haric hepsi gri"). */
    var beforeGroupId: String
        get() = p.getString("beforeGroup", "") ?: ""
        set(v) = p.edit().putString("beforeGroup", v).apply()

    var beforeGroupName: String
        get() = p.getString("beforeGroupName", "") ?: ""
        set(v) = p.edit().putString("beforeGroupName", v).apply()

    var groupName: String
        get() = p.getString("groupName", "") ?: ""
        set(v) = p.edit().putString("groupName", v).apply()

    var status: String
        get() = p.getString("status", "Henuz calismadi") ?: ""
        set(v) = p.edit().putString("status", v).apply()
}
