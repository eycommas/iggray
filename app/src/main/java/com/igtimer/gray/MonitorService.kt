package com.igtimer.gray

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.ServiceInfo
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import neth.iecal.curbox.api.ICurboxApi

class MonitorService : Service() {

    private lateinit var prefs: Prefs
    private lateinit var thread: HandlerThread
    private lateinit var handler: Handler

    @Volatile private var api: ICurboxApi? = null
    @Volatile private var binding = false
    private var lastApplied: Boolean? = null
    private var lastApplyAt = 0L

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            api = ICurboxApi.Stub.asInterface(service)
            binding = false
            lastApplied = null // yeniden baglaninca durumu tekrar uygula
        }

        override fun onServiceDisconnected(name: ComponentName) {
            api = null
            lastApplied = null
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            try {
                poll()
            } catch (t: Throwable) {
                prefs.status = "Hata: ${t.javaClass.simpleName}: ${t.message}"
            }
            handler.postDelayed(this, 30_000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        thread = HandlerThread("iggray").also { it.start() }
        handler = Handler(thread.looper)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, buildNotification("Basliyor..."), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        handler.removeCallbacks(tick)
        handler.post(tick)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        // Servis durunca grayscale'i kapat ki gri takili kalmasin
        try {
            val id = prefs.groupId
            val bid = prefs.beforeGroupId
            // Durunca normal duruma don: normal grup acik, limit grubu kapali
            if (bid.isNotEmpty() && bid != id) setGray(bid, true)
            if (id.isNotEmpty()) setGray(id, false)
        } catch (_: Throwable) {
        }
        try { unbindService(conn) } catch (_: Throwable) {}
        thread.quitSafely()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun bindCurbox() {
        if (binding) return
        val probe = Intent("neth.iecal.curbox.api.BIND")
        val info = packageManager.resolveService(probe, 0) ?: run {
            prefs.status = "Curbox bulunamadi / API kapali"
            return
        }
        val intent = Intent("neth.iecal.curbox.api.BIND").setPackage(info.serviceInfo.packageName)
        binding = bindService(intent, conn, Context.BIND_AUTO_CREATE)
        if (!binding) prefs.status = "Curbox API'ye baglanilamadi"
    }

    private fun poll() {
        val a = api
        if (a == null) {
            bindCurbox()
            return
        }
        if (!a.isGranted) {
            prefs.status = "Curbox API izni yok: uygulamadan izin iste"
            updateNotification(prefs.status)
            return
        }

        val limit = prefs.limitMinutes
        val usedMin = (UsageCalc.instagramMillisToday(this) / 60000).toInt()
        val shouldGray = usedMin >= limit

        val gid = prefs.groupId
        if (gid.isEmpty()) {
            prefs.status = "Once uygulamadan bir Curbox gri tonlama grubu sec"
            updateNotification(prefs.status)
            return
        }

        // Durum degistiyse ya da 10 dakikada bir tekrar uygula (Curbox'tan elle degisirse duzelsin)
        val now = System.currentTimeMillis()
        if (lastApplied != shouldGray || now - lastApplyAt > 10 * 60_000) {
            val bid = prefs.beforeGroupId
            val two = bid.isNotEmpty() && bid != gid
            var result: String
            if (shouldGray) {
                // Once limit grubunu ac, sonra normal grubu kapat (arada renk titremesi olmasin)
                result = setGray(gid, true)
                if (result == "OK" && two) result = setGray(bid, false)
            } else {
                result = if (two) setGray(bid, true) else "OK"
                if (result == "OK") result = setGray(gid, false)
            }
            if (result == "OK") {
                lastApplied = shouldGray
                lastApplyAt = now
            } else {
                prefs.status = "Komut sonucu: $result"
                updateNotification(prefs.status)
                return
            }
        }

        // Curbox'taki gercek durumu da goster (teshis icin)
        val real = try {
            val arr = org.json.JSONArray(a.list("GRAYSCALE_GROUPS") ?: "[]")
            val states = HashMap<String, Boolean>()
            for (i in 0 until arr.length()) {
                val g = arr.getJSONObject(i)
                states[g.get("id").toString()] = g.optBoolean("isActive")
            }
            fun st(id: String) = if (states[id] == true) "ACIK" else "kapali"
            val b = prefs.beforeGroupId
            (if (b.isNotEmpty() && b != gid) "normal: ${st(b)} / " else "") + "limit: ${st(gid)}"
        } catch (_: Throwable) { "?" }

        val text = "Instagram: $usedMin/$limit dk - " + (if (shouldGray) "GRI" else "renkli") +
            " | $real"
        prefs.status = text
        updateNotification(text)
    }

    private fun setGray(groupId: String, enable: Boolean): String {
        val a = api ?: return "BAGLI_DEGIL"
        val args = Bundle().apply {
            putString("target", groupId)
            putBoolean("enable", enable)
        }
        return a.execute("SET_GRAYSCALE_GROUP", args) ?: "NULL"
    }

    private fun buildNotification(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("iggray", "IG Gri", NotificationManager.IMPORTANCE_LOW)
        )
        return Notification.Builder(this, "iggray")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("IG Gri")
            .setContentText(text)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(1, buildNotification(text))
    }
}
