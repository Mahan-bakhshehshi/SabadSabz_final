package com.samadfood.app

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * فایل JSON نسخه داخل خود مخزن گیت‌هاب است (update/version.json) و GitHub Actions بعد از هر ساخت آن را خودکار به‌روز می‌کند.
 * عبارت OWNER_REPO هنگام ساخت در GitHub Actions با «نام‌کاربری/نام‌مخزن» جایگزین می‌شود؛ در ساخت محلی (Android Studio) قفل غیرفعال است.
 * مخزن باید عمومی (Public) باشد تا کاربران بدون ورود بتوانند فایل را بخوانند.
 */
val UPDATE_URLS = listOf(
    "https://raw.githubusercontent.com/OWNER_REPO/main/update/version.json",
)

data class UpdateInfo(val minCode: Long, val latestName: String, val message: String, val url: String)

object UpdateGate {
    private const val PREFS = "sabad_update"

    fun currentCode(ctx: Context): Long = runCatching {
        PackageInfoCompat.getLongVersionCode(ctx.packageManager.getPackageInfo(ctx.packageName, 0))
    }.getOrDefault(0L)

    /** آخرین اطلاعات شناخته‌شده (حتی بدون اینترنت): نسخه‌ی قدیمی بعد از دیدن یک‌بار قفل، آفلاین هم باز نمی‌شود. */
    fun cached(ctx: Context): UpdateInfo? {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val min = p.getLong("min", 0L)
        if (min <= currentCode(ctx)) return null
        return UpdateInfo(min, p.getString("name", "") ?: "", p.getString("msg", "") ?: "", p.getString("url", "") ?: "")
    }

    /** از سرور می‌پرسد. اگر نسخه‌ی فعلی از حداقل مجاز کمتر باشد، اطلاعات به‌روزرسانی را برمی‌گرداند. */
    suspend fun check(ctx: Context): UpdateInfo? {
        val urls = UPDATE_URLS.filter { !it.contains("USERNAME") && !it.contains("YOUR-DOMAIN") && !it.contains("OWNER_REPO") }
        if (urls.isEmpty()) return null
        val info = withContext(Dispatchers.IO) {
            for (u in urls) {
                val j = runCatching {
                    val c = URL(u).openConnection() as HttpURLConnection
                    c.connectTimeout = 4_000; c.readTimeout = 4_000
                    c.useCaches = false
                    c.setRequestProperty("Cache-Control", "no-cache")
                    try {
                        if (c.responseCode != 200) null
                        else JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                    } finally { c.disconnect() }
                }.getOrNull()
                if (j != null) return@withContext j
            }
            null
        } ?: return cached(ctx)          // اینترنت/سرور در دسترس نبود: وضعیت قبلی
        val min = info.optLong("minVersionCode", 0L)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong("min", min)
            .putString("name", info.optString("latestVersionName"))
            .putString("msg", info.optString("message"))
            .putString("url", info.optString("updateUrl"))
            .apply()
        return cached(ctx)
    }
}
