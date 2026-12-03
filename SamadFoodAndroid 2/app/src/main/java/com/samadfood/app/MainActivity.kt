package com.samadfood.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.lifecycleScope

class MainActivity : ComponentActivity() {

    private lateinit var web: WebView
    private lateinit var qrWeb: WebView
    private lateinit var state: AppState
    private var askedBattery = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // اجازه‌ی نمایش اعلان سرویس رصد (اندروید ۱۳ به بالا)
        if (Build.VERSION.SDK_INT >= 33) {
            registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
                .launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val script = assets.open("bot.js").bufferedReader().use { it.readText() }
        web = KeepAliveWebView(this)
        qrWeb = KeepAliveWebView(this)                       // مرورگر دوم، فقط برای QR غذا
        val bot = SamadBot(web, script)
        val qrBot = SamadBot(qrWeb, script, allowImages = true)
        state = AppState(bot, qrBot, lifecycleScope, applicationContext)

        // حالت شب/روز پیش از ساخت صفحه خوانده می‌شود تا رنگ‌ها از همان ابتدا درست باشند
        Pal.dark = runCatching { getSharedPreferences("sabad_ui", MODE_PRIVATE).getBoolean("dark", false) }.getOrDefault(false)

        setContent {
            SamadTheme {
                // هنگام رصد، از سیستم می‌خواهیم برنامه را در پس‌زمینه نخواباند (یک‌بار)
                val waiting = state.stage is Stage.Waiting
                LaunchedEffect(waiting) { if (waiting) askIgnoreBatteryOptimizations() }
                AppRoot(state)
            }
        }
    }

    private fun askIgnoreBatteryOptimizations() {
        if (askedBattery) return
        askedBattery = true
        try {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                        .setData(Uri.parse("package:$packageName"))
                )
            }
        } catch (e: Exception) { /* مهم نیست */ }
    }

    override fun onStart() { super.onStart(); if (::state.isInitialized) { state.foreground = true; state.recheckUpdate(); state.refreshWallet() } }

    // با رفتن به پس‌زمینه، WebView و تایمرهایش را متوقف نمی‌کنیم
    override fun onPause() { super.onPause(); web.resumeTimers(); qrWeb.resumeTimers() }
    override fun onStop() { super.onStop(); if (::state.isInitialized) state.foreground = false; web.resumeTimers() }

    override fun onDestroy() {
        web.stopLoading()
        web.destroy()
        qrWeb.stopLoading()
        qrWeb.destroy()
        super.onDestroy()
    }
}
