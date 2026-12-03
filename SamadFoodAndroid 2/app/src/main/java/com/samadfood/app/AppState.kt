package com.samadfood.app

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class Kind { SUCCESS, INFO, WARN, ERROR }

sealed class Stage {
    data class Login(val error: String? = null) : Stage()
    /** متن و مرحله‌ی «در حال کار» جدا در AppState نگه داشته می‌شود تا با تغییر متن، انیمیشن صفحه تکرار نشود. */
    object Busy : Stage()
    data class Selves(val options: List<String>) : Stage()
    data class Days(val items: List<DayItem>) : Stage()
    data class Meals(val day: DayItem, val counts: List<Int>) : Stage()
    data class Foods(val day: DayItem, val meal: String, val foods: List<String>, val reserved: List<Boolean> = emptyList()) : Stage()
    data class Waiting(val day: DayItem, val meal: String, val food: String, val queued: Boolean = false) : Stage()
    data class Qr(val day: DayItem, val meal: String, val food: String) : Stage()
    object Topup : Stage()
    data class Result(val kind: Kind, val title: String, val lines: List<String>, val canRetry: Boolean = false) : Stage()
}

/** حالت برنامه و مراحل کار: ورود ← سلف ← روز ← وعده ← غذا ← رصد. */
class AppState(
    val bot: SamadBot,
    val qrBot: SamadBot,
    private val scope: CoroutineScope,
    private val ctx: Context,
) {
    var stage: Stage by mutableStateOf(Stage.Login())
        private set

    // متن و پیشرفت صفحه‌ی «در حال کار»
    var busyText by mutableStateOf("")
        private set
    var busyStep by mutableStateOf(0)          // 0 = بدون نوار پیشرفت
        private set
    val busyTotal = 6

    /** زمان هر مرحله‌ی آماده‌سازی (برای پیداکردن کندترین مرحله). */
    var timing by mutableStateOf("")
        private set

    // وضعیت صفحه‌ی رصد: تعداد بررسی‌ها و آخرین پیام
    var ticks by mutableStateOf(0)
        private set
    var waitNote by mutableStateOf("")
        private set

    /** نمایش مرورگر پنهان (فقط برای عیب‌یابی؛ با چند بار لمس آیکون بالای صفحه). */
    var showBrowser by mutableStateOf(false)

    /** نام کاربر واردشده (از خود سایت سماد). */
    var userName by mutableStateOf("")
        private set
    var userCode by mutableStateOf("")
        private set
    var userCredit by mutableStateOf("")
        private set

    /** اگر نسخه‌ی این برنامه از حداقل نسخه‌ی مجاز قدیمی‌تر باشد، پر می‌شود و برنامه قفل می‌شود. */
    var forceUpdate by mutableStateOf<UpdateInfo?>(UpdateGate.cached(ctx))
        private set

    // QR غذا (مرورگر دوم، موازی با مرورگر اصلی)
    var qrImage by mutableStateOf<ImageBitmap?>(null)
        private set
    var qrText by mutableStateOf("")
        private set
    var qrLog by mutableStateOf("")
    var qrError by mutableStateOf<String?>(null)
        private set
    var qrLoading by mutableStateOf(false)
        private set
    private val qrCache = HashMap<String, QrResult>()      // حافظه‌ی QRهای آماده؛ با تمام‌شدن روز پاک می‌شود
    private var qrCacheDay = ""
    private var qrJob: Job? = null
    private var prefetchJob: Job? = null
    @Volatile private var qrUrgent = false          // کاربر QR می‌خواهد: پیش‌بارگذاری بعد از غذای فعلی کنار می‌رود (بدون قطع وسط کار)

    var studentId = ""
    var password = ""
    var remember by mutableStateOf(false)
    /** شماره‌ی دانشجویی حساب‌های ذخیره‌شده‌ی این گوشی (برای پیشنهاد هنگام ورود). */
    var savedAccounts by mutableStateOf<List<String>>(emptyList())
        private set
    private val creds = CredStore(ctx)
    private var prepJob: Job? = null

    private var job: Job? = null
    private var dayItems: List<DayItem> = emptyList()
    private var selfNames: List<String> = emptyList()

    // پشته‌ی صفحه‌ها: «برگشت» همیشه به همان صفحه‌ی قبلی می‌رود
    private val history = ArrayList<Stage>()
    private var content: Stage? = null          // آخرین صفحه‌ی محتوایی (سلف / روز / وعده / غذا)

    @Volatile var foreground = true

    init {
        bot.say = { msg -> if (stage is Stage.Busy) busyText = msg else if (stage is Stage.Waiting) waitNote = msg }
        bot.onTick = { n -> ticks = n }
        bot.onCredit = { c -> userCredit = c }      // اعتبار زنده: هر بار که از سایت خوانده شود
        bot.onQueued = { val s = stage; if (s is Stage.Waiting) stage = s.copy(queued = true) }
        savedAccounts = creds.all().map { it.first }
        creds.load()?.let { (u, p) -> studentId = u; password = p; remember = true }
        scope.launch { forceUpdate = UpdateGate.check(ctx) }
        // اعتبار زنده: تا وقتی برنامه جلوی چشم است، هر ۳۰ ثانیه از خود سایت خوانده می‌شود
        scope.launch {
            while (true) {
                kotlinx.coroutines.delay(30_000)
                if (foreground && stage !is Stage.Login && stage !is Stage.Busy && stage !is Stage.Qr && studentId.isNotEmpty() && password.isNotEmpty()) {
                    val c = try { qrBot.readWalletIdle(studentId, password) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
                    if (!c.isNullOrEmpty()) userCredit = c
                }
            }
        }
        bot.preload()                               // صفحه‌ی ورود هم‌زمان با اسپلش بارگذاری می‌شود
    }

    /** رمز حساب ذخیره‌شده (برای پرکردن خودکار بعد از انتخاب از لیست پیشنهاد). */
    fun savedPassword(id: String): String = creds.all().firstOrNull { it.first == id }?.second ?: ""

    fun removeAccount(id: String) {
        creds.remove(id)
        savedAccounts = creds.all().map { it.first }
    }

    private fun busy(text: String, step: Int = 0) {
        busyText = text
        busyStep = step
        stage = Stage.Busy
    }

    /** رفتن به صفحه‌ی محتوایی جدید؛ صفحه‌ی فعلی در پشته ذخیره می‌شود. */
    private fun navigate(to: Stage) {
        Motion.stagger = true
        content?.let { history.add(it) }
        content = to
        stage = to
    }

    private fun resetTo(root: Stage) {
        Motion.stagger = true
        history.clear()
        content = root
        stage = root
    }

    private fun launch(block: suspend () -> Unit) {
        job?.cancel()
        job = scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: LoginFailed) { stage = Stage.Login(e.message); bot.resetSession() }
            catch (e: Exception) {
                if (busyStep > 0) bot.resetSession()          // صفحه‌ی ورود را از همین حالا آماده کن تا «تلاش دوباره» سریع باشد
                stage = Stage.Result(Kind.ERROR, "مشکلی پیش آمد", listOf(e.message ?: "خطای ناشناخته"), canRetry = true)
            }
        }
    }

    // ───────────── ورود و رسیدن به لیست سلف ─────────────
    /** هنگام برگشتن به برنامه دوباره بررسی می‌شود. */
    fun recheckUpdate() { scope.launch { forceUpdate = UpdateGate.check(ctx) } }

    fun submitLogin(id: String, pw: String, rememberMe: Boolean = remember) {
        if (forceUpdate != null) return
        studentId = id.trim(); password = pw; remember = rememberMe
        prepJob?.cancel()
        history.clear(); content = null
        launch {
            val marks = ArrayList<String>()
            var t = System.currentTimeMillis()
            fun lap(name: String) {
                val now = System.currentTimeMillis()
                marks.add("$name ${((now - t) / 1000).toString().toFa()}ث")
                t = now
            }
            busy("در حال اتصال به سماد…", 1)
            bot.openLogin(); lap("اتصال")
            busy("در حال ورود به حساب…", 2)
            bot.login(studentId, password); lap("ورود")
            if (remember) creds.save(studentId, password) else creds.remove(studentId)   // فقط بعد از ورود موفق
            savedAccounts = creds.all().map { it.first }
            busy("در حال ورود به بخش دانشجویی…", 3)
            bot.chooseStudentInterface(); lap("دانشجویی")
            busy("در حال رفتن به نسخه قدیمی…", 4)
            bot.openOldVersion(studentId); lap("نسخه قدیمی")
            userName = bot.userName; userCode = bot.userCode
            if (bot.userCredit.isNotEmpty()) userCredit = bot.userCredit
            busy("در حال باز کردن رزرو غذا…", 5)
            val selves = bot.openReserveDialog(); lap("رزرو و سلف‌ها")
            timing = marks.joinToString(" · ")
            showSelves(selves)
        }
    }

    private fun showSelves(selves: List<String>) {
        selfNames = selves
        if (selves.isEmpty()) {
            stage = Stage.Result(Kind.ERROR, "سلف پیدا نشد", listOf("لیست سلف‌ها خوانده نشد. دوباره تلاش کنید."), canRetry = true)
        } else {
            resetTo(Stage.Selves(selves))
        }
    }

    fun pickSelf(i: Int) = launch {
        busy("لطفا چندین لحظه صبر نمایید")
        prepJob?.join()                              // اگر آماده‌سازی پس‌زمینه هنوز در کار است، صبر کن
        if (bot.ensureSelvesReady().isEmpty()) throw IllegalStateException("لیست سلف‌ها باز نشد. دوباره تلاش کنید.")
        bot.confirmSelf(i)
        bot.refreshCredit()
        showDays()
    }

    private suspend fun showDays() {
        busy("لطفا چندین لحظه صبر نمایید")
        dayItems = bot.days()
        if (dayItems.isEmpty()) {
            stage = Stage.Result(Kind.ERROR, "جدول پیدا نشد", listOf("جدول رزرو یا روزهای این هفته پیدا نشد."), canRetry = true)
        } else {
            history.clear()
            if (selfNames.isNotEmpty()) history.add(Stage.Selves(selfNames))
            val d = Stage.Days(dayItems)
            content = d
            stage = d
            prefetchQr()
        }
    }

    // ───────────── روز ← وعده ← غذا ─────────────
    fun pickDay(d: DayItem) = navigate(Stage.Meals(d, bot.mealCounts(d)))

    fun pickMeal(d: DayItem, meal: String) {
        val foods = bot.foods(d, meal)
        if (foods.isEmpty())
            stage = Stage.Result(Kind.WARN, "غذایی پیدا نشد", listOf("برای $meal در این روز غذایی در جدول دیده نشد."))
        else navigate(Stage.Foods(d, meal, foods, bot.reservedFlags(d, meal)))
    }

    fun pickFood(d: DayItem, meal: String, food: String) {
        // اگر در این وعده چیزی رزرو شده، اول وضع واقعی سایت را تازه می‌خوانیم (تیک آبی/خاکستری)
        if (bot.reservedFlags(d, meal).any { it }) {
            launch {
                busy("لطفا چندین لحظه صبر نمایید")
                bot.refreshReserved()
                val names = bot.foods(d, meal)
                val flags = bot.reservedFlags(d, meal)
                val i = names.indexOf(food)
                val where = "${d.label} · $meal"
                when {
                    i >= 0 && flags[i] -> {
                        stage = Stage.Result(Kind.INFO, "از قبل رزرو است", listOf("غذای «$food» از قبل برای شما رزرو شده است.", where))
                    }
                    flags.any { it } -> {
                        val other = names.getOrNull(flags.indexOf(true)) ?: ""
                        stage = Stage.Result(
                            Kind.WARN, "این وعده قبلاً رزرو شده",
                            listOf("برای این وعده «$other» را رزرو کرده‌اید.", "سایت اجازه‌ی رزرو دو غذا در یک وعده را نمی‌دهد.", where),
                        )
                    }
                    else -> startWatch(d, meal, food)
                }
            }
        } else startWatch(d, meal, food)
    }

    private fun startWatch(d: DayItem, meal: String, food: String) {
        ticks = 0
        waitNote = ""
        stage = Stage.Waiting(d, meal, food)          // صفحه‌ی رصد در پشته نمی‌ماند؛ برگشت = همان لیست غذاها
        ContextCompat.startForegroundService(ctx, Intent(ctx, WatchService::class.java))
        launch {
            val status = try {
                bot.ensureTable()
                bot.watch(d, meal, food)
            } finally {
                ctx.stopService(Intent(ctx, WatchService::class.java))
            }
            if (bot.userCredit.isNotEmpty()) userCredit = bot.userCredit
            val where = "${d.label} · $meal"
            stage = when (status) {
                "reserved" -> { bot.markReserved(d, meal, food); Notifier.reserved(ctx, food, where); walletAfterReserve(); qrBot.markStale(); prefetchQr(); Stage.Result(Kind.SUCCESS, "رزرو شد", listOf("غذای «$food» با موفقیت رزرو شد.", where)) }
                "already" -> { bot.markReserved(d, meal, food); Stage.Result(Kind.INFO, "از قبل رزرو است", listOf("غذای «$food» از قبل برای شما رزرو شده است.", where)) }
                "error" -> {
                    if (bot.lastLowCredit) {
                        val lines = ArrayList<String>()
                        lines.add("اعتبار حساب شما برای خرید این غذا کافی نیست.")
                        if (userCredit.isNotEmpty()) lines.add("اعتبار فعلی شما: $userCredit")
                        lines.add("ابتدا اعتبار را افزایش دهید، بعد دوباره امتحان کنید.")
                        Notifier.lowCredit(ctx)
                        Stage.Result(Kind.WARN, "اعتبار شما کم است", lines)
                    } else {
                        Stage.Result(Kind.ERROR, "رزرو انجام نشد", listOf(bot.lastError.ifEmpty { "سایت پیام خطا نشان داد." }, where))
                    }
                }
                "unconfirmed" -> Stage.Result(Kind.WARN, "نیاز به بررسی", listOf("تأیید زده شد ولی رزرو‌شدن قطعی دیده نشد؛ جدول را بررسی کنید.", where))
                else -> Stage.Result(Kind.ERROR, "رزرو کامل نشد", listOf("سبد کلیک شد ولی نتیجه مشخص نشد؛ جدول را بررسی کنید.", where))
            }
        }
    }

    /** بعد از رزرو، اعتبار چند بار (با فاصله) از سایت خوانده می‌شود تا کسر قیمت زنده دیده شود. */
    private fun walletAfterReserve() {
        refreshWallet(force = true)
        scope.launch { kotlinx.coroutines.delay(6_000); refreshWallet(force = true) }
    }

    // ───────────── اعتبار زنده ─────────────
    private var walletJob: Job? = null
    private var lastWalletAt = 0L

    /** اعتبار واقعی را از صفحه‌ی اصلی سماد می‌خواند (مرورگر دوم؛ رصد را مختل نمی‌کند). */
    fun refreshWallet(force: Boolean = false) {
        if (stage is Stage.Login || studentId.isEmpty() || password.isEmpty()) return
        val now = System.currentTimeMillis()
        if (!force && now - lastWalletAt < 5_000) return
        lastWalletAt = now
        walletJob?.cancel()
        walletJob = scope.launch {
            val c = try { qrBot.readWallet(studentId, password) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
            if (!c.isNullOrEmpty()) userCredit = c
        }
    }

    // ───────────── افزایش اعتبار ─────────────
    var topupPhase by mutableStateOf("input")          // input | working | browser | done
        private set
    var topupText by mutableStateOf("")
        private set
    var topupError by mutableStateOf<String?>(null)
        private set
    private var topupJob: Job? = null

    fun openTopup() {
        topupPhase = "input"; topupText = ""; topupError = null
        navigate(Stage.Topup)
        refreshWallet(force = true)
    }

    private fun digitsOf(s: String): String = s.map { if (it in '۰'..'۹') '0' + (it - '۰') else it }.filter { it.isDigit() }.joinToString("")

    /** مبلغ به ریال. سماد را در مرورگر داخلی تا درگاه بانک جلو می‌برد، بعد درگاه را در مرورگر گوشی باز می‌کند. */
    fun startTopup(rial: Long) {
        if (rial <= 0 || topupPhase == "working") return
        if (bot.isBusyWatching) { topupError = "اول رصد را متوقف کنید، بعد اعتبار را افزایش دهید."; return }
        topupJob?.cancel()
        topupPhase = "working"; topupError = null; topupText = "در حال اتصال به سماد…"
        bot.onTopupStep = { topupText = it }
        val before = userCredit
        topupJob = scope.launch {
            prefetchJob?.cancel()
            val r = try { bot.startTopup(rial) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { PayResult(error = e.message ?: "خطای ناشناخته") }
            if (r.error != null) { topupError = r.error; topupPhase = "input"; return@launch }
            val target = r.url ?: PayBridge.serve(r.action!!, r.fields)
            try {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(target)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                topupError = "مرورگری برای باز کردن صفحه‌ی بانک پیدا نشد."; topupPhase = "input"; return@launch
            }
            topupPhase = "browser"
            // مرورگر داخلی دوباره به جدول غذا برگردد (تا بعد از پرداخت همه‌چیز آماده باشد)
            scope.launch { try { if (bot.tableUrl != null) bot.reopenTable() } catch (e: CancellationException) { throw e } catch (e: Exception) { } }
            // بعد از پرداخت، اعتبار تازه‌ی کیف پول زنده از سایت خوانده می‌شود
            var base = digitsOf(before)
            val end = System.currentTimeMillis() + 8 * 60_000L
            while (System.currentTimeMillis() < end) {
                kotlinx.coroutines.delay(6_000)
                val c = try { qrBot.readWallet(studentId, password) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
                if (c.isNullOrEmpty()) continue
                userCredit = c
                if (base.isEmpty()) { base = digitsOf(c); continue }
                if (digitsOf(c) != base) { topupPhase = "done"; return@launch }
            }
        }
    }

    // ───────────── QR غذا ─────────────
    private fun todayStamp(): String = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())

    /** با عوض‌شدن تاریخ، همه‌ی QRهای ذخیره‌شده‌ی روز قبل پاک می‌شوند. */
    private fun dropStaleQr() {
        val t = todayStamp()
        if (qrCacheDay != t) { qrCache.clear(); qrCacheDay = t }
    }

    private fun qrWeekday(d: DayItem): String = if (d.label.contains('،')) d.label.substringBefore('،').trim() else ""

    /** QR همه‌ی غذاهای رزروشده‌ی لیست را پیش از لمس کاربر آماده می‌کند تا نمایش فوری باشد. */
    fun prefetchQr() {
        if (studentId.isEmpty() || password.isEmpty()) return
        prefetchJob?.cancel()
        prefetchJob = scope.launch {
            dropStaleQr()
            for (d in dayItems.sortedBy { !it.today }) {
                for (m in MEALS) {
                    if (qrUrgent) return@launch
                    val flags = bot.reservedFlags(d, m)
                    if (!flags.any { it }) continue
                    val key = "${d.key}|$m"
                    if (qrCache[key]?.image != null) continue
                    val food = bot.foods(d, m).getOrNull(flags.indexOf(true)) ?: ""
                    val r = try { qrBot.fetchQr(qrWeekday(d), d.key, m, studentId, password, d.today, food) }
                    catch (e: CancellationException) { throw e } catch (e: Exception) { null }
                    if (r?.image != null) qrCache[key] = r
                }
            }
        }
    }

    fun openQr(d: DayItem, meal: String, food: String) {
        navigate(Stage.Qr(d, meal, food))
        loadQr(d, meal, false)
    }

    fun reloadQr() { (stage as? Stage.Qr)?.let { loadQr(it.day, it.meal, true) } }

    private fun loadQr(d: DayItem, meal: String, force: Boolean) {
        qrJob?.cancel()
        dropStaleQr()
        val key = "${d.key}|$meal"
        val hit = qrCache[key]
        if (!force && hit?.image != null) {
            qrImage = hit.image.asImageBitmap(); qrText = hit.text; qrError = null; qrLoading = false; qrLog = "فوری (از حافظه)"
            return
        }
        qrImage = null; qrText = ""; qrError = null; qrLoading = true; qrLog = ""
        qrUrgent = true
        qrJob = scope.launch {
            val r = try {
                qrBot.fetchQr(qrWeekday(d), d.key, meal, studentId, password, d.today, (stage as? Stage.Qr)?.food ?: "")
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { QrResult(null, "", e.message ?: "خطای ناشناخته") }
            finally { qrUrgent = false }
            val bmp = r.image
            qrLog = r.log
            if (bmp != null) {
                qrCache[key] = r
                qrImage = bmp.asImageBitmap(); qrText = r.text; qrError = null
            } else qrError = r.error ?: "QR code خوانده نشد."
            qrLoading = false
            prefetchQr()                       // بقیه‌ی QRها را دوباره در پس‌زمینه آماده کن
        }
    }

    // ───────────── برگشت‌ها ─────────────
    /** آیا در این مرحله دکمه‌ی برگشت معنا دارد؟ */
    fun canGoBack(): Boolean = stage !is Stage.Login

    /** یک قدم به صفحه‌ی قبلی (برای BackHandler و فلش بالای صفحه). */
    fun back(): Boolean {
        if (stage is Stage.Qr) { qrJob?.cancel(); qrLoading = false }
        if (stage is Stage.Topup) topupJob?.cancel()
        when (stage) {
            is Stage.Login -> return false
            is Stage.Busy -> {
                if (busyStep > 0) logout()          // هنوز در مراحل ورود هستیم؛ قبلی = صفحه‌ی ورود
                else leaveBusy()
            }
            is Stage.Waiting -> {
                job?.cancel()
                ctx.stopService(Intent(ctx, WatchService::class.java))
                showContent()
            }
            is Stage.Result -> showContent()
            else -> pop()
        }
        return true
    }

    /** نمایش آخرین صفحه‌ی محتوایی (بعد از توقف رصد، نتیجه یا لغو لودینگ). */
    private fun showContent() {
        Motion.stagger = false
        val c = content
        when {
            c == null -> stage = Stage.Login()
            c is Stage.Selves -> restoreSelves()
            else -> stage = c
        }
    }

    private fun leaveBusy() {
        job?.cancel()
        showContent()
    }

    private fun pop() {
        Motion.stagger = false
        if (history.isEmpty()) { logout(); return }
        val prev = history.removeAt(history.lastIndex)
        content = prev
        if (prev is Stage.Selves) restoreSelves() else stage = prev
    }

    /** برگشت به لیست سلف‌ها: فوراً از حافظه نشان داده می‌شود؛ آماده‌سازی صفحه‌ی سایت در پس‌زمینه انجام می‌شود. */
    private fun restoreSelves() {
        val list = selfNames
        if (list.isEmpty()) { logout(); return }
        job?.cancel()
        Motion.stagger = false
        stage = Stage.Selves(list)
        prepJob?.cancel()
        prepJob = scope.launch {
            kotlinx.coroutines.delay(700)                 // اول بگذار انیمیشن برگشت روان تمام شود، بعد کار سنگین مرورگر
            try { bot.ensureSelvesReady() } catch (e: CancellationException) { throw e } catch (e: Exception) {}
        }
    }

    fun backToDays() {
        launch {
            busy("لطفا چندین لحظه صبر نمایید")
            bot.reopenTable()
            showDays()
        }
    }

    fun retry() {
        if (studentId.isNotEmpty() && password.isNotEmpty()) submitLogin(studentId, password) else stage = Stage.Login()
    }

    fun logout() {
        job?.cancel()
        ctx.stopService(Intent(ctx, WatchService::class.java))
        prepJob?.cancel()
        if (!remember) { password = ""; studentId = "" }
        userName = ""; userCode = ""; userCredit = ""
        history.clear(); content = null
        prefetchJob?.cancel(); qrJob?.cancel(); qrCache.clear(); qrImage = null; qrLoading = false
        qrBot.web.loadUrl("about:blank")
        bot.resetSession()
        stage = Stage.Login()
    }
}

private fun String.toFa(): String = map { if (it in '0'..'9') "۰۱۲۳۴۵۶۷۸۹"[it - '0'] else it }.joinToString("")
