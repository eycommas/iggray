package com.igtimer.gray

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.view.Gravity
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import neth.iecal.curbox.api.ICurboxApi
import org.json.JSONArray

class MainActivity : Activity() {

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        const val BIND_ACTION = "neth.iecal.curbox.api.BIND"
        const val REQ_CURBOX = 42
        const val REQ_NOTIF = 43
    }

    private class Step(val label: String, val done: Boolean, val fix: () -> Unit)

    private val BG = Color.parseColor("#0F1115")
    private val CARD = Color.parseColor("#1A1D23")
    private val LINE = Color.parseColor("#2A2E36")
    private val TEXT = Color.parseColor("#ECEFF4")
    private val MUTED = Color.parseColor("#8A93A3")
    private val ACCENT = Color.parseColor("#4DD0B4")
    private val GRAYC = Color.parseColor("#C9CED6")

    private lateinit var prefs: Prefs
    private val ui = Handler(Looper.getMainLooper())
    private var apiGranted: Boolean? = null
    private var suppress = false

    private lateinit var usageText: TextView
    private lateinit var progress: ProgressBar
    private lateinit var chip: TextView
    private lateinit var serviceMsg: TextView
    private lateinit var track: Switch
    private lateinit var limitText: TextView
    private lateinit var groupText: TextView
    private lateinit var beforeText: TextView
    private lateinit var setupCard: LinearLayout
    private lateinit var setupList: LinearLayout

    private val ticker = object : Runnable {
        override fun run() {
            updateStatus()
            ui.postDelayed(this, 3000)
        }
    }

    // ---------------------------------------------------------------- UI kurulumu

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        window.statusBarColor = BG
        window.navigationBarColor = BG

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(44), dp(20), dp(32))
        }

        root.addView(tv("IG Gri", 30f, TEXT, true))
        root.addView(tv("Instagram'in renkli suresi dolunca ekran griye doner.", 14f, MUTED).apply {
            setPadding(0, dp(4), 0, dp(4))
        })

        // --- Durum karti
        val status = card()
        status.addView(tv("Instagram bugun", 13f, MUTED))
        usageText = tv("", 40f, TEXT, true)
        status.addView(usageText)
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = ColorStateList.valueOf(ACCENT)
            progressBackgroundTintList = ColorStateList.valueOf(LINE)
            layoutParams = LinearLayout.LayoutParams(MATCH, dp(8)).apply { topMargin = dp(8) }
        }
        status.addView(progress)
        chip = tv("", 15f, ACCENT, true).apply { setPadding(0, dp(12), 0, 0) }
        status.addView(chip)
        serviceMsg = tv("", 12f, MUTED).apply { setPadding(0, dp(4), 0, 0) }
        status.addView(serviceMsg)
        root.addView(status)

        // --- Takip karti
        val trackCard = card()
        val trackRow = row()
        val trackCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
        }
        trackCol.addView(tv("Takip", 17f, TEXT, true))
        trackCol.addView(tv("Arka planda sureyi izler", 13f, MUTED))
        trackRow.addView(trackCol)
        track = Switch(this)
        trackRow.addView(track)
        trackCard.addView(trackRow)
        root.addView(trackCard)

        // --- Ayarlar karti
        val settings = card()
        val limitRow = row()
        val limitLabel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
        }
        limitLabel.addView(tv("Sure limiti", 16f, TEXT, true))
        limitLabel.addView(tv("Gunluk renkli kullanim", 13f, MUTED))
        limitRow.addView(limitLabel)
        limitRow.addView(roundButton("−") { changeLimit(-1) })
        limitText = tv("", 17f, TEXT, true).apply {
            gravity = Gravity.CENTER
            minWidth = dp(72)
            setPadding(dp(8), dp(10), dp(8), dp(10))
            setOnClickListener { editLimit() }
        }
        limitRow.addView(limitText)
        limitRow.addView(roundButton("+") { changeLimit(1) })
        settings.addView(limitRow)

        settings.addView(View(this).apply {
            setBackgroundColor(LINE)
            layoutParams = LinearLayout.LayoutParams(MATCH, dp(1)).apply {
                topMargin = dp(14)
                bottomMargin = dp(14)
            }
        })

        beforeText = pickerRow(settings, "Normal grup", "Limit dolana kadar acik (Instagram haric gri)") {
            pickGroup(true)
        }
        settings.addView(divider())
        groupText = pickerRow(settings, "Limit grubu", "Limit dolunca acilir (Instagram dahil her sey gri)") {
            pickGroup(false)
        }
        root.addView(settings)

        // --- Kurulum karti (eksik adim kalmadiysa gizlenir)
        setupCard = card()
        setupCard.addView(tv("Kurulum", 16f, TEXT, true).apply { setPadding(0, 0, 0, dp(6)) })
        setupList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        setupCard.addView(setupList)
        root.addView(setupCard)

        root.addView(tv(
            "Limit dolunca Normal grup kapanir, Limit grubu acilir. Limit grubu Instagram dahil " +
                "her seyi gri yapmali, ikisini ayni anda acik birakma. Sayac gece yarisi sifirlanir.", 12f, MUTED
        ).apply { setPadding(dp(4), dp(16), dp(4), 0) })

        track.setOnCheckedChangeListener { btn, checked ->
            if (suppress) return@setOnCheckedChangeListener
            if (checked) {
                val problem = startProblem()
                if (problem != null) {
                    toast(problem)
                    suppress = true
                    btn.isChecked = false
                    suppress = false
                } else {
                    prefs.enabled = true
                    startForegroundService(Intent(this, MonitorService::class.java))
                }
            } else {
                prefs.enabled = false
                stopService(Intent(this, MonitorService::class.java))
            }
            updateStatus()
        }

        setContentView(ScrollView(this).apply {
            setBackgroundColor(BG)
            isFillViewport = true
            addView(root)
        })
    }

    override fun onResume() {
        super.onResume()
        suppress = true
        track.isChecked = prefs.enabled
        suppress = false
        refreshTexts()
        refreshSetup()
        checkCurbox()
        ui.post(ticker)
    }

    override fun onPause() {
        ui.removeCallbacks(ticker)
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_CURBOX) checkCurbox()
    }

    // ---------------------------------------------------------------- Durum

    private fun refreshTexts() {
        limitText.text = "${prefs.limitMinutes} dk"
        groupText.text = if (prefs.groupId.isEmpty()) "Sec" else prefs.groupName
        beforeText.text = if (prefs.beforeGroupId.isEmpty()) "Yok" else prefs.beforeGroupName
    }

    private fun updateStatus() {
        val limit = prefs.limitMinutes
        val enabled = prefs.enabled
        val hasAccess = hasUsageAccess()
        Thread {
            val used = if (hasAccess) (UsageCalc.instagramMillisToday(this) / 60000).toInt() else -1
            runOnUiThread {
                usageText.text = if (used < 0) "-- / $limit dk" else "$used / $limit dk"
                progress.progress = if (used < 0) 0 else minOf(100, used * 100 / limit)
                when {
                    !enabled -> {
                        chip.text = "●  Takip kapali"
                        chip.setTextColor(MUTED)
                    }
                    used >= limit -> {
                        chip.text = "●  Gri"
                        chip.setTextColor(GRAYC)
                    }
                    else -> {
                        chip.text = "●  Renkli"
                        chip.setTextColor(ACCENT)
                    }
                }
                serviceMsg.text = if (enabled) prefs.status else ""
            }
        }.start()
    }

    private fun changeLimit(dir: Int) {
        prefs.limitMinutes = maxOf(1, minOf(1440, prefs.limitMinutes + dir))
        refreshTexts()
        updateStatus()
    }

    private fun editLimit() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(prefs.limitMinutes.toString())
            setSelection(text.length)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Sure limiti (dakika)")
            .setView(input)
            .setPositiveButton("Tamam") { _, _ ->
                val v = input.text.toString().toIntOrNull()
                if (v != null && v in 1..1440) {
                    prefs.limitMinutes = v
                    refreshTexts()
                    updateStatus()
                } else {
                    toast("1 ile 1440 arasi bir sayi gir")
                }
            }
            .setNegativeButton("Iptal", null)
            .create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dialog.show()
    }

    private fun startProblem(): String? = when {
        !hasUsageAccess() -> "Once kullanim erisimi izni ver"
        apiGranted != true -> "Once Curbox API iznini ver"
        prefs.groupId.isEmpty() -> "Once bir Curbox grubu sec"
        else -> null
    }

    // ---------------------------------------------------------------- Kurulum adimlari

    private fun refreshSetup() {
        val steps = listOf(
            Step("Kullanim erisimi", hasUsageAccess()) {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            },
            Step(
                if (apiGranted == null) "Curbox API izni (kontrol ediliyor)" else "Curbox API izni",
                apiGranted == true
            ) { requestCurboxPermission() },
            Step("Bildirim izni", hasNotificationPermission()) {
                if (Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
                }
            },
            Step("Pil kisitlamasi kapali", isIgnoringBattery()) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        )
        setupList.removeAllViews()
        for (s in steps) {
            val r = row().apply { setPadding(0, dp(8), 0, dp(8)) }
            r.addView(tv(if (s.done) "✓" else "○", 16f, if (s.done) ACCENT else MUTED, true).apply {
                minWidth = dp(28)
            })
            r.addView(tv(s.label, 15f, if (s.done) MUTED else TEXT).apply {
                layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
            })
            if (!s.done) {
                r.addView(tv("Duzelt", 14f, ACCENT, true))
                r.setOnClickListener { s.fix() }
            }
            setupList.addView(r)
        }
        setupCard.visibility = if (steps.all { it.done }) View.GONE else View.VISIBLE
    }

    private fun requestCurboxPermission() {
        val info = packageManager.resolveService(Intent(BIND_ACTION), 0)
        if (info == null) {
            toast("Curbox bulunamadi ya da API kapali. Curbox'ta Reducers > Curbox API'yi ac")
            return
        }
        val i = Intent("neth.iecal.curbox.api.REQUEST_PERMISSION")
            .setPackage(info.serviceInfo.packageName)
        @Suppress("DEPRECATION")
        startActivityForResult(i, REQ_CURBOX)
    }

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun hasNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun isIgnoringBattery(): Boolean =
        getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    // ---------------------------------------------------------------- Curbox baglantisi

    /** Curbox'a baglanir, block'u arka planda calistirir, sonucu ana is parcaciginda done'a verir. */
    private fun <T> curboxCall(block: (ICurboxApi) -> T?, done: (T?) -> Unit) {
        val info = packageManager.resolveService(Intent(BIND_ACTION), 0)
        if (info == null) {
            done(null)
            return
        }
        val intent = Intent(BIND_ACTION).setPackage(info.serviceInfo.packageName)
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                val self = this
                Thread {
                    val result = try {
                        block(ICurboxApi.Stub.asInterface(service))
                    } catch (_: Throwable) {
                        null
                    }
                    runOnUiThread {
                        try { unbindService(self) } catch (_: Throwable) {}
                        done(result)
                    }
                }.start()
            }

            override fun onServiceDisconnected(name: ComponentName) {}
        }
        if (!bindService(intent, connection, Context.BIND_AUTO_CREATE)) done(null)
    }

    private fun checkCurbox() {
        curboxCall({ api -> api.isGranted }) { granted ->
            apiGranted = granted == true
            refreshSetup()
        }
    }

    private fun pickGroup(forBefore: Boolean) {
        if (apiGranted != true) {
            toast("Once Curbox API iznini ver")
            requestCurboxPermission()
            return
        }
        curboxCall({ api -> if (api.isGranted) api.list("GRAYSCALE_GROUPS") else null }) { json ->
            if (json == null) {
                toast("Curbox grup listesi alinamadi")
            } else {
                showGroupDialog(json, forBefore)
            }
        }
    }

    private fun showGroupDialog(json: String, forBefore: Boolean) {
        val ids = ArrayList<String>()
        val names = ArrayList<String>()
        val labels = ArrayList<String>()
        if (forBefore) {
            ids.add("")
            names.add("")
            labels.add("Kullanma")
        }
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val g = arr.getJSONObject(i)
                val id = g.get("id").toString()
                val name = g.optString("name", id)
                val state = if (g.optBoolean("isActive")) "aktif" else "pasif"
                val count = g.optInt("apps", 0)
                val mode = when {
                    g.optBoolean("excludeSelectedApps") && count == 0 -> "her uygulama gri"
                    g.optBoolean("excludeSelectedApps") -> "$count uygulama haric, gerisi gri"
                    else -> "yalniz $count uygulama gri"
                }
                ids.add(id)
                names.add(name)
                labels.add("$name   [$state]\n$mode")
            }
        } catch (t: Throwable) {
            toast("Liste okunamadi")
            return
        }
        if (ids.size <= (if (forBefore) 1 else 0)) {
            toast("Curbox'ta gri tonlama grubu yok")
            return
        }
        AlertDialog.Builder(this)
            .setTitle(if (forBefore) "Normal grup (limit dolana kadar)" else "Limit grubu (limit dolunca)")
            .setItems(labels.toTypedArray()) { _, which ->
                if (forBefore) {
                    prefs.beforeGroupId = ids[which]
                    prefs.beforeGroupName = names[which]
                } else {
                    prefs.groupId = ids[which]
                    prefs.groupName = names[which]
                }
                refreshTexts()
            }
            .setNegativeButton("Iptal", null)
            .show()
    }

    // ---------------------------------------------------------------- Gorunum yardimcilari

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    private fun bg(color: Int, radiusDp: Int): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun tv(text: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = bg(CARD, 20)
        setPadding(dp(18), dp(16), dp(18), dp(16))
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(14) }
    }

    private fun row(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP)
    }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(LINE)
        layoutParams = LinearLayout.LayoutParams(MATCH, dp(1)).apply {
            topMargin = dp(14)
            bottomMargin = dp(14)
        }
    }

    /** Baslik + alt yazi solda, secilen deger sagda olan tiklanabilir satir. Deger metnini dondurur. */
    private fun pickerRow(parent: LinearLayout, title: String, sub: String, onClick: () -> Unit): TextView {
        val r = row().apply { setOnClickListener { onClick() } }
        val label = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
        }
        label.addView(tv(title, 16f, TEXT, true))
        label.addView(tv(sub, 12f, MUTED))
        r.addView(label)
        val value = tv("", 15f, ACCENT, true).apply {
            gravity = Gravity.END
            maxWidth = dp(130)
        }
        r.addView(value)
        parent.addView(r)
        return value
    }

    private fun roundButton(label: String, onClick: () -> Unit): TextView =
        tv(label, 22f, TEXT, true).apply {
            gravity = Gravity.CENTER
            background = bg(LINE, 22)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            setOnClickListener { onClick() }
        }
}
