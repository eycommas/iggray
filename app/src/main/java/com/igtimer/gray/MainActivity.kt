package com.igtimer.gray

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import neth.iecal.curbox.api.ICurboxApi
import org.json.JSONArray
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var statusView: TextView
    private lateinit var groupView: TextView
    private lateinit var beforeView: TextView
    private lateinit var limitEdit: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }
        fun button(label: String, onClick: () -> Unit) = Button(this).apply {
            text = label
            setOnClickListener { onClick() }
            root.addView(this)
        }

        root.addView(TextView(this).apply {
            text = "Instagram'in gunluk renkli suresi dolunca Curbox gri tonlamasini acar."
            textSize = 16f
        })

        limitEdit = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Limit (dakika)"
            setText(prefs.limitMinutes.toString())
        }
        root.addView(limitEdit)

        button("1) Kullanim erisimi izni ver") {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        button("2) Curbox API iznini iste") {
            val probe = Intent("neth.iecal.curbox.api.BIND")
            val info = packageManager.resolveService(probe, 0)
            if (info == null) {
                statusView.text = "Curbox bulunamadi / API kapali (Curbox'ta API'yi ac)"
            } else {
                val i = Intent("neth.iecal.curbox.api.REQUEST_PERMISSION")
                    .setPackage(info.serviceInfo.packageName)
                @Suppress("DEPRECATION")
                startActivityForResult(i, 42)
            }
        }
        button("3) Limit DOLUNCA acilacak grubu sec") { pickGroup(false) }
        groupView = TextView(this).apply {
            textSize = 15f
            text = selectedGroupText()
        }
        root.addView(groupView)
        button("3b) Limit dolana kadar ACIK kalacak grubu sec (istege bagli)") { pickGroup(true) }
        beforeView = TextView(this).apply {
            textSize = 15f
            text = beforeGroupText()
        }
        root.addView(beforeView)
        button("3b grubunu temizle") {
            prefs.beforeGroupId = ""
            prefs.beforeGroupName = ""
            beforeView.text = beforeGroupText()
        }
        button("4) Pil kisitlamasini kaldir") {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        button("Baslat") {
            prefs.limitMinutes = limitEdit.text.toString().toIntOrNull()?.coerceAtLeast(1) ?: 30
            if (!hasUsageAccess()) {
                statusView.text = "Once kullanim erisimi izni ver"
            } else {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
                prefs.enabled = true
                startForegroundService(Intent(this, MonitorService::class.java))
                statusView.text = "Baslatildi"
            }
        }
        button("Durdur") {
            prefs.enabled = false
            stopService(Intent(this, MonitorService::class.java))
            statusView.text = "Durduruldu"
        }
        button("Durumu yenile") { statusView.text = prefs.status }

        statusView = TextView(this).apply {
            textSize = 16f
            text = prefs.status
            visibility = View.VISIBLE
            setPadding(0, 32, 0, 0)
        }
        root.addView(statusView)
        setContentView(root)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 42) {
            statusView.text = if (resultCode == RESULT_OK) "Curbox API izni verildi"
            else "Curbox API izni reddedildi"
        }
    }

    private fun selectedGroupText(): String =
        if (prefs.groupId.isEmpty()) "Limit dolunca acilacak grup: yok"
        else "Limit dolunca acilacak grup: ${prefs.groupName}"

    private fun beforeGroupText(): String =
        if (prefs.beforeGroupId.isEmpty()) "Limit dolana kadar acik grup: yok"
        else "Limit dolana kadar acik grup: ${prefs.beforeGroupName}"

    /** Curbox'a baglanir, gri tonlama gruplarini listeler, secileni kaydeder. */
    private fun pickGroup(forBefore: Boolean) {
        val info = packageManager.resolveService(Intent("neth.iecal.curbox.api.BIND"), 0)
        if (info == null) {
            statusView.text = "Curbox bulunamadi / API kapali (Curbox'ta API'yi ac)"
            return
        }
        val intent = Intent("neth.iecal.curbox.api.BIND").setPackage(info.serviceInfo.packageName)
        val activity = this
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                val api = ICurboxApi.Stub.asInterface(service)
                val self = this
                Thread {
                    var json: String? = null
                    var granted = false
                    try {
                        granted = api.isGranted
                        if (granted) json = api.list("GRAYSCALE_GROUPS")
                    } catch (_: Throwable) {
                    }
                    runOnUiThread {
                        try { activity.unbindService(self) } catch (_: Throwable) {}
                        showGroupDialog(granted, json, forBefore)
                    }
                }.start()
            }

            override fun onServiceDisconnected(name: ComponentName) {}
        }
        if (!bindService(intent, connection, Context.BIND_AUTO_CREATE)) {
            statusView.text = "Curbox API'ye baglanilamadi"
        }
    }

    private fun showGroupDialog(granted: Boolean, json: String?, forBefore: Boolean) {
        if (!granted) {
            statusView.text = "Curbox API izni yok: once 2) adimini yap"
            return
        }
        if (json == null) {
            statusView.text = "Grup listesi alinamadi"
            return
        }
        val ids = ArrayList<String>()
        val labels = ArrayList<String>()
        val names = ArrayList<String>()
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val g = arr.getJSONObject(i)
                val id = g.get("id").toString()
                val name = g.optString("name", id)
                val state = if (g.optBoolean("isActive")) "aktif" else "pasif"
                ids.add(id)
                names.add(name)
                labels.add("$name  [$state]")
            }
        } catch (t: Throwable) {
            statusView.text = "Liste okunamadi: ${t.message}"
            return
        }
        if (ids.isEmpty()) {
            statusView.text = "Curbox'ta gri tonlama grubu yok"
            return
        }
        AlertDialog.Builder(this)
            .setTitle(if (forBefore) "Limit dolana kadar acik kalacak grup" else "Limit dolunca acilacak grup")
            .setItems(labels.toTypedArray()) { _, which ->
                if (forBefore) {
                    prefs.beforeGroupId = ids[which]
                    prefs.beforeGroupName = names[which]
                    beforeView.text = beforeGroupText()
                } else {
                    prefs.groupId = ids[which]
                    prefs.groupName = names[which]
                    groupView.text = selectedGroupText()
                }
                statusView.text = "Grup secildi: ${names[which]}"
            }
            .setNegativeButton("Iptal", null)
            .show()
    }

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }
}
