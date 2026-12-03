package com.samadfood.app

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import kotlin.coroutines.resume

const val FOOD_URL = "https://samad.app/food"
const val HOME_URL = "https://food.guilan.ac.ir/index/index.rose"

data class PayResult(
    val url: String? = null,                 // آدرس مستقیم (GET)
    val action: String? = null, val fields: List<Pair<String, String>> = emptyList(),   // فرم POST به درگاه
    val error: String? = null,
)
data class QrResult(val image: android.graphics.Bitmap?, val text: String, val error: String?, val log: String = "")

class LoginFailed(message: String) : Exception(message)

/**
 * WebView که با رفتن برنامه به پس‌زمینه (دکمه‌ی خانه) از کار نمی‌افتد:
 * سیستم «نامرئی‌شدن پنجره» را به WebView نمی‌رساند، پس بارگذاری و جاوااسکریپت ادامه پیدا می‌کند.
 */
class KeepAliveWebView(context: Context) : WebView(context) {
    override fun onWindowVisibilityChanged(visibility: Int) {
        if (visibility != View.GONE) super.onWindowVisibilityChanged(View.VISIBLE)
    }
}

data class DayItem(val key: String, val label: String, val today: Boolean, val week: Int = 0)
data class FoodCard(val name: String, val state: String, val target: Boolean)

const val LOGIN_URL = "https://samad.app/login"
const val RESERVES_URL = "https://samad.app/food/reserves"
val MEALS = listOf("صبحانه", "ناهار", "شام")

private const val DESKTOP_UA =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

/**
 * همان منطق نسخه‌ی پایتون، ولی داخل یک WebView.
 * تمام کار روی صفحه با توابع تست‌شده‌ی `assets/bot.js` (شیء SB) انجام می‌شود.
 * همه‌ی توابع این کلاس باید روی Main thread صدا زده شوند (lifecycleScope پیش‌فرض Main است).
 */
class SamadBot(val web: WebView, private val script: String, private val allowImages: Boolean = false) {

    var say: (String) -> Unit = {}
    var onQueued: () -> Unit = {}
    var onTick: (Int) -> Unit = {}
    @Volatile private var lastAlert: String = ""
    @Volatile private var lastNotice: String = ""      // فقط alert (نه confirm) سایت
    /** پیام خطای سایت در آخرین تلاش ناموفق (مثلاً «اعتبار شما کم است»). */
    var lastError: String = ""
        private set
    var lastLowCredit: Boolean = false
        private set
    var tableUrl: String? = null
    /** نام و نام‌خانوادگی کاربر، همان‌طور که در سایت سماد نوشته شده. */
    var userName: String = ""
        private set
    var userCode: String = ""
        private set
    /** اعتبار فعلی (تومان)؛ هر بار که از صفحه تازه خوانده شود، onCredit صدا زده می‌شود تا نمایش زنده بماند. */
    var userCredit: String = ""
        private set(v) { field = v; if (v.isNotEmpty()) onCredit(v) }
    var onCredit: (String) -> Unit = {}
    var table: Map<String, Map<String, List<String>>> = emptyMap()
        private set
    /** وضع رزرو هر غذا (تیک آبی یا خاکستری = رزرو شده)، هم‌ترتیب با [table]. */
    private var reservedMap: Map<String, Map<String, List<Boolean>>> = emptyMap()
    @Volatile private var dayMissing = false

    @Volatile private var loadCount = 0
    /** با هر «اولین نمایش صفحه» یا «پایان بارگذاری» یک علامت می‌فرستد؛ رصد به‌جای وارسی مداوم JS، منتظر همین می‌ماند (مصرف باتری کمتر). */
    private val pageSignal = Channel<Unit>(Channel.CONFLATED)
    private val busyLock = Mutex()
    @Volatile private var blockHeavy = false
    /** true وقتی رصد سبد سبز در جریان است. */
    val isBusyWatching: Boolean get() = blockHeavy
    @Volatile private var mainError = false
    @Volatile private var warm = false          // صفحه‌ی ورود از قبل (هنگام اسپلش) بارگذاری شده و دست‌نخورده است
    private val foodInfo = HashMap<String, Pair<Int, Int>>()

    init { configure() }

    // ───────────────────────── WebView ─────────────────────────
    @SuppressLint("SetJavaScriptEnabled")
    private fun configure() {
        val s = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.useWideViewPort = true
        s.loadWithOverviewMode = true
        s.setSupportZoom(true)
        s.builtInZoomControls = true
        s.displayZoomControls = false
        s.userAgentString = DESKTOP_UA                       // چیدمان دسکتاپ؛ همان چیزی که منطق برایش نوشته شده
        s.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        s.javaScriptCanOpenWindowsAutomatically = true
        s.setSupportMultipleWindows(false)                  // لینک‌های target=_blank در همین WebView باز شوند

        // با خاموش‌شدن صفحه یا رفتن به پس‌زمینه، سیستم پردازنده‌ی WebView را کم‌اولویت یا متوقف نکند
        runCatching { web.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false) }

        web.webViewClient = object : WebViewClient() {
            // هنگام «افزایش اعتبار»: به‌محض رفتن به سایت بانک، بارگذاری را متوقف و آدرس را برای مرورگر گوشی نگه می‌داریم
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (payWatch && request.isForMainFrame && isBankUrl(request.url)) { payUrl = request.url.toString(); return true }
                return false
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                if (payWatch && url != null && isBankUrl(android.net.Uri.parse(url))) { payUrl = url; view.stopLoading() }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                loadCount++
                view.evaluateJavascript(script, null)
                pageSignal.trySend(Unit)
            }

            override fun onPageCommitVisible(view: WebView, url: String?) {
                pageSignal.trySend(Unit)
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) { mainError = true; loadCount++; pageSignal.trySend(Unit) }
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val path = request.url.path?.lowercase() ?: ""
                // صفحه‌ی ساخت فرم پرداخت سایت قدیمی: با مرورگرنمای واقعی گوشی (نه WebView/دسکتاپ‌نمای جعلی) خودمان می‌گیریم
                if (payWatch && request.isForMainFrame && request.method == "GET" && path.contains("/modules/epayment/")) {
                    val r = fetchPayPage(request.url.toString(), view.url)
                    if (r != null) {
                        payResult = r
                        return WebResourceResponse("text/html", "utf-8", ByteArrayInputStream("<html><body></body></html>".toByteArray()))
                    }
                }
                val host = request.url.host ?: ""
                // در سامانه‌ی جدید (فقط برای ورود) تصویر و فونت لازم نیست؛ بارگذاری سریع‌تر می‌شود.
                val block = (!allowImages && host.endsWith("samad.app") && (HEAVY.containsMatchIn(path) || IMAGES.containsMatchIn(path))) ||
                    (blockHeavy && HEAVY.containsMatchIn(path))
                if (block) return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                return null
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            // پیام‌های confirm/alert خود سایت قدیمی خودکار تأیید می‌شوند
            override fun onJsConfirm(view: WebView, url: String?, message: String?, result: JsResult): Boolean {
                lastAlert = message ?: ""; result.confirm(); return true
            }
            override fun onJsAlert(view: WebView, url: String?, message: String?, result: JsResult): Boolean {
                lastAlert = message ?: ""; lastNotice = message ?: ""; result.confirm(); return true
            }
            override fun onJsPrompt(view: WebView, url: String?, message: String?, defaultValue: String?, result: JsPromptResult): Boolean {
                result.confirm(defaultValue); return true
            }
            override fun onConsoleMessage(m: ConsoleMessage?): Boolean = true
        }
    }

    @Volatile private var payWatch = false
    @Volatile private var payUrl: String? = null
    @Volatile private var payResult: PayResult? = null
    var onTopupStep: (String) -> Unit = {}

    private fun isBankUrl(u: android.net.Uri): Boolean {
        val h = u.host ?: return false
        if (u.scheme != "http" && u.scheme != "https") return false
        return !(h == "samad.app" || h.endsWith(".samad.app") || h.endsWith("guilan.ac.ir"))
    }


    /** UA واقعی Chrome گوشی (بدون نشانه‌ی WebView). UA دسکتاپ جعلی با هدرهای موبایل ناهماهنگ بود و فایروال سایت آن را «signature» می‌دید. */
    private val mobileUa: String by lazy {
        runCatching { WebSettings.getDefaultUserAgent(web.context).replace("; wv", "").replace(" Version/4.0", "") }.getOrDefault(DESKTOP_UA)
    }

    /**
     * صفحه‌ی پرداخت سایت قدیمی را می‌گیرد و فرم/ریدایرکت خودکار به درگاه بانک را بیرون می‌کشد
     * (تا درگاه در مرورگر خود گوشی باز شود). اگر فایروال رد کند، PayResult با خطا برمی‌گردد.
     */
    private fun fetchPayPage(url0: String, referer: String?): PayResult? {
        return try {
            var url = url0
            val cm = android.webkit.CookieManager.getInstance()
            for (hop in 0 until 6) {
                val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                c.instanceFollowRedirects = false
                c.connectTimeout = 15_000; c.readTimeout = 20_000
                c.setRequestProperty("User-Agent", mobileUa)
                c.setRequestProperty("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
                c.setRequestProperty("Accept-Language", "fa-IR,fa;q=0.9,en-US;q=0.8")
                cm.getCookie(url)?.let { c.setRequestProperty("Cookie", it) }
                if (referer != null) c.setRequestProperty("Referer", referer)
                val code = c.responseCode
                c.headerFields["Set-Cookie"]?.forEach { cm.setCookie(url, it) }
                if (code in 300..399) {
                    val loc = c.getHeaderField("Location") ?: return null
                    val next = java.net.URL(java.net.URL(url), loc).toString()
                    if (isBankUrl(android.net.Uri.parse(next))) return PayResult(url = next)
                    url = next; continue
                }
                val body = (if (code >= 400) c.errorStream else c.inputStream)?.use { it.readBytes().take(1_500_000).toByteArray().toString(Charsets.UTF_8) } ?: ""
                if (body.contains("Application Firewall", ignoreCase = true) || body.contains("blocked by a Web Application Firewall", ignoreCase = true))
                    return PayResult(error = "فایروال دانشگاه درخواست پرداخت را رد کرد. چند دقیقه بعد دوباره امتحان کنید (یا از شبکه‌ی دیگری مثل داده‌ی همراه استفاده کنید).")
                return parsePayHtml(body, url)
            }
            null
        } catch (e: Exception) { null }
    }

    private fun parsePayHtml(html: String, base: String): PayResult? {
        fun abs(u: String) = runCatching { java.net.URL(java.net.URL(base), u.trim().replace("&amp;", "&")).toString() }.getOrNull()
        // ۱) فرم خودکار به بیرون از دانشگاه
        for (m in Regex("<form\\b([^>]*)>(.*?)</form>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(html)) {
            val attrs = m.groupValues[1]
            val action = Regex("action\\s*=\\s*[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE).find(attrs)?.groupValues?.get(1)?.let { abs(it) } ?: continue
            if (!isBankUrl(android.net.Uri.parse(action))) continue
            val method = Regex("method\\s*=\\s*[\"']?(\\w+)", RegexOption.IGNORE_CASE).find(attrs)?.groupValues?.get(1)?.lowercase() ?: "get"
            val fields = ArrayList<Pair<String, String>>()
            for (i in Regex("<input\\b([^>]*)>", RegexOption.IGNORE_CASE).findAll(m.groupValues[2])) {
                val a = i.groupValues[1]
                val name = Regex("name\\s*=\\s*[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE).find(a)?.groupValues?.get(1) ?: continue
                val v = Regex("value\\s*=\\s*[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE).find(a)?.groupValues?.get(1) ?: ""
                fields.add(name to android.text.Html.fromHtml(v, android.text.Html.FROM_HTML_MODE_LEGACY).toString())
            }
            if (method == "post") return PayResult(action = action, fields = fields)
            val qs = fields.joinToString("&") { java.net.URLEncoder.encode(it.first, "UTF-8") + "=" + java.net.URLEncoder.encode(it.second, "UTF-8") }
            return PayResult(url = if (qs.isEmpty()) action else action + (if (action.contains('?')) "&" else "?") + qs)
        }
        // ۲) ریدایرکت با جاوااسکریپت یا meta
        val js = Regex("(?:location(?:\\.href)?\\s*=|location\\.replace\\(|window\\.open\\()\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)
            ?: Regex("http-equiv\\s*=\\s*[\"']refresh[\"'][^>]*url=([^\"'>]+)", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)
        val target = js?.let { abs(it) }
        if (target != null && isBankUrl(android.net.Uri.parse(target))) return PayResult(url = target)
        return null
    }

    // ───────────────────────── ابزار اجرای JS ─────────────────────────
    private suspend fun evalRaw(js: String): String? = withTimeoutOrNull(8_000) {
        suspendCancellableCoroutine<String?> { c ->
            web.evaluateJavascript(js) { r -> if (c.isActive) c.resume(r) }
        }
    }

    private fun unwrap(raw: String?): String? {
        if (raw == null || raw == "null") return null
        return try { JSONTokener(raw).nextValue() as? String } catch (e: Exception) { null }
    }

    /** یک عبارت SB.xxx(...) را اجرا می‌کند و نتیجه‌ی JSON (به‌صورت متن) را برمی‌گرداند. */
    private suspend fun call(expr: String): String? {
        for (attempt in 0 until 2) {
            val raw = evalRaw(
                "(function(){try{if(!window.SB){return '__nosb__';}return JSON.stringify($expr);}" +
                    "catch(e){return '__err__'+e;}})()"
            )
            val s = unwrap(raw)
            if (s == "__nosb__") { evalRaw(script); continue }
            if (s == null || s.startsWith("__err__")) return null
            return s
        }
        return null
    }

    private suspend fun bool(expr: String): Boolean = call(expr) == "true"
    private suspend fun str(expr: String): String? = call(expr)?.let { runCatching { JSONTokener(it).nextValue() as? String }.getOrNull() }
    private fun q(s: String): String = JSONObject.quote(s)

    /**
     * شرط را تا برقرارشدن (یا پایان مهلت) بررسی می‌کند.
     * فاصله‌ی بررسی هیچ‌وقت کمتر از زمان خود بررسی نیست؛ پس اسکن‌های سنگین صفحه، بارگذاری سایت را کند نمی‌کنند.
     */
    private suspend fun until(timeoutMs: Long, stepMs: Long = 100, cond: suspend () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            val t = System.currentTimeMillis()
            if (cond()) return true
            val cost = System.currentTimeMillis() - t
            delay(maxOf(stepMs, cost))
        }
        return false
    }

    private suspend fun waitLoad(before: Int, timeoutMs: Long = 45_000) {
        until(timeoutMs, 60) { loadCount > before }
    }

    // ───────────────────────── ورود (سامانه جدید) ─────────────────────────
    /** صفحه‌ی ورود را همان لحظه‌ی باز شدن برنامه (هنگام اسپلش) در پس‌زمینه بارگذاری می‌کند. */
    /** هر نشست قبلی (کوکی، حافظه‌ی سایت) را کامل پاک می‌کند تا حساب قبلی وارد حساب جدید نشود. */
    private fun wipeSession() {
        val cm = CookieManager.getInstance()
        cm.removeAllCookies(null)
        cm.removeSessionCookies(null)
        cm.flush()
        WebStorage.getInstance().deleteAllData()
        web.clearHistory()
        web.clearFormData()
    }

    fun preload() {
        if (warm) return
        wipeSession()
        mainError = false
        warm = true
        web.loadUrl(LOGIN_URL)
    }

    /** پاک‌کردن نشست قبلی (خروج) و آماده‌کردن دوباره‌ی صفحه‌ی ورود. */
    fun resetSession() {
        web.stopLoading()
        warm = false
        preload()
    }

    suspend fun openLogin() {
        for (attempt in 1..3) {
            say("در حال اتصال به سماد…")
            if (!(warm && attempt == 1)) {
                wipeSession()
                mainError = false
                web.loadUrl(LOGIN_URL)
            }
            warm = false
            val ok = until(if (attempt == 1) 25_000 else 30_000, 100) { mainError || bool("SB.hasLoginFields()") }
            if (ok && !mainError) return
            say("لطفا چندین لحظه صبر نمایید")
            if (mainError) delay(800)
        }
        // حتی اگر فرم هنوز نیامد، login() خودش صبر می‌کند
    }

    private suspend fun userFieldValue(): String? = str(
        "(function(){var e=[].slice.call(document.querySelectorAll('input')).filter(function(i){return i.type!=='password'&&i.offsetParent!==null})[0];return e?e.value:null})()"
    )

    suspend fun login(studentId: String, password: String) {
        var noted = false
        val t0 = System.currentTimeMillis()
        val ok = until(90_000, 100) {
            if (!noted && System.currentTimeMillis() - t0 > 8_000) {
                noted = true; say("لطفا چندین لحظه صبر نمایید")
            }
            bool("SB.hasLoginFields()")
        }
        if (!ok) throw IllegalStateException("صفحه ورود سماد باز نشد. اینترنت را بررسی کنید.")

        var userOk = false
        for (i in 0 until 20) {
            userOk = bool("SB.setUser(${q(studentId)})")
            if (userOk) break
            delay(250)
        }
        if (userOk) {
            // انتخاب دانشگاه (لازم است در لیست اسکرول شود)
            for (i in 0 until 200) {
                if (str("SB.pickUniversity()") == "done") { say("در حال ورود به حساب…"); break }
                delay(150)
            }
            // انتخاب دانشگاه معمولاً صفحه را دوباره می‌سازد و شماره دانشجویی پاک می‌شود:
            // به‌جای مکث ثابت، تا پاک‌شدن (یا حداکثر ۱٫۵ ثانیه) صبر می‌کنیم.
            until(1_500, 60) { userFieldValue().isNullOrEmpty() }
            until(30_000, 100) { bool("SB.hasLoginFields()") }
            until(10_000, 100) { bool("SB.setUser(${q(studentId)})") }
        }
        if (!until(60_000, 100) { bool("SB.hasPassField()") }) {
            throw IllegalStateException("فیلد رمز عبور پیدا نشد؛ دوباره تلاش کنید.")
        }
        for (i in 0 until 10) {
            if (bool("SB.setPass(${q(password)})")) break
            delay(250)
        }
        // اگر بازسازی صفحه شماره را پاک کرده بود، دوباره پر می‌شود (اگر پر باشد، دست نمی‌زند)
        bool("SB.setUser(${q(studentId)})")
        val before = loadCount
        if (!until(10_000, 100) { bool("SB.clickLogin()") }) {
            throw IllegalStateException("دکمه ورود پیدا نشد.")
        }
        // منتظر پیام خطا یا رسیدن به صفحه بعد (تا ۴۵ ثانیه برای اینترنت یا VPN کند)
        val end = System.currentTimeMillis() + 45_000
        while (System.currentTimeMillis() < end) {
            delay(150)
            if (bool("SB.loginError()")) throw LoginFailed("نام کاربری یا رمز عبور اشتباه است")
            if (bool("SB.has('رابط کاربری دانشجویی')") || bool("SB.has('اعتبار شما')") || bool("SB.has('تغذیه')")) return
        }
        // پیام خطای رمز دیده نشد: احتمالاً اینترنت/VPN کند است؛ نباید «رمز اشتباه» گفت
        throw LoginFailed("ورود انجام نشد. اینترنت (یا VPN) را بررسی کنید و دوباره تلاش کنید؛ اگر ادامه داشت نام کاربری و رمز را چک کنید.")
    }

    suspend fun chooseStudentInterface() {
        val re = "ورود به رابط کاربری دانشجویی|رابط کاربری دانشجویی"
        if (until(45_000, 100) { bool("SB.has('رابط کاربری دانشجویی')") && bool("SB.clickText('$re')") }) {
            say("در حال ورود به بخش دانشجویی…")
            // تا عوض‌شدن صفحه (حداکثر ۲٫۵ ثانیه) صبر می‌کنیم؛ بدون مکث ثابت
            until(2_500, 80) { !bool("SB.has('رابط کاربری دانشجویی')") }
        }
    }

    // ───────────────────────── نام کاربر ← نسخه قدیمی ─────────────────────────
    private suspend fun readHeader() {
        val o = call("SB.headerInfo()")?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return
        val n = o.optString("name").trim()
        val c = o.optString("code").trim()
        if (n.isNotEmpty()) userName = n
        if (c.isNotEmpty()) userCode = c
    }

    suspend fun openOldVersion(studentId: String) {
        userName = ""; userCode = ""; userCredit = ""
        // صبر تا داشبورد جدید (تب «تغذیه» / «اعتبار شما»)
        until(40_000, 120) { bool("SB.has('تغذیه')") || bool("SB.has('اعتبار شما')") }

        // نام، کد دانشجویی و اعتبار را از خود صفحه می‌خوانیم (بیشتر از ~۱ ثانیه منتظر نمی‌مانیم؛ اعتبار بعداً زنده خوانده می‌شود)
        until(1_000, 80) {
            if (userName.isEmpty() || userCode.isEmpty()) readHeader()
            if (userCredit.isEmpty()) {
                val c = (str("SB.credit()") ?: "").trim()
                if (c.isNotEmpty()) userCredit = c
            }
            userName.isNotEmpty() && userCode.isNotEmpty()
        }

        // راه سریع: اگر «ورود به نسخه قدیمی» لینک ساده دارد، مستقیم برو (بدون باز و بسته کردن منو)
        val href = str("SB.oldHref()") ?: ""
        if (href.isNotEmpty() && Regex("[?&](token|ticket|code|sso|key|auth|t)=|/(sso|token|auth)", RegexOption.IGNORE_CASE).containsMatchIn(href)) {   // فقط لینکی که خودش ورود را حمل می‌کند
            val before = loadCount
            web.loadUrl(href)
            if (until(15_000, 60) { loadCount > before && bool("SB.isOld()") }) return
        }

        // باز کردن منو: در چیدمان موبایل آیکون سه‌خط، در دسکتاپ نام کاربر
        val mobile = call("window.innerWidth < 800") == "true"
        val order = if (mobile) listOf("SB.clickMenuIcon()", "SB.clickProfile()") else listOf("SB.clickProfile()", "SB.clickMenuIcon()")
        val sees = suspend { bool("SB.has('ورود به نسخه قدیمی')") }
        val end = System.currentTimeMillis() + 90_000
        var k = 0
        while (System.currentTimeMillis() < end) {
            if (sees()) break
            var clicked = false
            for (j in 0..1) {
                if (bool(order[(k + j) % 2])) { clicked = true; k += j; break }
            }
            if (clicked) {
                if (until(2_500, 100) { sees() }) break
                k++
            } else delay(150)
        }
        // منوی باز: اگر چیزی هنوز خوانده نشده، از همین‌جا می‌خوانیم
        if (userName.isEmpty() || userCode.isEmpty()) {
            val info = call("SB.menuInfo()")?.let { runCatching { JSONObject(it) }.getOrNull() }
            if (userName.isEmpty()) userName = (info?.optString("name") ?: "").trim()
            if (userCode.isEmpty()) userCode = (info?.optString("code") ?: "").trim()
            if (userName.isEmpty()) readHeader()
        }
        if (userCode.isEmpty()) userCode = studentId
        if (!until(8_000, 100) { bool("SB.has('ورود به نسخه قدیمی')") && bool("SB.clickText('ورود به نسخه قدیمی')") }) {
            throw IllegalStateException("«ورود به نسخه قدیمی» پیدا نشد.")
        }
    }

    /** اعتبار را دوباره از صفحه‌ی فعلی می‌خواند (اگر پیدا نشد، مقدار قبلی می‌ماند). */
    suspend fun refreshCredit() {
        val c = (str("SB.credit()") ?: "").trim()
        if (c.isNotEmpty()) userCredit = c
    }

    /**
     * به‌محض باز شدن صفحه‌ی قدیمی، تایل «رزرو غذا» را می‌زند و لیست سلف‌ها را برمی‌گرداند.
     * (دیالوگ AJAX است و صفحه عوض نمی‌شود؛ پس هیچ مکث و نشانه‌ی «قدیمی» لازم نیست.)
     */
    suspend fun openReserveDialog(timeoutMs: Long = 90_000): List<String> {
        val t0 = System.currentTimeMillis()
        var lastClick = 0L
        var out = listOf<String>()
        until(timeoutMs, 50) {
            val now = System.currentTimeMillis()
            val j = call("SB.isOld()?SB.selves():[]")
            out = if (j == null) emptyList() else jsonStrings(JSONArray(j))
            if (out.isNotEmpty()) return@until true
            if (now - lastClick > 2_500 && bool("SB.isOld()&&SB.clickSelectSelf()")) lastClick = now
            false
        }
        if (out.isNotEmpty()) refreshCredit()
        return out
    }

    /** مطمئن می‌شود لیست سلف‌ها آماده است (بعد از برگشت): صفحه‌ی خانه‌ی سایت قدیمی را باز و دیالوگ را می‌زند. */
    suspend fun ensureSelvesReady(): List<String> {
        blockHeavy = false
        web.settings.cacheMode = WebSettings.LOAD_DEFAULT
        val j = call("SB.isOld()&&!SB.hasTable()?SB.selves():[]")
        val now = if (j == null) emptyList() else jsonStrings(JSONArray(j))
        if (now.isNotEmpty()) return now
        evalRaw("window.__sbOld=true")
        web.loadUrl(HOME_URL)
        until(60_000, 60) { call("(window.__sbOld?false:SB.isOld())") == "true" }
        return openReserveDialog(60_000)
    }

    suspend fun onTable(): Boolean = bool("SB.hasTable()")

    /** مطمئن می‌شود صفحه‌ی جدول باز است (بعد از برگشت‌ها). */
    suspend fun ensureTable() { if (!bool("SB.hasTable()")) reopenTable() }

    suspend fun confirmSelf(index: Int) {
        bool("SB.selectSelf($index)")
        delay(30)
        val before = loadCount
        if (!until(8_000, 100) { bool("SB.clickConfirmContinue()") }) {
            throw IllegalStateException("دکمه «تایید و ادامه» پیدا نشد.")
        }
        if (!until(90_000, 100) { bool("SB.hasTable()") }) {
            throw IllegalStateException("جدول رزرو باز نشد.")
        }
        tableUrl = web.url
        // اگر همه‌ی روزهای این هفته گذشته‌اند (مثلاً جمعه)، قبل از خواندن جدول مستقیم به هفته‌ی بعد برو
        normalizeCurrentWeek()
        if (readDays().isNotEmpty()) snapshotTable()      // اگر هفته‌ی جاری روزی ندارد (مثلاً جمعه)، days() مستقیم سراغ هفته‌ی بعد می‌رود
    }

    // ───────────────────────── جدول ─────────────────────────
    /** کل جدول را یک‌بار (با اسکرول تا پایین و برگشت) می‌خواند و نگه می‌دارد. */
    suspend fun snapshotTable() {
        var best: Map<String, Map<String, List<String>>> = emptyMap()
        var last: String? = null
        for (round in 0 until 4) {
            until(20_000, 80) { bool("SB.hasTable()") }
            try {
                val info = call("SB.scrollTo(0)")?.let { JSONObject(it) }
                val total = info?.optInt("total", 0) ?: 0
                val step = maxOf(300, (info?.optInt("h", 600) ?: 600) - 100)
                var y = 0
                while (y < total) {
                    call("SB.scrollTo($y)"); delay(12); y += step
                }
                call("SB.scrollTo(0)")
            } catch (e: Exception) { /* مهم نیست */ }
            val raw = call("SB.snapshot()")
            val parsed = if (raw == null || raw == "null") emptyMap() else parseSnapshot(raw)
            if (countFoods(parsed) >= countFoods(best)) best = parsed
            if (raw != null && raw == last && countFoods(parsed) > 0) break
            last = raw
            delay(25)
        }
        table = best
        readReserved()
    }

    private suspend fun readReserved() {
        val raw = call("SB.reserved()") ?: return
        if (raw == "null") return
        runCatching {
            val o = JSONObject(raw)
            val out = LinkedHashMap<String, Map<String, List<Boolean>>>()
            for (k in o.keys()) {
                val d = o.getJSONObject(k)
                val m = LinkedHashMap<String, List<Boolean>>()
                for (meal in d.keys()) { val a = d.getJSONArray(meal); m[meal] = List(a.length()) { a.optInt(it) == 1 } }
                out[k] = m
            }
            reservedMap = out
        }
    }

    /** صفحه را تازه می‌کند و وضع رزروها را دوباره از سایت می‌خواند (بدون تغییر هفته). */
    suspend fun refreshReserved() {
        evalRaw("window.__sbOld=true")
        web.reload()
        val ok = until(10_000, 60) { call("(window.__sbOld?false:SB.hasTable())") == "true" }
        if (!ok) { evalRaw("window.__sbOld=false") }
        readReserved()
    }

    /** برای هر غذای این وعده: آیا قبلاً رزرو شده؟ (هم‌ترتیب با [foods]) */
    fun reservedFlags(day: DayItem, meal: String): List<Boolean> {
        val n = table[day.key]?.get(meal)?.size ?: 0
        val f = reservedMap[day.key]?.get(meal) ?: emptyList()
        return List(n) { f.getOrElse(it) { false } }
    }

    /** بعد از رزرو موفق، حافظه‌ی وضعیت را هم به‌روز می‌کند (فقط یک غذا در هر وعده). */
    fun markReserved(day: DayItem, meal: String, food: String) {
        val names = table[day.key]?.get(meal) ?: return
        val i = names.indexOf(food)
        if (i < 0) return
        val m = reservedMap.toMutableMap()
        val d = (m[day.key] ?: emptyMap()).toMutableMap()
        d[meal] = List(names.size) { it == i }
        m[day.key] = d
        reservedMap = m
    }

    private fun countFoods(m: Map<String, Map<String, List<String>>>) = m.values.sumOf { d -> d.values.sumOf { it.size } }

    private fun parseSnapshot(raw: String): Map<String, Map<String, List<String>>> {
        val o = JSONObject(raw)
        val out = LinkedHashMap<String, Map<String, List<String>>>()
        for (k in o.keys()) {
            val d = o.getJSONObject(k)
            val m = LinkedHashMap<String, List<String>>()
            for (meal in d.keys()) m[meal] = jsonStrings(d.getJSONArray(meal))
            out[k] = m
        }
        return out
    }

    private fun jsonStrings(a: JSONArray): List<String> = List(a.length()) { a.getString(it) }

    /** هفته‌ی نمایش‌داده‌شده: -۱ گذشته (کمرنگ)، ۰ هفته‌ی جاری، ۱ هفته‌ی بعد؛ null = جدولی نیست. */
    private suspend fun weekRel(): Int? = call("SB.weekRel()")?.takeIf { it != "null" }?.toIntOrNull()

    private suspend fun pageReady(): Boolean = bool("SB.pageReady()")

    /** مطمئن می‌شود جدولِ «هفته‌ی جاری» (شامل امروز) باز است؛ اگر هفته‌ی گذشته یا بعد بود، دکمه‌ی «هفته جاری» را می‌زند. */
    suspend fun normalizeCurrentWeek() {
        until(45_000, 60) { pageReady() && (weekRel() != null || bool("SB.noProgram()")) }
        if (weekRel() == 0) return
        if (bool("SB.clickCurrentWeek()")) until(30_000, 60) { pageReady() && weekRel() == 0 }
    }

    /** به هفته‌ی بعد می‌رود؛ اگر هفته‌ی بعد برنامه‌ی غذایی نداشت false برمی‌گرداند. */
    private suspend fun goNextWeek(): Boolean {
        val first = (str("SB.firstDay()") ?: "")
        val changed = suspend {
            pageReady() && (str("SB.firstDay()") ?: "").let { it.isNotEmpty() && it != first }
        }
        val cands = call("SB.nextWeekCands()")?.let { runCatching { JSONArray(it) }.getOrNull() }
        var fired = false
        if (cands != null) for (i in 0 until cands.length()) {
            fired = true
            bool("SB.nextWeekFire($i)")
            if (until(2_500, 50) { changed() }) return true
            val c = cands.getJSONObject(i)
            runCatching { nativeTap(c.getDouble("x").toFloat(), c.getDouble("y").toFloat()) }
            if (until(2_500, 50) { changed() }) return true
        }
        if (!fired && !bool("SB.nextWeek()")) return false
        // اینترنت کند: درخواست رفته و جواب دیر می‌آید
        var ok = false
        until(45_000, 60) {
            if (changed()) { ok = true; return@until true }
            bool("SB.noProgram()") && !bool("SB.hasTable()")
        }
        return ok
    }

    /** به هفته‌ی موردنظر (۰ = جاری، ۱ = بعد) می‌رود. */
    suspend fun goToWeek(target: Int): Boolean {
        val rel = weekRel()
        if (rel == target) return true
        normalizeCurrentWeek()
        if (target >= 1) return goNextWeek()
        return weekRel() == 0
    }

    /** روزهای جدول (فقط از امروز به بعد)؛ اگر هفته‌ی جاری روزی ندارد، فقط یک‌بار به هفته‌ی بعد سر می‌زند. */
    suspend fun days(): List<DayItem> {
        until(60_000, 100) { bool("SB.hasTable()") }          // اینترنت ضعیف: صبر کن جدول برسد
        if (weekRel() == 1) { val n = readDays(); if (n.isNotEmpty()) return n }   // همین حالا هفته‌ی بعد باز است: دکمه‌ی «هفته جاری» را نزن
        normalizeCurrentWeek()
        val first = readDays()
        if (first.isNotEmpty()) return first
        if (!bool("SB.hasTable()")) return emptyList()
        say("در حال رفتن به هفته بعد…")
        if (goNextWeek()) {
            snapshotTable()
            val next = readDays()
            if (next.isNotEmpty()) return next
        }
        goToWeek(0)                       // برنامه‌ای نبود: به هفته‌ی جاری برگرد
        return emptyList()
    }

    private suspend fun readDays(): List<DayItem> {
        val j = call("SB.dayList()") ?: return emptyList()
        val a = JSONArray(j)
        val week = if (weekRel() == 1) 1 else 0
        // جمعه غذا ندارد: هفته تمام شده و باید سراغ هفته‌ی بعد رفت
        return List(a.length()) {
            val o = a.getJSONObject(it)
            DayItem(o.getString("key"), o.getString("label"), o.optBoolean("today"), week)
        }.filter { !it.label.contains("جمعه") }
    }

    fun mealCounts(day: DayItem): List<Int> = MEALS.map { table[day.key]?.get(it)?.size ?: 0 }

    fun foods(day: DayItem, meal: String): List<String> {
        val names = table[day.key]?.get(meal) ?: emptyList()
        names.forEachIndexed { i, n -> foodInfo["${day.key}|$meal|$n"] = i to names.size }
        return names
    }

    /** برگشت به صفحه‌ی جدول (بعد از توقف رصد یا پایان کار). */
    suspend fun reopenTable() {
        blockHeavy = false
        web.settings.cacheMode = WebSettings.LOAD_DEFAULT
        val u = tableUrl ?: return
        evalRaw("window.__sbOld=true")
        web.loadUrl(u)
        until(60_000, 100) { call("(window.__sbOld?false:SB.hasTable())") == "true" }
        snapshotTable()
    }

    // ───────────────────────── QR غذا (سامانه‌ی جدید) ─────────────────────────
    private var leftIsLater = true          // در چیدمان راست‌به‌چپ معمولاً فلش چپ = صفحه‌ی بعد؛ اگر برعکس بود خودش اصلاح می‌شود

    private suspend fun qrRange(): Pair<String, String>? {
        val raw = call("SB.qrRange()") ?: return null
        return runCatching { JSONArray(raw).let { it.getString(0) to it.getString(1) } }.getOrNull()
    }

    /** صفحه‌ی «تغذیه ← وضعیت رزروها» را باز می‌کند (اگر نشست سماد نبود، دوباره وارد می‌شود). */
    /** صفحه‌ی غذا در سامانه‌ی جدید را باز می‌کند (اگر نشست نبود، دوباره وارد می‌شود). نتیجه: grid | menu | "" */
    private suspend fun loadFood(id: String, pw: String): String {
        mainError = false
        web.loadUrl(FOOD_URL)
        var state = ""
        var menuSince = 0L
        until(40_000, 120) {
            state = when {
                bool("SB.qrHasGrid()") -> "grid"
                // «وضعیت رزروها» عنوان خود جدول هم هست؛ چند لحظه صبر کن تا جدول کامل کشیده شود، بعد «منو» حساب کن
                bool("SB.has('وضعیت رزروها')") -> { if (menuSince == 0L) menuSince = System.currentTimeMillis(); if (System.currentTimeMillis() - menuSince > 3_000) "menu" else "" }
                bool("SB.hasLoginFields()") -> "login"
                else -> ""
            }
            state.isNotEmpty()
        }
        if (state == "login") {
            if (id.isBlank() || pw.isBlank()) return ""
            web.loadUrl(LOGIN_URL)
            login(id, pw)
            chooseStudentInterface()
            web.loadUrl(FOOD_URL)
            if (!until(40_000, 120) { bool("SB.has('وضعیت رزروها')") || bool("SB.qrHasGrid()") }) return ""
            state = if (bool("SB.qrHasGrid()")) "grid" else "menu"
        }
        return state
    }

    /** صفحه‌ی «تغذیه ← وضعیت رزروها» را باز می‌کند. */
    private suspend fun openStatusPage(id: String, pw: String, force: Boolean = false): Boolean {
        if (!force && bool("SB.qrHasGrid()")) return true
        reloaded = true
        trace("منو")
        val state = loadFood(id, pw)
        if (state.isEmpty()) return false
        if (state == "grid") return true
        // کاشی «وضعیت رزروها» را در صفحه‌ی اصلی بزن و تا آمدن جدول صبر کن
        until(10_000, 100) { bool("SB.qrOpenTile()") }
        if (until(8_000, 120) { bool("SB.qrHasGrid()") }) return true
        // کلیک نتیجه نداد: مستقیم آدرس جدول را باز کن
        web.loadUrl(RESERVES_URL)
        return until(25_000, 150) { bool("SB.qrHasGrid()") }
    }

    /** مثل readWallet ولی اگر مرورگر مشغول (مثلاً در حال گرفتن QR) باشد، منتظر نمی‌ماند و صفر برمی‌گرداند. */
    suspend fun readWalletIdle(id: String, pw: String): String? {
        if (!busyLock.tryLock()) return null
        try {
            needFresh = true
            if (loadFood(id, pw).isEmpty()) return null
            var c = ""
            until(10_000, 200) { c = (str("SB.credit()") ?: "").trim(); c.isNotEmpty() }
            return c.ifEmpty { null }
        } finally { busyLock.unlock() }
    }

    /** اعتبار واقعی کیف پول را (زنده) از صفحه‌ی اصلی سماد می‌خواند؛ برای نمایش اعتبار به‌روز. */
    suspend fun readWallet(id: String, pw: String): String? = busyLock.withLock {
        needFresh = true
        if (loadFood(id, pw).isEmpty()) return@withLock null
        var c = ""
        until(15_000, 200) { c = (str("SB.credit()") ?: "").trim(); c.isNotEmpty() }
        c.ifEmpty { null }
    }

    /** در «وضعیت رزروها» به صفحه‌ی هفته‌ای می‌رود که این روز در آن است (تاریخ‌ها را مقایسه می‌کند). */
    private var traceT0 = 0L
    private val traceSb = StringBuilder()
    private fun traceStart(t: Long) { traceT0 = t; traceSb.setLength(0) }
    private fun trace(s: String) { traceSb.append(s).append(' ').append((System.currentTimeMillis() - traceT0) / 100 / 10.0).append("s · ") }
    private fun traceLog(): String = traceSb.toString()

    private fun padKey(k: String) = k.split('/').joinToString("/") { it.trim().padStart(2, '0') }

    /** فلش صفحه‌ی بعد/قبل را می‌زند (کلیک جاوااسکریپتی، بعد لمس واقعی، روی چند نامزد) تا تاریخ‌های جدول عوض شوند. */
    private suspend fun turnPage(side: String, before: String): Boolean {
        val moved = suspend { qrRange().let { it != null && it.first != before } }
        // روش قدیمیِ تست‌شده: فلش کنار «صفحه x از y»
        if (bool("SB.qrPage('$side')") && until(8_000, 100) { moved() }) return true
        // روش تکمیلی: چند نامزد فلش (کلیک جاوااسکریپتی و بعد لمس واقعی)
        val cj = call("SB.qrPageCands('$side')")?.let { runCatching { JSONArray(it) }.getOrNull() } ?: return false
        for (i in 0 until cj.length()) {
            bool("SB.qrPageFire($i)")
            if (until(2_500, 80) { moved() }) return true
            val c = cj.getJSONObject(i)
            runCatching { nativeTap(c.getDouble("x").toFloat(), c.getDouble("y").toFloat()) }
            if (until(2_500, 80) { moved() }) return true
        }
        return false
    }

    /** اگر تاریخ‌ها خوانده نشدند یا ورق زدن نشد، false می‌دهد؛ ولی فراخوان‌کننده به‌هر حال روی صفحه‌ی فعلی کلیک می‌کند (منطق قدیمی). */
    private suspend fun moveToWeek(rawKey: String): Boolean {
        val dayKey = padKey(rawKey)
        if (!until(6_000, 150) { qrRange() != null }) return false
        repeat(12) {
            val rg = qrRange() ?: return false
            if (dayKey >= rg.first && dayKey <= rg.second) return true
            val later = dayKey > rg.second
            val side = if (later == leftIsLater) "left" else "right"
            if (!turnPage(side, rg.first)) return false
            val nr = qrRange() ?: return false
            if ((nr.first > rg.first) != later) leftIsLater = !leftIsLater      // جهت فلش برعکس بود
        }
        return false
    }

    private suspend fun downloadBitmap(url: String): android.graphics.Bitmap? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            c.connectTimeout = 8_000; c.readTimeout = 8_000
            CookieManager.getInstance().getCookie(url)?.let { c.setRequestProperty("Cookie", it) }
            try { android.graphics.BitmapFactory.decodeStream(c.inputStream) } finally { c.disconnect() }
        }.getOrNull()
    }

    /** QR غذای رزروشده‌ی یک روز و وعده را از «وضعیت رزروها» می‌گیرد (با مرورگر دومِ موازی؛ رصد اصلی دست‌نخورده می‌ماند). */
    private var needFresh = false
    private var reloaded = false
    private var lastQrCell = ""
    private var lastQrHash = 0

    fun markStale() { needFresh = true }

    suspend fun fetchQr(weekday: String, dayKey: String, meal: String, id: String, pw: String, today: Boolean = false, food: String = ""): QrResult = busyLock.withLock {
        try { fetchQrLocked(weekday, dayKey, meal, id, pw, today, food) }
        catch (e: kotlinx.coroutines.CancellationException) { needFresh = true; throw e }      // وسط کار قطع شد: دفعه‌ی بعد صفحه‌ی تازه
    }

    /** پنجره‌ی QR را می‌بندد و صبر می‌کند واقعاً بسته شود (بسته‌نشدنِ پنجره‌ی قبلی علت کندی غذای دوم بود). */
    private suspend fun ensureQrClosed(): Boolean {
        if (!bool("SB.qrDialogOpen()")) return true
        // از نرم‌ترین تا تهاجمی‌ترین روش: دکمه‌ی بستن، Esc، پرده‌ی پشت پنجره، لمس بیرون
        for (level in 0..3) {
            bool("SB.qrClose($level)")
            if (until(700, 60) { !bool("SB.qrDialogOpen()") }) return true
        }
        return false
    }

    /** بعد از باز شدن پنجره‌ی QR: تصویر و شماره‌ی زیر آن را می‌خواند و پنجره را می‌بندد. */
    private suspend fun captureQr(cell: String, allowOld: Boolean = false, log: String = ""): QrResult {
        var o: JSONObject? = null
        var hash = 0
        for (attempt in 0 until 4) {
            evalRaw("SB.qrStart($allowOld)")
            var out = ""
            until(8_000, 60) { out = str("window.__sbQr") ?: ""; out.isNotEmpty() }
            o = runCatching { JSONObject(out) }.getOrNull()
            hash = o?.optString("img").hashCode()
            // پنجره‌ی قبلی هنوز QR غذای دیگر را نشان می‌دهد؟ (QR دو غذای مختلف هیچ‌وقت یکسان نیست) کمی صبر و دوباره بگیر
            if (o != null && lastQrCell.isNotEmpty() && lastQrCell != cell && hash == lastQrHash && attempt < (if (allowOld) 3 else 1)) { delay(if (allowOld) 900 else 500); continue }
            break
        }
        if (o == null) { needFresh = true; return QrResult(null, "", "QR code خوانده نشد.", log) }
        // عنصر قدیمی هنوز QR غذای قبلی را نشان می‌دهد (به‌روز نشده): QR اشتباه نشان نمی‌دهیم
        if (allowOld && lastQrCell.isNotEmpty() && lastQrCell != cell && hash == lastQrHash) { ensureQrClosed(); needFresh = true; return QrResult(null, "", "QR تازه بارگذاری نشد. دوباره تلاش کنید.", log) }
        val text = o.optString("text")
        var bmp: android.graphics.Bitmap? = null
        val img = o.optString("img")
        if (img.startsWith("data:image")) {
            val bytes = android.util.Base64.decode(img.substringAfter("base64,"), android.util.Base64.DEFAULT)
            bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } else if (o.optString("url").startsWith("http")) {
            bmp = downloadBitmap(o.optString("url"))
        }
        if (bmp != null) { lastQrCell = cell; lastQrHash = hash }
        ensureQrClosed()                  // (بسته‌نشدن دیگر باعث بارگذاری مجدد صفحه نمی‌شود؛ کلیک بعدی خودش می‌نشیند)
        return if (bmp != null) QrResult(bmp, text, null, log) else QrResult(null, "", "QR code خوانده نشد.", log)
    }

    private suspend fun fetchQrLocked(weekday: String, dayKey: String, meal: String, id: String, pw: String, today: Boolean, food: String): QrResult {
        val cell = "$dayKey|$meal"
        val t00 = System.currentTimeMillis()
        traceStart(t00)
        var err = ""
        val clickJs = "SB.qrClick(${q(weekday)},${q(meal)},${q(dayKey)},$today)"
        // دور اول با صفحه‌ی فعلی (سریع)؛ اگر نشد، یک دور با صفحه‌ی کاملاً تازه
        for (round in 0..1) {
            err = ""
            if (round == 1) needFresh = true
            val fresh = needFresh
            trace(if (needFresh) "بارگذاری‌تازه" else "صفحه‌ی‌فعلی")
            reloaded = false
            if (!openStatusPage(id, pw, force = needFresh)) { err = "صفحه‌ی «وضعیت رزروها» باز نشد. اینترنت را بررسی کنید."; needFresh = true; continue }
            needFresh = false
            trace("جدول")
            if (!moveToWeek(dayKey)) trace("هفته‌نامعلوم")      // مثل نسخه‌های قبل: به‌هر حال روی صفحه‌ی فعلی کلیک می‌کنیم
            if (fresh || reloaded) bool("SB.markOld()")          // تصویرهای دائمیِ بزرگ صفحه هیچ‌وقت «QR» حساب نشوند
            ensureQrClosed()
            // روی آیکون تقاطع «ردیف روز × ستون وعده» می‌زنیم. رنگ فقط برای پیام خطاست
            var kind = ""
            var why = ""
            var shown = false
            val tEnd = System.currentTimeMillis() + if (round == 0) 10_000 else 15_000
            var useOld = false
            var clicks = 0
            while (System.currentTimeMillis() < tEnd) {
                val sig0 = (str("SB.dlgSig()") ?: "0").toIntOrNull() ?: 0
                val r = str(clickJs)?.let { runCatching { JSONObject(it) }.getOrNull() }
                if (r == null || !r.optBoolean("found")) { why = r?.optString("why") ?: ""; delay(250); continue }
                kind = r.optString("kind"); why = ""
                clicks++
                trace("کلیک$clicks($kind/${r.optString("how")})")
                // بعد از کلیک: اگر پنجره (یا لودینگ آن) باز شد صبور می‌مانیم تا QR بیاید؛ فقط اگر هیچ اتفاقی نیفتاد دوباره کلیک می‌کنیم
                val c0 = System.currentTimeMillis()
                var opened = false
                val noEffectMs = if (kind == "none") 1_500L else 3_500L
                while (System.currentTimeMillis() - c0 < 14_000) {
                    if (bool("SB.qrFind(false)")) { shown = true; break }
                    if (!opened && ((str("SB.dlgSig()") ?: "0").toIntOrNull() ?: 0) > sig0) { opened = true; trace("پنجره‌باز") }
                    if (!opened && System.currentTimeMillis() - c0 > noEffectMs) break
                    // پنجره باز است ولی تصویرش همان عنصر قدیمیِ دوباره‌استفاده‌شده است
                    if (opened && System.currentTimeMillis() - c0 > 5_000 && bool("SB.qrFind(true)")) { useOld = true; shown = true; trace("عنصرقدیمی"); break }
                    delay(70)
                }
                if (shown) break
                if (opened) ensureQrClosed()         // پنجره‌ی نیمه‌کاره بسته شود تا کلیک بعدی تمیز باشد
                delay(120)
            }
            if (shown) { trace("QR"); return captureQr(cell, useOld, traceLog()) }
            err = when {
                why == "meal" -> "ستون «$meal» در «وضعیت رزروها» پیدا نشد."
                why == "day" -> "ردیف «$weekday» در «وضعیت رزروها» پیدا نشد."
                kind == "orange" -> "این غذا تحویل گرفته شده (آیکون زرد) و QR code فعال ندارد."
                kind == "none" -> "در «وضعیت رزروها» برای این وعده رزرو فعالی دیده نشد."
                kind.isNotEmpty() -> "QR code نمایش داده نشد. دوباره تلاش کنید."
                else -> "آیکون «$weekday · $meal» در «وضعیت رزروها» پیدا نشد."
            }
            needFresh = true
            if (kind == "orange") break
        }
        // راه دوم برای غذای امروز: دکمه‌ی «کد تحویل» روی کارت وعده در صفحه‌ی اصلی سماد
        if (today && food.isNotEmpty() && !err.contains("تحویل گرفته شده")) {
            if (loadFood(id, pw).isNotEmpty()) {
                needFresh = true
                val cardJs = "SB.qrCardClick(${q(meal)},${q(food)})"
                if (until(8_000, 200) { bool(cardJs) } && until(6_000, 80) { bool("SB.qrFind()") }) {
                    val r = captureQr(cell)
                    if (r.image != null) return r
                }
            }
        }
        val diag = if (err.contains("تحویل گرفته شده")) "" else " [${str("SB.qrDiag()") ?: "-"} ${str("SB.qrRowDump(${q(weekday)},${q(meal)},${q(dayKey)},$today)") ?: ""} t=${(System.currentTimeMillis() - t00) / 1000}s]"
        return QrResult(null, "", err + diag, traceLog())
    }

    // ───────────────────────── افزایش اعتبار (سایت قدیمی) ─────────────────────────
    /**
     * روی همان صفحه‌ی سایت قدیمی (جدول غذا یا پنجره‌ی انتخاب سلف) دکمه‌ی آبی «افزایش اعتبار» را می‌زند،
     * مبلغ (ریال) را می‌نویسد، دکمه‌های پرداخت را می‌زند و در لحظه‌ی رفتن به درگاه بانک می‌ایستد؛
     * درگاه در مرورگر خود گوشی باز می‌شود (نه داخل برنامه).
     */
    suspend fun startTopup(rial: Long): PayResult = busyLock.withLock {
        try { topupLocked(rial) }
        finally { payWatch = false }
    }

    private fun parsePay(info: String): PayResult {
        val o = JSONObject(info)
        val action = o.getString("a")
        val fields = o.getJSONArray("f").let { a -> List(a.length()) { a.getJSONArray(it).let { p -> p.getString(0) to p.getString(1) } } }
        if (o.optString("m") == "post") return PayResult(action = action, fields = fields)
        val qs = fields.joinToString("&") { java.net.URLEncoder.encode(it.first, "UTF-8") + "=" + java.net.URLEncoder.encode(it.second, "UTF-8") }
        return PayResult(url = if (qs.isEmpty()) action else action + (if (action.contains('?')) "&" else "?") + qs)
    }

    /** لمس واقعی (MotionEvent) روی نقطه‌ای از WebView؛ مختصات به پیکسل. */
    private suspend fun nativeTap(x: Float, y: Float) {
        web.requestFocus()
        val t = android.os.SystemClock.uptimeMillis()
        val d = android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, x, y, 0)
        web.dispatchTouchEvent(d); d.recycle()
        delay(70)
        val u = android.view.MotionEvent.obtain(t, android.os.SystemClock.uptimeMillis(), android.view.MotionEvent.ACTION_UP, x, y, 0)
        web.dispatchTouchEvent(u); u.recycle()
    }

    /** کادر مبلغ را لمس می‌کند، پاک می‌کند و رقم‌به‌رقم با کلید واقعی می‌نویسد. */
    private suspend fun typeAmount(rial: Long) {
        val r = str("SB.amtRect()")?.takeIf { it.isNotEmpty() }?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return
        nativeTap(r.getDouble("x").toFloat(), r.getDouble("y").toFloat())
        delay(200)
        bool("SB.amtClear()")
        for (ch in rial.toString()) {
            val code = android.view.KeyEvent.KEYCODE_0 + (ch - '0')
            web.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code))
            web.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code))
            delay(30)
        }
        runCatching {
            val im = web.context.getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
            im.hideSoftInputFromWindow(web.windowToken, 0)
        }
        delay(150)
    }

    private suspend fun topupLocked(rial: Long): PayResult {
        payWatch = true; payUrl = null; payResult = null
        onTopupStep("در حال پیدا کردن «افزایش اعتبار»…")
        val tapJs = "SB.tapText('افزایش اعتبار',false)"
        var ok = until(6_000, 150) { bool(tapJs) }
        if (!ok && tableUrl != null) {            // صفحه‌ی فعلی جدول نیست: جدول را باز کن و دوباره بجوی
            reopenTable()
            payWatch = true; payUrl = null
            ok = until(12_000, 150) { bool(tapJs) }
        }
        if (!ok) return PayResult(error = "دکمه‌ی «افزایش اعتبار» در سایت قدیمی پیدا نشد. (${str("SB.btnDump()") ?: ""})")
        onTopupStep("در حال باز کردن صفحه‌ی افزایش اعتبار…")
        var amountOk = false
        var seenLoads = loadCount
        var lastTap = 0L
        var sadadDone = false
        var amountAt = 0L
        var payTaps = 0
        var transferTaps = 0
        var typed = false
        var presetDone = false
        var attempt = 0          // چند بار بعد از زدن «پرداخت» همان صفحه دوباره بارگذاری شد (هر بار روش دیگری امتحان می‌شود)
        var tapsOnPage = 0
        var lastHint = ""
        val end = System.currentTimeMillis() + 80_000
        while (System.currentTimeMillis() < end) {
            payResult?.let { return it }
            payUrl?.let { return PayResult(url = it) }
            val info = str("SB.payInfo()") ?: ""
            if (info.isNotEmpty()) return parsePay(info)
            bool("SB.hookPay()")
            if (loadCount != seenLoads) {
                seenLoads = loadCount
                if (tapsOnPage > 0) { attempt++; lastHint = (str("SB.pageHint()") ?: lastHint) }
                amountOk = false; typed = false; presetDone = false; sadadDone = false; payTaps = 0; tapsOnPage = 0
            }      // صفحه‌ی تازه: کادر مبلغ دوباره پر شود
            // مرحله‌ی دوم: صفحه‌ی «روش پرداخت» (درگاه سداد پیش‌فرض) ← «انتقال به صفحه پرداخت»
            if (System.currentTimeMillis() - lastTap > 1_200) {
                var transfer = false
                val hasTransfer = TRANSFER_BUTTONS.any { bool("SB.hasBtn(${q(it)})") }
                if (hasTransfer) {
                    if (!sadadDone) { sadadDone = true; bool("SB.tapText('درگاه سداد',false,false)"); delay(400) }
                    for (t in TRANSFER_BUTTONS) {
                        if (bool("SB.tapText(${q(t)},true,true)")) { transfer = true; break }
                    }
                    if (transfer) {
                        lastTap = System.currentTimeMillis(); transferTaps++
                        onTopupStep("در حال اتصال به درگاه بانک…")
                        delay(200); continue
                    }
                }
            }
            // مرحله‌ی اول: کادر مبلغ ← «پرداخت». هر صفحه فقط یک‌بار مبلغ نوشته می‌شود (نوشتن مکرر صفحه‌کلید را باز و بسته می‌کرد).
            // اگر بعد از زدن «پرداخت» همان صفحه برگشت، دفعه‌ی بعد روش دیگری امتحان می‌شود:
            //   ۰) نوشتن با جاوااسکریپت + لمس واقعیِ «پرداخت»   ۱) لمس واقعیِ دکمه‌ی مبلغ آماده   ۲) تایپ واقعی با کلید
            if (!amountOk) {
                val v = str("SB.setAmount($rial)") ?: ""
                if (v.isNotEmpty()) {
                    amountOk = true; amountAt = System.currentTimeMillis()
                    if (attempt == 1 && !presetDone) {
                        presetDone = true
                        val pj = str("SB.presetRect($rial)")?.takeIf { it.isNotEmpty() }?.let { runCatching { JSONObject(it) }.getOrNull() }
                        if (pj != null) { onTopupStep("در حال انتخاب مبلغ…"); nativeTap(pj.getDouble("x").toFloat(), pj.getDouble("y").toFloat()); delay(400) }
                    } else if (attempt >= 2 && !typed) {
                        typed = true; onTopupStep("در حال نوشتن مبلغ…"); runCatching { typeAmount(rial) }
                    }
                    onTopupStep("در حال ثبت مبلغ…")
                }
            } else if (System.currentTimeMillis() - amountAt > 800 && System.currentTimeMillis() - lastTap > 2_000) {
                if (attempt >= 3) {
                    return PayResult(error = "دکمه‌ی «پرداخت» زده شد ولی سایت جلو نرفت. (${lastHint.ifEmpty { str("SB.pageHint()") ?: "" }} · ${str("SB.formDump()") ?: ""} · ${str("SB.btnDump()") ?: ""})")
                }
                val pr = str("SB.payRect()")?.takeIf { it.isNotEmpty() }?.let { runCatching { JSONObject(it) }.getOrNull() }
                if (pr != null) {
                    lastTap = System.currentTimeMillis(); payTaps++; tapsOnPage++
                    onTopupStep("در حال رفتن به انتخاب درگاه…")
                    nativeTap(pr.getDouble("x").toFloat(), pr.getDouble("y").toFloat())
                    if (payTaps >= 2) bool("SB.tapText('پرداخت',true,true)")
                    if (payTaps >= 3) bool("SB.submitAmount()")
                } else if (bool("SB.tapText('پرداخت',true,true)")) {
                    lastTap = System.currentTimeMillis(); payTaps++; tapsOnPage++
                    onTopupStep("در حال رفتن به انتخاب درگاه…")
                }
            }
            delay(200)
        }
        payResult?.let { return it }
        payUrl?.let { return PayResult(url = it) }
        return PayResult(error = "به صفحه‌ی بانک نرسید. (${str("SB.btnDump()") ?: ""})")
    }

    // ───────────────────────── رصد سبد سبز ─────────────────────────
    private suspend fun scan(day: DayItem, meal: String, food: String, mark: Boolean, fresh: Boolean = false): List<FoodCard>? {
        val (idx, cnt) = foodInfo["${day.key}|$meal|$food"] ?: (-1 to 0)
        val core = "SB.scan(${q(day.key)},${q(meal)},${q(food)},$mark,$idx,$cnt)"
        // fresh: تا صفحه‌ی قبل از رفرش هنوز باز است (نشانه‌ی __sbOld)، نتیجه‌اش را قبول نکن
        val j = call(if (fresh) "(window.__sbOld?{stale:1}:$core)" else core) ?: return null
        val o = JSONObject(j)
        if (o.has("stale")) return null
        dayMissing = o.optBoolean("headerFound", true) && !o.optBoolean("dayFound", true)
        val a = o.optJSONArray("cards") ?: return emptyList()
        return List(a.length()) {
            val c = a.getJSONObject(it)
            FoodCard(c.getString("name"), c.getString("state"), c.optBoolean("target"))
        }
    }

    /** آیا سایت نوشته «غذای آزاد کافی برای ثبت رزرو شما یافت نشد…»؟ (پنجره‌ی هشدار یا متن صفحه) */
    private suspend fun noFreeFood(): Boolean {
        val alert = lastAlert
        if (alert.isNotEmpty() && bool("SB.noFreeText(${q(alert)})")) return true
        return bool("SB.noFoodMsg()")
    }

    /**
     * بعد از «تایید»: reserved | nofree | error | unknown
     * موفقیت فقط وقتی اعلام می‌شود که صفحه‌ی تازه‌ی سرور، غذا را «رزروشده» نشان دهد و پیام خطایی (مثل «اعتبار شما کم است») نباشد.
     * تیک‌خوردن کادر روی صفحه‌ی قدیمی دلیل رزرو نیست.
     */
    private suspend fun afterSubmit(day: DayItem, meal: String, food: String, baseline: String): String {
        // مهم: تا جواب سرور نیامده، هیچ رفرشی انجام نمی‌شود (رفرش وسط ارسال، درخواست را قطع و نوبت را می‌سوزاند).
        val t0 = System.currentTimeMillis()
        var freshSince = 0L
        while (System.currentTimeMillis() - t0 < 25_000) {
            val c0 = System.currentTimeMillis()
            bool("SB.confirmModal()")                          // اگر بعد از «تایید» پنجره‌ی «بله» آمد
            val notice = lastNotice
            if (notice.isNotEmpty()) {
                if (bool("SB.noFreeText(${q(notice)})")) return "nofree"
                return judge(notice.trim(), day, meal, food)
            }
            if (lastAlert.isNotEmpty() && bool("SB.noFreeText(${q(lastAlert)})")) return "nofree"
            if (bool("SB.noFoodMsg()")) return "nofree"
            val err = (str("SB.errorText()") ?: "").trim()
            if (err.isNotEmpty() && (err != baseline || ERR_WORDS.containsMatchIn(err))) {
                return judge(err, day, meal, food)
            }
            val isNew = call("(window.__sbOld?false:true)") == "true"
            if (isNew) {
                if (freshSince == 0L) freshSince = System.currentTimeMillis()
                val card = scan(day, meal, food, false)?.firstOrNull { it.target }
                if (card != null && card.state == "reserved") return "reserved"
                if (card != null && card.state == "basket") return "again"          // صفحه‌ی تازه، سبد دوباره آمده: همان لحظه دوباره بزن
                if (System.currentTimeMillis() - freshSince > 1_500) return "fresh"  // صفحه‌ی تازه: سبد رفته و تیک نخورده = صف
            } else if (System.currentTimeMillis() - t0 > 8_000) return "unknown"    // جواب بدون صفحه‌ی تازه و بی‌پیام
            delay(maxOf(40L, 80L - (System.currentTimeMillis() - c0)))
        }
        return "unknown"
    }

    /**
     * پیام سایت (مثلاً نوار زرد) همیشه خطا نیست؛ سایت پیام موفقیت را هم گاهی زرد نشان می‌دهد.
     * پس هر پیامی را با وضع واقعی جدول (تیک غذا در صفحه‌ی تازه‌ی سرور) می‌سنجیم.
     */
    private suspend fun judge(msg: String, day: DayItem, meal: String, food: String): String {
        if (isReservedOnServer(day, meal, food)) return "reserved"
        lastError = msg
        lastLowCredit = false
        // فقط کمبود اعتبار (سایت گاهی اول پیام کلی می‌دهد و «اعتبار کم است» کمی بعد می‌آید) یا رزرو تکراری، پایان‌دهنده است
        if (LOW_CREDIT.containsMatchIn(msg) || until(1_200, 150) { bool("SB.lowCredit()") }) {
            lastLowCredit = true
            refreshCredit()
            return "error"
        }
        if (DUPLICATE.containsMatchIn(msg)) return "error"
        // بقیه‌ی پیام‌ها (مثل «امکان خرید غذای آزاد فراهم نشد») یعنی کسی زودتر گرفت: در صف می‌مانیم و رفرش را ادامه می‌دهیم
        return "nofree"
    }

    /** صفحه را تازه از سرور می‌گیرد و می‌بیند تیک همین غذا خورده است یا نه. */
    private suspend fun isReservedOnServer(day: DayItem, meal: String, food: String): Boolean {
        evalRaw("window.__sbOld=true")
        web.reload()
        val end = System.currentTimeMillis() + 8_000
        while (System.currentTimeMillis() < end) {
            val cards = scan(day, meal, food, false, fresh = true)
            if (cards != null) {
                val c = cards.firstOrNull { it.target }
                if (c != null) return c.state == "reserved"
                if (!pageReady()) { delay(40); continue }
                return false
            }
            delay(40)
        }
        return false
    }

    /**
     * تا آمدن سبد سبز صفحه را رفرش و بررسی می‌کند.
     * اگر سبد را دیگری زودتر گرفته باشد («غذای آزاد کافی… یافت نشد»)، در صف می‌مانیم
     * و با رفرش سریع‌تر ادامه می‌دهیم تا نوبت ما برسد.
     * نتیجه: reserved | already | unconfirmed | failed
     */
    suspend fun watch(day: DayItem, meal: String, food: String, intervalMs: Long = 300): String {
        blockHeavy = true
        web.settings.cacheMode = WebSettings.LOAD_NO_CACHE       // هر رفرش حتماً صفحه‌ی تازه از سرور
        var netNoted = false
        var awaitPage = false
        var attempted = false
        var queued = false
        var skipReload = false
        var ticks = 0
        try {
            while (true) {
                val t0 = System.currentTimeMillis()
                // منتظر «سند تازه» می‌مانیم (نه صفحه‌ی قبل از رفرش) و همان لحظه که کارت‌ها آماده شد بررسی می‌کنیم
                var card: FoodCard? = null
                var gotFresh = false
                var healed = false
                // به‌جای وارسی مداوم JS، تا نمایش صفحه‌ی تازه منتظر علامت WebView می‌مانیم (باتری کمتر)
                if (awaitPage) { withTimeoutOrNull(8_000) { pageSignal.receive() }; awaitPage = false }
                val end = System.currentTimeMillis() + 8_000
                while (System.currentTimeMillis() < end) {
                    val cards = scan(day, meal, food, true, fresh = true)
                    if (cards != null) {
                        gotFresh = true
                        card = cards.firstOrNull { it.target }
                        // صفحه هنوز کامل نیامده و غذا پیدا نشده یا «بدون سبد» دیده شده: چند لحظه صبر و دوباره بخوان
                        if ((card == null || card.state == "none") && !pageReady()) { delay(40); continue }
                        if (card != null) break
                        if (dayMissing) {
                            // صفحه هنوز کامل نیامده؟ صبر کن؛ فقط وقتی صفحه کامل است و هفته‌اش غلط است جابه‌جا شو
                            if (!pageReady()) { delay(40); continue }
                            val rel = weekRel()
                            if (!healed && rel != null && rel != day.week) {
                                healed = true
                                say("در حال رفتن به هفته‌ی درست…")
                                goToWeek(day.week)
                                say("")
                                continue
                            }
                        }
                        break
                    }
                    delay(30)
                }
                if (!gotFresh) {
                    // فقط وقتی بارگذاری واقعاً خطا داد (سایت بالا نیامد / اینترنت قطع شد) پیام اینترنت نشان بده
                    if (mainError && !netNoted) { netNoted = true; say("اینترنت شما ضعیف است یا سایت در دسترس نیست…") }
                    // رفرش اثر نکرد (مثلاً صفحه با POST آمده بود): آدرس جدول را مستقیم و تازه باز کن
                    val u = tableUrl
                    while (pageSignal.tryReceive().isSuccess) { }
                    if (u != null) { evalRaw("window.__sbOld=true"); web.loadUrl(u) } else web.reload()
                    awaitPage = true
                    delay(200)
                    continue
                }
                if (netNoted) { netNoted = false; mainError = false; say("") }
                ticks++
                onTick(ticks)
                if (card != null && card.state != "basket" && ticks % 4 == 1) refreshCredit()      // اعتبار زنده
                if (card != null) {
                    if (card.state == "reserved") return if (attempted) "reserved" else "already"
                    if (card.state == "basket") {
                        say("سبد سبز آمد! در حال رزرو…")
                        lastAlert = ""; lastNotice = ""
                        // ۱) کلیک روی سبد. فقط وقتی کادر «تیک‌نخورده» است کلیک می‌کنیم (کلیکِ دوم روی کادر تیک‌خورده آن را برمی‌داشت
                        //    و «تایید» بدونِ انتخاب زده می‌شد؛ سایت هم پیام «غذای آزاد یافت نشد» می‌داد و برنامه با خودش رقابت می‌کرد).
                        var modal = false
                        var checked = false
                        var lastClick = 0L
                        val c0 = System.currentTimeMillis()
                        while (System.currentTimeMillis() - c0 < 6_000) {
                            if (bool("SB.confirmModal()")) { modal = true; break }
                            if (bool("SB.cbChecked()")) { checked = true; break }
                            if (lastNotice.isNotEmpty() || lastAlert.isNotEmpty()) break          // سایت همین حالا جواب داد
                            if (System.currentTimeMillis() - lastClick > 2_500) { bool("SB.clickAct()"); lastClick = System.currentTimeMillis() }
                            delay(25)
                        }
                        evalRaw("window.__sbOld=true")                  // از اینجا تا آمدن جواب سرور رفرش ممنوع است
                        // ۲) «تایید» سبز بلافاصله بعد از تیک‌خوردن
                        var pressed = false
                        if (checked || modal) {
                            val s0 = System.currentTimeMillis()
                            while (System.currentTimeMillis() - s0 < 4_000) {
                                if (bool("SB.pressSubmit()")) { pressed = true; break }
                                if (System.currentTimeMillis() - s0 > 600 && bool("SB.submitFallback()")) { pressed = true; break }
                                bool("SB.confirmModal()")
                                delay(40)
                            }
                        }
                        val baseline = (str("SB.errorText()") ?: "").trim()
                        attempted = true
                        if (!pressed) {
                            // سبد انتخاب نشد یا «تایید» پیدا نشد: این «صف» نیست؛ بدون اعلام صف، صفحه را تازه می‌کنیم و دوباره می‌زنیم
                            say(if (!checked && !modal) "سبد انتخاب نشد؛ دوباره تلاش می‌کنیم…"
                                else "دکمه‌ی «تایید» پیدا نشد؛ دوباره تلاش می‌کنیم… (${str("SB.btnDump()") ?: ""})")
                        } else when (afterSubmit(day, meal, food, baseline)) {
                            "reserved" -> { refreshCredit(); return "reserved" }
                            "error" -> return "error"
                            "again" -> {
                                // صفحه‌ی تازه از سرور آمده و سبد هنوز هست: بدون رفرش اضافه دوباره سبد و «تایید»
                                skipReload = true
                                awaitPage = false
                            }
                            "nofree", "fresh" -> {
                                if (!queued) { queued = true; onQueued() }
                                lastAlert = ""; lastNotice = ""
                            }
                            else -> {
                                // نتیجه معلوم نشد: رفرش می‌کنیم و تیک غذا را دوباره می‌سنجیم (صف اعلام نمی‌شود)
                                say("در حال بررسی نتیجه‌ی رزرو…")
                            }
                        }
                    }
                }
                if (skipReload) { skipReload = false; continue }
                val step = if (queued) minOf(intervalMs, QUEUE_INTERVAL_MS) else intervalMs
                val remaining = step - (System.currentTimeMillis() - t0)
                if (remaining > 0) delay(remaining)
                while (pageSignal.tryReceive().isSuccess) { }
                evalRaw("window.__sbOld=true")                  // نشانه‌ی «سند قدیمی»؛ با سند جدید پاک می‌شود
                web.reload()
                awaitPage = true
            }
        } finally {
            blockHeavy = false
            web.settings.cacheMode = WebSettings.LOAD_DEFAULT
        }
    }

    companion object {
        private val HEAVY = Regex("\\.(woff2?|ttf|otf|mp4|webm)$")
        private val IMAGES = Regex("\\.(png|jpe?g|gif|webp|ico)$")
        private const val QUEUE_INTERVAL_MS = 200L
        private val TRANSFER_BUTTONS = listOf("انتقال به صفحه پرداخت", "رفتن به صفحه پرداخت")
        private val LOW_CREDIT = Regex("اعتبار[^.]{0,30}(کم|کافی\\s*نیست|ناکافی)|موجودی[^.]{0,20}(کم|ناکافی|کافی\\s*نیست)|شارژ[^.]{0,20}(کم|کافی\\s*نیست)")
        private val DUPLICATE = Regex("قبلا[ًْ]?\\s*(غذا|رزرو)|قبل[اً]?\\s*رزرو|بیش\\s*از\\s*یک|دو\\s*غذا|تکراری")
        private val ERR_WORDS = Regex("اعتبار|موجودی|ناموفق|مجاز|امکان|مسدود")
    }
}
