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
import org.json.JSONArray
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

        var gid = prefs.groupId
        if (gid.isEmpty()) {
            gid = findInstagramGroup(a) ?: run {
                prefs.status = "Curbox'ta Instagram iceren gri tonlama grubu yok"
                updateNotification(prefs.status)
                return
            }
            prefs.groupId = gid
        }

        // Durum degistiyse ya da 10 dakikada bir tekrar uygula (Curbox'tan elle degisirse duzelsin)
        val now = System.currentTimeMillis()
        if (lastApplied != shouldGray || now - lastApplyAt > 10 * 60_000) {
            val result = setGray(gid, shouldGray)
            if (result == "OK") {
                lastApplied = shouldGray
                lastApplyAt = now
            } else {
                prefs.status = "Komut sonucu: $result"
                updateNotification(prefs.status)
                return
            }
        }

        val text = "Instagram: $usedMin/$limit dk - " + if (shouldGray) "GRI" else "renkli"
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

    private fun findInstagramGroup(a: ICurboxApi): String? {
        val json = a.list("GRAYSCALE_GROUPS") ?: return null
        val arr = JSONArray(json)
        for (i in 0 until arr.length()) {
            val g = arr.getJSONObject(i)
            if (g.opt("apps").toString().contains(UsageCalc.INSTAGRAM)) {
                return g.get("id").toString()
            }
        }
        return null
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
