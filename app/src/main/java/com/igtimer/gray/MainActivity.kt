package com.igtimer.gray

import android.Manifest
import android.app.Activity
import android.app.AppOpsManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Process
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
        button("3) Pil kisitlamasini kaldir") {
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

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }
}
