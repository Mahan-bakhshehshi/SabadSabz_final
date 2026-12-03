package com.samadfood.app

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.core.view.drawToBitmap
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private val CardShape = RoundedCornerShape(26.dp)
private val FieldShape = RoundedCornerShape(18.dp)

// ═════════════════════════ ریشه ═════════════════════════
@Composable
fun AppRoot(state: AppState) {
    var splash by remember { mutableStateOf(true) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val scope = rememberCoroutineScope()
    val reveal = remember { Animatable(0f) }
    remember {
        Pal.dark = runCatching { ctx.getSharedPreferences("sabad_ui", android.content.Context.MODE_PRIVATE).getBoolean("dark", false) }.getOrDefault(false)
        0
    }
    if (!splash) SideEffect { setBars(view, Bg, !Pal.dark) }
    Pal.onToggle = { origin ->
        if (Pal.snapshot == null) {
            val bmp = runCatching { view.drawToBitmap(android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap() }.getOrNull()
            Pal.dark = !Pal.dark
            runCatching { ctx.getSharedPreferences("sabad_ui", android.content.Context.MODE_PRIVATE).edit().putBoolean("dark", Pal.dark).apply() }
            if (bmp != null) {
                Pal.origin = origin
                Pal.snapshot = bmp
                scope.launch {
                    reveal.snapTo(0f)
                    reveal.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
                    Pal.snapshot = null
                }
            }
        }
    }
    LaunchedEffect(Unit) { delay(SPLASH_MS + 100); splash = false }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(Modifier.fillMaxSize().background(Bg)) {
            // مرورگر سماد: همیشه با اندازه‌ی کامل در صفحه می‌ماند (برای اجرای درست منطق) ولی زیر رابط پنهان است.
            // مرورگر دوم (QR غذا) زیر مرورگر اصلی و پشت پوشش می‌ماند؛ رصد اصلی را دست نمی‌زند.
            AndroidView(
                factory = {
                    val w = state.qrBot.web
                    (w.parent as? ViewGroup)?.removeView(w)
                    w
                },
                modifier = Modifier.fillMaxSize(),
            )
            AndroidView(
                factory = {
                    val w = state.bot.web
                    (w.parent as? ViewGroup)?.removeView(w)
                    w
                },
                modifier = Modifier.fillMaxSize(),
            )

            if (state.showBrowser) {
                // فقط برای عیب‌یابی: مرورگر دیده می‌شود و یک نوار «بستن» پایین است.
                Column(Modifier.fillMaxSize()) {
                    Spacer(Modifier.weight(1f))
                    Surface(color = GreenDark, shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)) {
                        Row(
                            Modifier.fillMaxWidth().clickable { state.showBrowser = false }.padding(14.dp),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("بستن مرورگر", color = Color.White, fontWeight = FontWeight.Bold)
                                if (state.timing.isNotEmpty()) {
                                    Text(state.timing, color = Color(0xFFD6EFDF), fontSize = 11.sp, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
            } else {
                Box(Modifier.fillMaxSize().background(Bg))     // پوشش مات روی مرورگر
                AnimatedContent(
                    targetState = splash,
                    transitionSpec = {
                        (fadeIn(tween(600)) + scaleIn(animationSpec = tween(600), initialScale = 0.94f)) togetherWith
                            (fadeOut(tween(450)) + scaleOut(animationSpec = tween(450), targetScale = 1.06f))
                    },
                    label = "splash",
                ) { isSplash ->
                    when {
                        isSplash -> SplashScreen()
                        state.forceUpdate != null -> UpdateScreen(state.forceUpdate!!)
                        else -> MainContent(state)
                    }
                }
            }
            // موج دایره‌ای تغییر تم: عکس صفحه‌ی قبلی با سوراخی که از دکمه بزرگ می‌شود، تم جدید را نشان می‌دهد
            val snap = Pal.snapshot
            if (snap != null) {
                Canvas(Modifier.fillMaxSize()) {
                    val o = Pal.origin
                    val far = maxOf(
                        hypot(o.x, o.y), hypot(size.width - o.x, o.y),
                        hypot(o.x, size.height - o.y), hypot(size.width - o.x, size.height - o.y),
                    )
                    val hole = Path().apply { addOval(androidx.compose.ui.geometry.Rect(o, far * reveal.value)) }
                    clipPath(hole, clipOp = androidx.compose.ui.graphics.ClipOp.Difference) {
                        drawImage(snap, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()))
                    }
                }
            }
        }
    }
}

// ═════════════════════════ اسپلش ═════════════════════════
private const val SPLASH_MS = 3_300L
private val Warm = Color(0xFFFAFBF7)
private val Deep = Color(0xFF136B3F)

/** رنگ نوار وضعیت را با صفحه هماهنگ می‌کند. */
private fun setBars(view: android.view.View, color: Color, lightIcons: Boolean) {
    val w = (view.context as? android.app.Activity)?.window ?: return
    w.statusBarColor = color.toArgb()
    WindowCompat.getInsetsController(w, view).isAppearanceLightStatusBars = lightIcons
}

private fun seg(t: Float, a: Float, b: Float): Float {
    val x = ((t - a) / (b - a)).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)                      // smoothstep
}

/**
 * ۱) لوگوی سبز روی زمینه‌ی سفید گرم، با جهش فنری   ۲) مکث کوتاه
 * ۳) هم‌زمان: زمینه سبز تیره، لوگو سفید   ۴) نام، شعار و نسخه پله‌پله و همه وسط صفحه.
 */
@Composable
private fun SplashScreen() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
    val clock = remember { Animatable(0f) }
    val bounce = remember { Animatable(0.35f) }
    LaunchedEffect(Unit) {
        launch { bounce.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = 170f)) }
        clock.animateTo(SPLASH_MS.toFloat(), tween(SPLASH_MS.toInt(), easing = LinearEasing))
    }
    val t = clock.value
    val flip = seg(t, 1_200f, 1_800f)
    val bg = lerp(Warm, Deep, flip)
    val logo = lerp(Green, Color.White, flip)
    val appear = seg(t, 0f, 350f)
    val nameA = seg(t, 1_550f, 2_100f)
    val tagA = seg(t, 1_800f, 2_350f)
    val verA = seg(t, 2_000f, 2_550f)
    val credA = seg(t, 2_200f, 2_750f)
    val shift = (1f - seg(t, 1_400f, 2_100f)) * 46f
    val barView = LocalView.current
    SideEffect { setBars(barView, bg, flip < 0.5f) }       // لوگو اول وسط است، بعد کمی بالا می‌رود

    Box(Modifier.fillMaxSize().background(bg), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Box(
                Modifier.graphicsLayer {
                    scaleX = bounce.value; scaleY = bounce.value; alpha = appear
                    translationY = shift * density
                },
                contentAlignment = Alignment.Center,
            ) { BrandIcon(124.dp, logo) }
            Spacer(Modifier.height(26.dp))
            Text(
                "Sabad Sabz", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = nameA; translationY = (1f - nameA) * 18f },
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "A fresher way to reserve", color = Color.White.copy(alpha = 0.78f), fontSize = 13.sp, letterSpacing = 0.6.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = tagA; translationY = (1f - tagA) * 12f },
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (version.isNotEmpty()) "Version $version" else "", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp,
                textAlign = TextAlign.Center, modifier = Modifier.graphicsLayer { alpha = verA },
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp).graphicsLayer { alpha = credA * 0.85f },
        ) {
            CopyrightMark(Color.White)
            Spacer(Modifier.width(8.dp))
            Text("ساخته شده توسط ماهان بخششی", color = Color.White, fontSize = 12.sp)
        }
    }
}

@Composable
private fun CopyrightMark(color: Color) {
    // © با Canvas کشیده می‌شود تا حرف C دقیقاً وسط دایره باشد
    Canvas(Modifier.size(22.dp)) {
        val w = 1.6.dp.toPx()
        drawCircle(color = color, radius = (size.minDimension - w) / 2f, style = Stroke(width = w))
        val r = size.minDimension * 0.22f
        drawArc(
            color = color, startAngle = 40f, sweepAngle = 280f, useCenter = false,
            topLeft = Offset(size.width / 2f - r, size.height / 2f - r), size = Size(2f * r, 2f * r),
            style = Stroke(width = w, cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun rememberAppear(delayMs: Int, durationMs: Int = 500): Float {
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(delayMs.toLong()); on = true }
    val v by animateFloatAsState(if (on) 1f else 0f, tween(durationMs), label = "appear")
    return v
}

// ═════════════════════════ لوگوی برنامه: سبد سبز ═════════════════════════
// مختصات همان تصویر لوگو (حدود ۱۲۵۴×۱۲۵۴) است؛ هنگام کشیدن به اندازه‌ی بوم منتقل و مقیاس می‌شود.
private val HandleL = Path().apply {
    moveTo(372f, 523f); lineTo(500f, 340f); quadraticBezierTo(520f, 317f, 548f, 320f)
    quadraticBezierTo(585f, 335f, 577f, 378f); lineTo(468f, 537f); lineTo(378f, 537f)
    quadraticBezierTo(368f, 532f, 372f, 523f); close()
}
private val HandleR = Path().apply {
    moveTo(828f, 523f); lineTo(700f, 340f); quadraticBezierTo(680f, 317f, 652f, 320f)
    quadraticBezierTo(615f, 335f, 623f, 378f); lineTo(732f, 537f); lineTo(822f, 537f)
    quadraticBezierTo(832f, 532f, 828f, 523f); close()
}

private fun Path.addCapsule(ax: Float, ay: Float, bx: Float, by: Float, r: Float) {
    val th = atan2(by - ay, bx - ax)
    val n = 10
    for (i in 0..n) {
        val a = th - PI.toFloat() / 2 + PI.toFloat() * i / n
        val x = bx + r * cos(a); val y = by + r * sin(a)
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    for (i in 0..n) {
        val a = th + PI.toFloat() / 2 + PI.toFloat() * i / n
        lineTo(ax + r * cos(a), ay + r * sin(a))
    }
    close()
}

/** بدنه‌ی سبد؛ سه شیار با حالت «even-odd» سوراخ می‌شوند (پس‌زمینه از آن‌ها دیده می‌شود). */
private val BasketBody = Path().apply {
    fillType = PathFillType.EvenOdd
    moveTo(303f, 650f); lineTo(891f, 650f); lineTo(832f, 880f)
    cubicTo(820f, 925f, 785f, 948f, 745f, 948f); lineTo(460f, 948f)
    cubicTo(420f, 948f, 385f, 925f, 365f, 880f); close()
    addCapsule(448f, 688f, 479f, 833f, 29f)
    addCapsule(599f, 688f, 599f, 832f, 29f)
    addCapsule(751f, 688f, 720f, 833f, 29f)
}

/** سبد را با مرکز (cx, cy) و مقیاس s (هر واحد تصویر = s پیکسل) می‌کشد. */
private fun DrawScope.drawBasket(cx: Float, cy: Float, s: Float, tint: Color, alpha: Float = 1f, sparks: Float = 1f) {
    withTransform({
        translate(cx, cy)
        scale(s, s, Offset.Zero)
        translate(-597f, -632f)
    }) {
        drawPath(HandleL, tint, alpha)
        drawPath(HandleR, tint, alpha)
        drawRoundRect(tint, Offset(237f, 553f), Size(720f, 100f), CornerRadius(50f, 50f), alpha = alpha)
        drawPath(BasketBody, tint, alpha)
        if (sparks > 0.01f) {
            val sa = alpha * sparks
            drawLine(tint, Offset(937f, 367f), Offset(907f, 462f), 38f, StrokeCap.Round, alpha = sa)
            drawLine(tint, Offset(1035f, 442f), Offset(962f, 502f), 38f, StrokeCap.Round, alpha = sa)
            drawLine(tint, Offset(997f, 560f), Offset(1068f, 566f), 38f, StrokeCap.Round, alpha = sa)
        }
    }
}

@Composable
fun BrandIcon(dp: Dp, tint: Color = Color.White, modifier: Modifier = Modifier) {
    Canvas(modifier.size(dp)) {
        drawBasket(this.size.width / 2f, this.size.height / 2f, this.size.width / 900f, tint)
    }
}

/** سه نقطه‌ی موجی (برای ورود و «لطفا چند لحظه صبر کنید»)؛ رنگ را با زمینه هماهنگ بدهید. */
@Composable
fun BounceDots(tint: Color = Color.White) {
    val t = rememberInfiniteTransition(label = "dots")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1250, easing = LinearEasing), RepeatMode.Restart), label = "dp")
    Canvas(Modifier.size(width = 84.dp, height = 40.dp)) {
        val r = size.height * 0.17f
        for (i in 0..2) {
            var l = phase - i * 0.16f
            l -= kotlin.math.floor(l)
            val v = if (l < 0.55f) sin(l / 0.55f * PI.toFloat()) else 0f      // بالا و پایین نرم
            val x = size.width * (0.2f + 0.3f * i)
            val y = size.height * 0.68f - v * size.height * 0.42f
            val k = 1f + 0.28f * v
            drawCircle(tint.copy(alpha = 0.55f + 0.45f * v), radius = r * k, center = Offset(x, y))
        }
    }
}

/** سبد با هشدار: می‌لرزد و جرقه‌ها چشمک می‌زنند (برای رصد سبد سبز). */
@Composable
fun BasketAlert(dp: Dp = 110.dp, tint: Color = Color.White) {
    val t = rememberInfiniteTransition(label = "alert")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "ap")
    Canvas(Modifier.size(dp)) {
        val ringing = phase < 0.5f
        val k = phase / 0.5f
        val deg = if (ringing) sin(k * 6f * PI.toFloat()) * 9f * (1f - 0.35f * k) else 0f
        val spark = if (ringing) 0.5f + 0.5f * abs(sin(k * 3f * PI.toFloat())) else 0.15f
        val s = size.width / 900f
        rotate(deg, Offset(size.width / 2f, size.height / 2f + 300f * s)) {
            drawBasket(size.width / 2f, size.height / 2f, s, tint, sparks = spark)
        }
    }
}

@Composable
private fun ArrowIcon(tint: Color, modifier: Modifier = Modifier) {
    // فلش برگشت (در چیدمان راست‌به‌چپ، «برگشت» به سمت راست است)
    Canvas(modifier.size(22.dp)) {
        val k = size.width / 24f
        val p = Path().apply {
            moveTo(14f * k, 5f * k); lineTo(21f * k, 12f * k); lineTo(14f * k, 19f * k)
        }
        drawPath(p, tint, style = Stroke(width = 2.6f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(tint, Offset(21f * k, 12f * k), Offset(3f * k, 12f * k), strokeWidth = 2.6f * k, cap = StrokeCap.Round)
    }
}

/** چشم باز = رمز نمایان است؛ چشم بسته = رمز پنهان است. تغییر بین این دو نرم و محو‌شونده است. */
@Composable
private fun EyeIcon(open: Boolean, tint: Color) {
    val o by animateFloatAsState(if (open) 1f else 0f, tween(260, easing = FastOutSlowInEasing), label = "eye")
    Canvas(Modifier.size(24.dp)) {
        val k = size.width / 24f
        val st = Stroke(width = 2f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // چشم بسته (آیکون Tabler: Eye Closed)
        if (o < 1f) {
            val a = 1f - o
            val c = tint.copy(alpha = a)
            val curve = Path().apply {
                moveTo(21f * k, 9f * k)
                cubicTo(18.6f * k, 11.667f * k, 15.6f * k, 13f * k, 12f * k, 13f * k)
                cubicTo(8.4f * k, 13f * k, 5.4f * k, 11.667f * k, 3f * k, 9f * k)
            }
            drawPath(curve, c, style = st)
            drawLine(c, Offset(3f * k, 15f * k), Offset(5.5f * k, 11.2f * k), strokeWidth = 2f * k, cap = StrokeCap.Round)
            drawLine(c, Offset(21f * k, 14.976f * k), Offset(18.508f * k, 11.2f * k), strokeWidth = 2f * k, cap = StrokeCap.Round)
            drawLine(c, Offset(9f * k, 17f * k), Offset(9.5f * k, 13f * k), strokeWidth = 2f * k, cap = StrokeCap.Round)
            drawLine(c, Offset(15f * k, 17f * k), Offset(14.5f * k, 13f * k), strokeWidth = 2f * k, cap = StrokeCap.Round)
        }
        // چشم باز: لنز + مردمک حلقه‌ای + چهار مژه‌ی بالا
        if (o > 0f) {
            val c = tint.copy(alpha = o)
            val lens = Path().apply {
                moveTo(2.8f * k, 13.4f * k)
                quadraticBezierTo(12f * k, 5.4f * k, 21.2f * k, 13.4f * k)
                quadraticBezierTo(12f * k, 21.4f * k, 2.8f * k, 13.4f * k)
                close()
            }
            drawPath(lens, c, style = st)
            drawCircle(c, radius = 2.7f * k, center = Offset(12f * k, 13.4f * k), style = st)
            drawLine(c, Offset(4.4f * k, 7.4f * k), Offset(6.4f * k, 9.5f * k), strokeWidth = 2f * k, cap = StrokeCap.Round)
            drawLine(c, Offset(9f * k, 4.2f * k), Offset(9.9f * k, 7.2f * k), strokeWidth = 2f * k, cap = StrokeCap.Round)
            drawLine(c, Offset(15f * k, 4.2f * k), Offset(14.1f * k, 7.2f * k), strokeWidth = 2f * k, cap = StrokeCap.Round)
            drawLine(c, Offset(19.6f * k, 7.4f * k), Offset(17.6f * k, 9.5f * k), strokeWidth = 2f * k, cap = StrokeCap.Round)
        }
    }
}

/** آیکون‌های کوچک پنل کاربر. */
@Composable
private fun WalletIcon(tint: Color) {
    Canvas(Modifier.size(20.dp)) {
        val k = size.width / 24f
        val st = Stroke(width = 1.9f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(tint, topLeft = Offset(3f * k, 6f * k), size = Size(18f * k, 14f * k), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.5f * k), style = st)
        drawLine(tint, Offset(6f * k, 6f * k), Offset(16f * k, 3.4f * k), strokeWidth = 1.9f * k, cap = StrokeCap.Round)
        drawCircle(tint, radius = 1.3f * k, center = Offset(16.6f * k, 13f * k))
    }
}

@Composable
private fun IdCardIcon(tint: Color) {
    Canvas(Modifier.size(20.dp)) {
        val k = size.width / 24f
        val st = Stroke(width = 1.9f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(tint, topLeft = Offset(2.5f * k, 5f * k), size = Size(19f * k, 14f * k), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.5f * k), style = st)
        drawCircle(tint, radius = 2.1f * k, center = Offset(8.6f * k, 11f * k), style = st)
        drawLine(tint, Offset(5.6f * k, 16f * k), Offset(11.6f * k, 16f * k), strokeWidth = 1.9f * k, cap = StrokeCap.Round)
        drawLine(tint, Offset(14.5f * k, 10f * k), Offset(18.5f * k, 10f * k), strokeWidth = 1.9f * k, cap = StrokeCap.Round)
        drawLine(tint, Offset(14.5f * k, 14f * k), Offset(18.5f * k, 14f * k), strokeWidth = 1.9f * k, cap = StrokeCap.Round)
    }
}

/** دکمه‌ی شب/روز: خورشید ⇄ ماه با انیمیشن نرم؛ لمس آن تم را با موج دایره‌ای عوض می‌کند. */
@Composable
private fun ThemeToggle() {
    val p by animateFloatAsState(if (Pal.dark) 1f else 0f, tween(500, easing = FastOutSlowInEasing), label = "theme")
    var center by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.size(42.dp).glass(CircleShape)
            .onGloballyPositioned { c ->
                val pos = c.positionInRoot()
                center = Offset(pos.x + c.size.width / 2f, pos.y + c.size.height / 2f)
            }
            .bounceClick { Pal.onToggle(center) },
        contentAlignment = Alignment.Center,
    ) {
        val tint = GreenInk
        Canvas(Modifier.size(24.dp).graphicsLayer { rotationZ = p * 40f }) {
            val k = size.width / 24f
            val c = Offset(12f * k, 12f * k)
            val body = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, (4.6f + 1.2f * p) * k)) }
            // ماه: دایره‌ی برش از گوشه وارد می‌شود
            val cut = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset((12f + 9f - 6.5f * p) * k, (12f - 9f + 6f * p) * k), 4.8f * k * p)) }
            val moon = Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, body, cut)
            drawPath(moon, tint)
            // پرتوهای خورشید
            val ray = 1f - p
            if (ray > 0.01f) {
                for (i in 0 until 8) {
                    val a = i * (PI.toFloat() / 4f)
                    val r1 = (7.4f + 0f) * k
                    val r2 = (7.4f + 2.6f * ray) * k
                    drawLine(tint.copy(alpha = ray), Offset(c.x + cos(a) * r1, c.y + sin(a) * r1), Offset(c.x + cos(a) * r2, c.y + sin(a) * r2), strokeWidth = 1.9f * k, cap = StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
private fun ChevronIcon(tint: Color) {
    // «‹» رو به چپ (جهت «ادامه» در چیدمان راست‌به‌چپ)
    Canvas(Modifier.size(18.dp)) {
        val k = size.width / 24f
        val p = Path().apply { moveTo(15f * k, 4f * k); lineTo(7f * k, 12f * k); lineTo(15f * k, 20f * k) }
        drawPath(p, tint, style = Stroke(width = 3f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

// ═════════════════════════ محتوای اصلی ═════════════════════════
private fun depth(s: Stage): Int = when (s) {
    is Stage.Login -> 0
    is Stage.Busy -> 1
    is Stage.Selves -> 2
    is Stage.Days -> 3
    is Stage.Meals -> 4
    is Stage.Foods -> 5
    is Stage.Waiting -> 6
    is Stage.Qr -> 6
    is Stage.Topup -> 6
    is Stage.Result -> 7
}

@Composable
private fun MainContent(state: AppState) {
    var menu by remember { mutableStateOf(false) }
    BackHandler(enabled = state.canGoBack()) { state.back() }
    BackHandler(enabled = menu) { menu = false }
    LaunchedEffect(menu) { if (menu) state.refreshWallet(force = true) }

    Box(Modifier.fillMaxSize()) {
    AuroraBackground()
    Column(Modifier.fillMaxSize()) {
        val fullGreen = state.stage is Stage.Busy && state.busyStep > 0
        AnimatedVisibility(
            visible = !fullGreen,
            enter = fadeIn(tween(350)) + expandVertically(tween(350)),
            exit = fadeOut(tween(150)) + shrinkVertically(tween(150)),
        ) { Header(state) { menu = !menu } }
        AnimatedContent(
            targetState = state.stage,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                val from = initialState
                val to = targetState
                when {
                    // ورود موفق ← لیست سلف: زوم + محو + بالا آمدن
                    from is Stage.Busy && to is Stage.Selves ->
                        (scaleIn(animationSpec = tween(650, easing = FastOutSlowInEasing), initialScale = 0.82f) +
                            fadeIn(tween(520)) +
                            slideInVertically(tween(650, easing = FastOutSlowInEasing)) { it / 5 }) togetherWith
                            (scaleOut(animationSpec = tween(420), targetScale = 1.14f) + fadeOut(tween(320)))
                    from::class == to::class ->
                        fadeIn(tween(120)) togetherWith fadeOut(tween(90))
                    from is Stage.Busy || to is Stage.Busy || from is Stage.Login || to is Stage.Login ->
                        (fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 16 }) togetherWith fadeOut(tween(180))
                    else -> {
                        val forward = depth(to) > depth(from)
                        (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { w -> if (forward) -w / 3 else w / 3 } +
                            fadeIn(tween(180))) togetherWith
                            (slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { w -> if (forward) w / 3 else -w / 3 } +
                                fadeOut(tween(120)))
                    }
                }
            },
            label = "stage",
        ) { s ->
            when (s) {
                is Stage.Login -> LoginScreen(s, state)
                is Stage.Busy -> BusyScreen(state)
                is Stage.Selves -> ListScreen(
                    title = "سلف موردنظر را انتخاب کنید",
                    subtitle = null,
                    items = s.options,
                    cleanNumbers = true,
                ) { i, _ -> state.pickSelf(i) }
                is Stage.Days -> DaysScreen(s, state)
                is Stage.Meals -> MealsScreen(s, state)
                is Stage.Foods -> ListScreen(
                    title = "غذای موردنظر را انتخاب کنید",
                    subtitle = "${s.day.label} · ${s.meal}",
                    items = s.foods,
                    marks = s.reserved,
                    onQr = { _, food -> state.openQr(s.day, s.meal, food) },
                ) { _, food -> state.pickFood(s.day, s.meal, food) }
                is Stage.Waiting -> WaitingScreen(s, state)
                is Stage.Qr -> QrScreen(s, state)
                is Stage.Topup -> TopupScreen(state)
                is Stage.Result -> ResultScreen(s, state)
            }
        }
    }
    // پنل کاربر (بالا-چپ)
    AnimatedVisibility(
        visible = menu && state.stage !is Stage.Login,
        modifier = Modifier.fillMaxSize(),
        enter = fadeIn(tween(160)),
        exit = fadeOut(tween(120)),
    ) {
        Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable { menu = false }) {
            Box(Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 64.dp).clickable(enabled = false) {}) {
                UserMenu(state) { menu = false }
            }
        }
    }
    }
}

// ═════════════════════════ قفل به‌روزرسانی ═════════════════════════
@Composable
private fun UpdateScreen(info: UpdateInfo) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    BackHandler { (ctx as? android.app.Activity)?.finish() }
    fun open(vararg urls: String) {
        for (u in urls) {
            if (u.isBlank()) continue
            val ok = runCatching {
                ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            if (ok) return
        }
    }
    val pkg = ctx.packageName
    Box(Modifier.fillMaxSize()) {
        AuroraBackground()
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(96.dp).glowBehind(GreenBright, 1.6f, 0.5f).clip(RoundedCornerShape(30.dp)).background(BrandD),
                contentAlignment = Alignment.Center,
            ) { BrandIcon(80.dp) }
            Spacer(Modifier.height(24.dp))
            Text("نیاز به به‌روزرسانی", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = GreenInk)
            Spacer(Modifier.height(10.dp))
            Text(
                info.message.ifBlank { "این نسخه‌ی برنامه دیگر پشتیبانی نمی‌شود. برای ادامه، برنامه را به‌روز کنید." },
                fontSize = 15.sp, color = Ink, textAlign = TextAlign.Center, lineHeight = 24.sp,
            )
            if (info.latestName.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text("نسخه‌ی جدید: ${info.latestName}", fontSize = 13.sp, color = Muted)
            }
            Spacer(Modifier.height(28.dp))
            if (info.url.isNotBlank()) {
                GradientButton("به‌روزرسانی", onClick = { open(info.url) }, modifier = Modifier.fillMaxWidth(), height = 54.dp, shimmer = true)
            } else {
                GradientButton(
                    "دریافت از مایکت", onClick = { open("myket://details?id=$pkg", "https://myket.ir/app/$pkg") },
                    modifier = Modifier.fillMaxWidth(), height = 54.dp, shimmer = true,
                )
                Spacer(Modifier.height(10.dp))
                GhostButton(
                    "دریافت از بازار", onClick = { open("bazaar://details?id=$pkg", "https://cafebazaar.ir/app/$pkg") },
                    modifier = Modifier.fillMaxWidth(), height = 52.dp,
                )
            }
        }
    }
}

// ═════════════════════════ QR code غذا ═════════════════════════
@Composable
private fun QrGlyph(tint: Color) {
    Canvas(Modifier.size(14.dp)) {
        val k = size.width / 24f
        val st = Stroke(width = 2.2f * k, join = StrokeJoin.Round)
        for ((x, y) in listOf(3f to 3f, 14f to 3f, 3f to 14f)) {
            drawRoundRect(tint, topLeft = Offset(x * k, y * k), size = Size(7f * k, 7f * k), cornerRadius = CornerRadius(1.5f * k), style = st)
        }
        drawRect(tint, topLeft = Offset(14f * k, 14f * k), size = Size(3.2f * k, 3.2f * k))
        drawRect(tint, topLeft = Offset(18.8f * k, 18.8f * k), size = Size(2.4f * k, 2.4f * k))
        drawRect(tint, topLeft = Offset(18.8f * k, 14f * k), size = Size(2.4f * k, 2.4f * k))
    }
}

/** قاب QR: حلقه‌ی رنگیِ چرخان + درخشش نرم پشت آن. */
@Composable
private fun QrFrame(content: @Composable () -> Unit) {
    val ang = 35f
    val outer = RoundedCornerShape(34.dp)
    Box(
        Modifier.glowBehind(GreenBright, 0.95f, 0.30f)
            .clip(outer)
            .drawBehind {
                val big = maxOf(size.width, size.height) * 1.6f
                rotate(ang, center) {
                    drawRect(
                        Brush.sweepGradient(listOf(GreenBright, Lime, Teal, Color(0xFF2B3FA0), GreenBright), center),
                        topLeft = Offset(center.x - big, center.y - big), size = Size(big * 2f, big * 2f),
                    )
                }
            }
            .padding(4.dp),
    ) {
        Surface(shape = RoundedCornerShape(30.dp), color = Color.White) { content() }
    }
}

@Composable
private fun QrScreen(s: Stage.Qr, state: AppState) {
    // برای اسکن راحت‌تر، تا وقتی این صفحه باز است روشنایی صفحه بالا می‌رود
    val ctx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.DisposableEffect(Unit) {
        val w = (ctx as? android.app.Activity)?.window
        val old = w?.attributes?.screenBrightness
        w?.let { it.attributes = it.attributes.also { a -> a.screenBrightness = 1f } }
        onDispose { w?.let { it.attributes = it.attributes.also { a -> a.screenBrightness = old ?: -1f } } }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("QR code غذا", fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
        Text("${s.day.label} · ${s.meal}", fontSize = 13.sp, color = Muted, modifier = Modifier.padding(top = 4.dp))
        Box(Modifier.padding(top = 10.dp).clip(RoundedCornerShape(50)).background(GreenLight).padding(horizontal = 16.dp, vertical = 6.dp)) {
            Text(s.food, fontSize = 15.sp, color = GreenInk, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(24.dp))
        val img = state.qrImage
        when {
            img != null -> {
                QrFrame {
                    Image(
                        bitmap = img, contentDescription = "QR code",
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        modifier = Modifier.padding(14.dp).size(280.dp),
                    )
                }
                if (state.qrText.isNotBlank()) {
                    // شماره‌ی زیر QR (برای رزرو با شماره): درشت، سبز در حالت روز و سفید در حالت شب
                    val big = state.qrText.length <= 28
                    Spacer(Modifier.height(20.dp))
                    GlassCard(Modifier.fillMaxWidth(), RoundedCornerShape(24.dp)) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                state.qrText,
                                fontSize = if (big) 38.sp else 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = if (big) 3.sp else 0.sp,
                                color = if (Pal.dark) Color.White else Green,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text("با این شماره هم می‌توانید غذا را تحویل بگیرید", fontSize = 12.sp, color = Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                GhostButton("بارگذاری دوباره", onClick = { state.reloadQr() }, modifier = Modifier.fillMaxWidth())
                if (state.qrLog.isNotBlank()) Text("⏱ ${state.qrLog}", fontSize = 10.sp, color = Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
            }
            state.qrError != null -> {
                Spacer(Modifier.height(20.dp))
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(WarnBg).border(1.dp, WarnAmber.copy(alpha = 0.35f), RoundedCornerShape(20.dp)).padding(16.dp)) {
                    Text(state.qrError!!, fontSize = 14.sp, color = WarnAmber, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(16.dp))
                GradientButton("تلاش دوباره", onClick = { state.reloadQr() }, modifier = Modifier.fillMaxWidth(), height = 52.dp)
                if (state.qrLog.isNotBlank()) Text("⏱ ${state.qrLog}", fontSize = 10.sp, color = Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
            }
            else -> {
                Spacer(Modifier.height(60.dp))
                BounceDots(Green)
                Spacer(Modifier.height(14.dp))
                Text("لطفا چندین لحظه صبر نمایید", fontSize = 15.sp, color = GreenInk, fontWeight = FontWeight.Medium)
            }
        }
    }
}

// ═════════════════════════ افزایش اعتبار ═════════════════════════
private fun String.enDigits(): String = map { if (it in '۰'..'۹') '0' + (it - '۰') else it }.joinToString("")
private fun fmtNum(n: Long): String = java.text.NumberFormat.getInstance(java.util.Locale.US).format(n).toFa()

@Composable
private fun TopupScreen(state: AppState) {
    var text by remember { mutableStateOf("") }
    val rial = text.enDigits().filter { it.isDigit() }.toLongOrNull() ?: 0L
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    Column(
        Modifier.fillMaxSize()
            .pointerInput(Unit) { detectTapGestures(onTap = { focus.clearFocus(); keyboard?.hide() }) }
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("افزایش اعتبار", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(BrandD).orbs().padding(18.dp)) {
            Column {
                Text("اعتبار فعلی", fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
                Text(
                    state.userCredit.ifEmpty { "—" }.toFa(),
                    fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        when (state.topupPhase) {
            "working" -> {
                Spacer(Modifier.height(50.dp))
                BounceDots(Green)
                Spacer(Modifier.height(14.dp))
                Text(state.topupText.ifEmpty { "لطفا چندین لحظه صبر نمایید" }, fontSize = 15.sp, color = GreenInk, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            }
            "browser" -> {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(GreenLight).padding(16.dp)) {
                    Text(
                        "صفحه‌ی بانک در مرورگر گوشی باز شد. پرداخت را آنجا کامل کنید و بعد به همین برنامه برگردید؛ اعتبار جدید خودکار نشان داده می‌شود.",
                        fontSize = 14.sp, color = GreenInk, lineHeight = 22.sp, textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(24.dp))
                BounceDots(Green)
                Text("در انتظار پرداخت…", fontSize = 13.sp, color = Muted, modifier = Modifier.padding(top = 10.dp))
                Spacer(Modifier.height(20.dp))
                GhostButton("بازگشت", onClick = { state.back() }, modifier = Modifier.fillMaxWidth())
            }
            "done" -> {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(GreenLight).padding(18.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text("✓ پرداخت انجام شد", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = GreenInk)
                        Text("اعتبار جدید: ${state.userCredit.toFa()}", fontSize = 16.sp, color = Ink, modifier = Modifier.padding(top = 8.dp))
                    }
                }
                Spacer(Modifier.height(20.dp))
                GradientButton("بازگشت", onClick = { state.back() }, modifier = Modifier.fillMaxWidth(), height = 52.dp)
            }
            else -> {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.enDigits().filter { c -> c.isDigit() }.take(12) }, singleLine = true,
                    label = { Text("مبلغ (ریال)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = FieldShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Green, focusedLabelColor = Green, cursorColor = Green, unfocusedBorderColor = GreenMid,
                        focusedTextColor = Ink, unfocusedTextColor = Ink, unfocusedLabelColor = Muted,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    for (v in listOf(200_000L, 500_000L, 1_000_000L)) {
                        Box(
                            Modifier.weight(1f).bounceClick { text = v.toString() }.glass(RoundedCornerShape(16.dp)).padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(fmtNum(v), color = GreenInk, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    }
                }
                if (rial > 0) {
                    Spacer(Modifier.height(12.dp))
                    Text("مبلغ پرداخت: ${fmtNum(rial)} ریال", fontSize = 15.sp, color = GreenInk, fontWeight = FontWeight.Bold)
                }
                state.topupError?.let {
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ErrBg).padding(12.dp)) { Text("⚠ $it", color = ErrorRed, fontSize = 14.sp) }
                }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(GreenLight).padding(12.dp)) {
                    Text("برنامه دکمه‌ی «افزایش اعتبار» سایت را می‌زند و مبلغ را وارد می‌کند، بعد درگاه بانک را در مرورگر گوشی باز می‌کند. اطلاعات کارت را فقط در صفحه‌ی بانک وارد کنید.", fontSize = 12.sp, color = GreenInk, lineHeight = 19.sp)
                }
                Spacer(Modifier.height(16.dp))
                GradientButton(
                    text = if (rial > 0) "پرداخت ${fmtNum(rial)} ریال" else "پرداخت",
                    onClick = { state.startTopup(rial) }, enabled = rial > 0,
                    modifier = Modifier.fillMaxWidth(), height = 56.dp, fontSize = 16.sp, shimmer = true,
                )
            }
        }
    }
}

// ═════════════════════════ نوار بالا ═════════════════════════
@Composable
private fun Header(state: AppState, onUser: () -> Unit) {
    var taps by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // فلش برگشت (همیشه دیده می‌شود، به‌جز صفحه‌ی ورود)
            AnimatedVisibility(
                visible = state.canGoBack(),
                enter = fadeIn(tween(250)) + scaleIn(animationSpec = tween(250), initialScale = 0.6f),
                exit = fadeOut(tween(150)) + scaleOut(animationSpec = tween(150), targetScale = 0.6f),
            ) {
                Box(
                    Modifier.padding(end = 10.dp).size(42.dp).bounceClick { state.back() }.glass(CircleShape),
                    contentAlignment = Alignment.Center,
                ) { ArrowIcon(GreenInk) }
            }
            // آیکون برنامه کنار نام (۵ بار لمس = نمایش مرورگر برای عیب‌یابی)
            Box(
                Modifier.size(42.dp)
                    .bounceClick {
                        taps++
                        if (taps >= 5) { taps = 0; state.showBrowser = true }
                    }
                    .clip(RoundedCornerShape(14.dp)).background(BrandD),
                contentAlignment = Alignment.Center,
            ) { BrandIcon(34.dp, Color.White) }
            Spacer(Modifier.weight(1f))
            ThemeToggle()
            if (state.stage !is Stage.Login) {
                Spacer(Modifier.width(8.dp))
                UserPill(state.userName, state.userCredit, onUser)
            }
        }
        Box(
            Modifier.fillMaxWidth().height(1.dp)
                .background(Brush.horizontalGradient(listOf(GreenMid.copy(alpha = 0f), GreenMid, GreenMid.copy(alpha = 0f))))
        )
    }
}

/** آواتار ساده: دایره‌ی سبز با سر و شانه‌ی سفید. */
@Composable
private fun UserAvatar(dp: Dp) {
    Box(Modifier.size(dp).clip(CircleShape).background(BrandD)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            drawCircle(Color.White, radius = w * 0.17f, center = Offset(w * 0.5f, w * 0.38f))
            drawOval(Color.White, topLeft = Offset(w * 0.22f, w * 0.62f), size = Size(w * 0.56f, w * 0.52f))
        }
    }
}

@Composable
private fun ChevronDown(tint: Color) {
    Canvas(Modifier.size(14.dp)) {
        val k = size.width / 24f
        val p = Path().apply { moveTo(5f * k, 9f * k); lineTo(12f * k, 16f * k); lineTo(19f * k, 9f * k) }
        drawPath(p, tint, style = Stroke(width = 3f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** دکمه‌ی کاربر (بالا-چپ): آواتار + نام؛ با لمس، پنل کاربر باز می‌شود. */
@Composable
private fun UserPill(name: String, credit: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.bounceClick(onClick = onClick).glass(shape)
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UserAvatar(32.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.widthIn(max = 120.dp)) {
            Text(
                if (name.isEmpty()) "کاربر" else name,
                fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (credit.isNotEmpty()) {
                Text(
                    credit.toFa(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Green,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        ChevronDown(Muted)
    }
}

@Composable
private fun InfoRow(label: String, value: String, icon: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(GreenLight.copy(alpha = 0.6f)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.width(10.dp))
        Text(label, fontSize = 13.sp, color = Muted, modifier = Modifier.weight(1f))
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = GreenInk)
    }
}

@Composable
private fun UserMenu(state: AppState, onClose: () -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Column(Modifier.width(300.dp).shadow(18.dp, shape).glass(shape, strong = true).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            UserAvatar(54.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (state.userName.isEmpty()) "کاربر" else state.userName,
                    fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Ink,
                )
                Text("دانشگاه گیلان", fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        // کارت اعتبار
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(BrandD).orbs().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("اعتبار شما", fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
                    Text(
                        state.userCredit.ifEmpty { "—" }.toFa(),
                        fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                WalletIcon(Color.White)
            }
        }
        Spacer(Modifier.height(10.dp))
        InfoRow("کد دانشجویی", state.userCode.ifEmpty { "—" }.toFa()) { IdCardIcon(Green) }
        Spacer(Modifier.height(16.dp))
        Spacer(Modifier.height(2.dp))
        GhostButton("خروج از حساب", onClick = { onClose(); state.logout() }, modifier = Modifier.fillMaxWidth(), color = ErrorRed)
    }
}

// ═════════════════════════ اجزای مشترک ═════════════════════════
@Composable
private fun Title(text: String, sub: String? = null) {
    Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(5.dp).height(28.dp).clip(CircleShape).background(BrandV))
            Spacer(Modifier.width(10.dp))
            Text(text, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
        }
        if (sub != null) Text(sub, fontSize = 13.sp, color = Muted, modifier = Modifier.padding(top = 6.dp, start = 15.dp))
    }
}

/** ظاهر شدن آرام و پله‌ای آیتم‌ها (فقط هنگام رفتن به جلو؛ هنگام برگشت بدون انیمیشن تا روان باشد). */
@Composable
private fun Appear(index: Int, content: @Composable () -> Unit) {
    val animate = remember { Motion.stagger }
    var on by remember { mutableStateOf(!animate) }
    LaunchedEffect(Unit) { if (animate) { delay((index * 25L).coerceAtMost(125L)); on = true } }
    val v by animateFloatAsState(if (on) 1f else 0f, tween(if (animate) 200 else 0, easing = FastOutSlowInEasing), label = "appear")
    Box(Modifier.graphicsLayer { alpha = v; translationY = (1f - v) * 28f; scaleX = 0.94f + 0.06f * v; scaleY = 0.94f + 0.06f * v }) { content() }
}

@Composable
private fun CardRow(onClick: () -> Unit, hot: Boolean = false, content: @Composable RowScope.() -> Unit) {
    val base = Modifier.fillMaxWidth().bounceClick(onClick = onClick)
    val styled = if (hot) {
        base.shadow(14.dp, CardShape, ambientColor = Green, spotColor = Green)
            .background(BrandD, CardShape)
            .orbs()
    } else base.glass(CardShape)
    Row(
        styled.padding(horizontal = 18.dp, vertical = 17.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

// ═════════════════════════ ورود ═════════════════════════
@Composable
private fun LoginScreen(s: Stage.Login, state: AppState) {
    var id by remember { mutableStateOf(state.studentId) }
    var pw by remember { mutableStateOf(state.password) }
    var show by remember { mutableStateOf(false) }
    var save by remember { mutableStateOf(state.remember) }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Green, focusedLabelColor = Green, cursorColor = Green, unfocusedBorderColor = GreenMid,
        focusedTextColor = Ink, unfocusedTextColor = Ink, disabledTextColor = Muted,
        unfocusedLabelColor = Muted, focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
    )
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    Column(
        Modifier.fillMaxSize()
            .pointerInput(Unit) { detectTapGestures(onTap = { focus.clearFocus(); keyboard?.hide() }) }   // لمس بیرون از کادرها = بستن کیبورد
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val fy = 0f
        Box(
            Modifier.graphicsLayer { translationY = fy * density }
                .size(92.dp)
                .glowBehind(GreenBright, 1.6f, 0.55f)
                .clip(RoundedCornerShape(30.dp)).background(BrandD)
                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(30.dp)),
            contentAlignment = Alignment.Center,
        ) { BrandIcon(76.dp) }
        Spacer(Modifier.height(16.dp))
        Text("ورود به سماد", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = GreenInk)
        Text("رزرو غذا، سریع‌تر از همیشه", fontSize = 13.sp, color = Muted, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(20.dp))
        Box(Modifier.fillMaxWidth().glass(RoundedCornerShape(30.dp))) {
        Column(Modifier.padding(18.dp)) {
        var idFocused by remember { mutableStateOf(false) }
        OutlinedTextField(
            value = id, onValueChange = { id = it }, singleLine = true,
            label = { Text("شماره دانشجویی") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = FieldShape, colors = fieldColors,
            modifier = Modifier.fillMaxWidth().onFocusChanged { idFocused = it.isFocused },
        )
        // حساب‌های قبلیِ ذخیره‌شده روی همین گوشی: با لمس کادر شماره‌ی دانشجویی پیشنهاد می‌شوند
        val sugg = state.savedAccounts.filter { it != id.trim() && (id.isBlank() || it.startsWith(id.trim())) }.take(4)
        AnimatedVisibility(visible = idFocused && sugg.isNotEmpty(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("ورود با حساب قبلی", fontSize = 12.sp, color = Muted)
                sugg.forEach { acc ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(GreenLight)
                            .clickable { id = acc; pw = state.savedPassword(acc); save = true; focus.clearFocus(); keyboard?.hide() }
                            .padding(start = 14.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(acc, fontSize = 16.sp, color = GreenInk, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).clickable { state.removeAccount(acc) },
                            contentAlignment = Alignment.Center,
                        ) { Text("✕", fontSize = 15.sp, color = Muted, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = pw, onValueChange = { pw = it }, singleLine = true,
            label = { Text("رمز عبور") },
            visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                Box(Modifier.size(40.dp).clip(CircleShape).clickable { show = !show }, contentAlignment = Alignment.Center) {
                    EyeIcon(open = show, tint = Green)
                }
            },
            shape = FieldShape, colors = fieldColors,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(GreenLight).padding(12.dp),
        ) {
            Text(
                "دانشگاه: دانشگاه گیلان\nاگر «ذخیره‌ی اطلاعات» را بزنید، نام کاربری و رمز فقط روی همین گوشی و به‌صورت رمزشده ذخیره می‌شود.",
                fontSize = 12.sp, color = GreenInk, lineHeight = 19.sp,
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { save = !save }.padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = save, onCheckedChange = { save = it }, colors = CheckboxDefaults.colors(checkedColor = Green))
            Text("ذخیره‌ی اطلاعات ورود", fontSize = 14.sp, color = GreenInk)
        }
        if (s.error != null) {
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ErrBg).padding(12.dp),
            ) { Text("⚠ ${s.error}", color = ErrorRed, fontSize = 14.sp) }
        }
        Spacer(Modifier.height(18.dp))
        GradientButton(
            text = "ورود",
            onClick = { state.submitLogin(id, pw, save) },
            enabled = id.isNotBlank() && pw.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            height = 56.dp, fontSize = 17.sp, shimmer = true,
        )
        }
        }
    }
}

// ═════════════════════════ در حال کار ═════════════════════════
@Composable
private fun BusyScreen(state: AppState) {
    val text = state.busyText
    var slow by remember(text) { mutableStateOf(false) }
    LaunchedEffect(text) { delay(10_000); slow = true }
    val login = state.busyStep > 0
    val label = if (slow) "لطفا چندین لحظه صبر نمایید" else text
    if (login) {
        // ورود اولیه: شفق سبز تیره + لوگو + سه نقطه‌ی پرنده
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AuroraBackground(forceDark = true)
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                BrandIcon(72.dp, Color.White)
                Spacer(Modifier.height(10.dp))
                BounceDots()
                Spacer(Modifier.height(10.dp))
                Text(label, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
            }
        }
    } else {
        // کارهای کوتاه بعدی: کارت شیشه‌ای کوچک با سه نقطه و متن
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GlassCard(shape = RoundedCornerShape(28.dp)) {
                Column(Modifier.padding(horizontal = 32.dp, vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    BounceDots(Green)
                    Spacer(Modifier.height(14.dp))
                    Text(label, fontSize = 15.sp, color = GreenInk, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

// ═════════════════════════ لیست ساده (سلف / غذا) — بدون شماره ═════════════════════════
@Composable
private fun ListScreen(
    title: String, subtitle: String?, items: List<String>, cleanNumbers: Boolean = false,
    marks: List<Boolean> = emptyList(),
    onQr: ((Int, String) -> Unit)? = null,
    onPick: (Int, String) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Title(title, subtitle)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(items) { i, text ->
                Appear(i) {
                    CardRow(onClick = { onPick(i, text) }) {
                        Box(Modifier.width(4.dp).height(26.dp).clip(CircleShape).background(BrandV))
                        Spacer(Modifier.width(12.dp))
                        // نام کامل (بدون بریدن)
                        Text(
                            if (cleanNumbers) text.replace(Regex("\\s*[-–]\\s*[0-9۰-۹]+\\s*$"), "") else text,
                            fontSize = 16.sp, color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(10.dp))
                        if (marks.getOrNull(i) == true) {
                            if (onQr != null) {
                                Row(
                                    Modifier.bounceClick { onQr(i, text) }
                                        .clip(RoundedCornerShape(50)).background(GreenLight).border(1.dp, GreenBright, RoundedCornerShape(50))
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    QrGlyph(GreenInk)
                                    Spacer(Modifier.width(5.dp))
                                    Text("QR code", color = GreenInk, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.width(6.dp))
                            }
                            Box(Modifier.clip(RoundedCornerShape(50)).background(BrandH).padding(horizontal = 10.dp, vertical = 3.dp)) {
                                Text("رزرو شده", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(GreenLight),
                            contentAlignment = Alignment.Center,
                        ) { ChevronIcon(Green) }
                    }
                }
            }
        }
    }
}

// ═════════════════════════ روزها ═════════════════════════
@Composable
private fun DaysScreen(s: Stage.Days, state: AppState) {
    Column(Modifier.fillMaxSize()) {
        Title("روز موردنظر را انتخاب کنید", "فقط روزهای امروز به بعد نمایش داده می‌شود.")
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(s.items) { i, d ->
                Appear(i) {
                    CardRow(onClick = { state.pickDay(d) }, hot = d.today) {
                        Box(Modifier.width(4.dp).height(26.dp).clip(CircleShape).background(if (d.today) Color.White else GreenBright))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            d.label, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold,
                            color = if (d.today) Color.White else GreenInk, modifier = Modifier.weight(1f),
                        )
                        if (d.today) {
                            Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White).padding(horizontal = 12.dp, vertical = 4.dp)) {
                                Text("امروز", color = GreenDark, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(10.dp))
                        }
                        Box(
                            Modifier.size(34.dp).clip(CircleShape)
                                .background(if (d.today) Color.White.copy(alpha = 0.25f) else GreenLight),
                            contentAlignment = Alignment.Center,
                        ) { ChevronIcon(if (d.today) Color.White else Green) }
                    }
                }
            }
        }
    }
}

// ═════════════════════════ وعده‌ها ═════════════════════════
@Composable
private fun MealsScreen(s: Stage.Meals, state: AppState) {
    val icons = listOf("🍳", "🍛", "🌙")
    // صبحانه: طلوع (کهربایی ← سبز)، ناهار: زمردی ← فیروزه‌ای، شام: فیروزه‌ای ← شب
    val grads = listOf(
        listOf(Color(0xFFE0891A), Color(0xFF1FA85F)),
        listOf(Color(0xFF1FB86A), Color(0xFF0C7C6E)),
        listOf(Color(0xFF0C8C78), Color(0xFF2B3FA0)),
    )
    Column(Modifier.fillMaxSize()) {
        Title("کدام وعده؟", s.day.label)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            MEALS.forEachIndexed { i, meal ->
                val n = s.counts.getOrElse(i) { 0 }
                val enabled = n > 0
                val g = grads[i % 3]
                Appear(i) {
                    val shape = RoundedCornerShape(28.dp)
                    Row(
                        Modifier.fillMaxWidth()
                            .bounceClick(enabled = enabled) { state.pickMeal(s.day, meal) }
                            .then(
                                if (enabled) Modifier.shadow(16.dp, shape, ambientColor = g[1], spotColor = g[1])
                                    .background(Brush.linearGradient(g), shape).orbs()
                                else Modifier.glass(shape).alpha(0.8f)
                            )
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(54.dp).clip(CircleShape)
                                .background(if (enabled) Color.White.copy(alpha = 0.22f) else GreenLight),
                            contentAlignment = Alignment.Center,
                        ) { Text(icons.getOrElse(i) { "🍽" }, fontSize = 26.sp) }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                meal, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold,
                                color = if (enabled) Color.White else Muted,
                            )
                            Text(
                                if (enabled) "${n.toString().toFa()} غذا" else "غذایی ندارد",
                                fontSize = 13.sp, color = if (enabled) Color(0xFFE3F6EA) else Muted,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        if (enabled) ChevronIcon(Color.White)
                    }
                }
            }
        }
    }
}

// ═════════════════════════ رصد ═════════════════════════
@Composable
private fun WaitingScreen(s: Stage.Waiting, state: AppState) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(250.dp), contentAlignment = Alignment.Center) {
            RadarRings(Modifier.fillMaxSize(), if (s.queued) WarnAmber else GreenBright)
            Box(
                Modifier.size(150.dp).shadow(26.dp, CircleShape, ambientColor = Green, spotColor = Green)
                    .background(BrandD, CircleShape),
                contentAlignment = Alignment.Center,
            ) { BasketAlert(112.dp) }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            if (s.queued) "در صف رزرو هستید" else "در حال رصد سبد سبز…",
            fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = GreenInk,
        )
        if (s.queued) {
            Spacer(Modifier.height(10.dp))
            Box(Modifier.clip(RoundedCornerShape(18.dp)).background(WarnBg).border(1.dp, WarnAmber.copy(alpha = 0.35f), RoundedCornerShape(18.dp)).padding(12.dp)) {
                Text(
                    "غذای کافی موجود نیست؛ سبد را فرد دیگری زودتر گرفت. در صف رفرش می‌مانیم تا نوبت شما برسد.",
                    fontSize = 13.sp, color = WarnAmber, textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        GlassCard(shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(s.food, fontSize = 15.sp, color = Ink, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
                Text("${s.day.label} · ${s.meal}", fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 4.dp))
            }
        }
        Row(
            Modifier.padding(top = 14.dp).clip(RoundedCornerShape(50)).background(GreenLight)
                .padding(start = 8.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PulseDot(GreenBright)
            Spacer(Modifier.width(2.dp))
            Text(
                "تعداد بررسی تا الان: ${state.ticks.toString().toFa()}",
                fontSize = 12.sp, color = GreenInk, fontWeight = FontWeight.Bold,
            )
        }
        if (state.waitNote.isNotEmpty()) {
            Text(state.waitNote, fontSize = 12.sp, color = WarnAmber, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
        }
        Text(
            "به‌محض آمدن سبد سبز خودکار رزرو می‌شود.\nمی‌توانید دکمه‌ی خانه را بزنید و از برنامه بیرون بروید؛ برنامه را از لیست برنامه‌های اخیر نبندید.",
            fontSize = 12.sp, color = Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp),
        )
        Spacer(Modifier.height(22.dp))
        GhostButton("توقف و بازگشت", onClick = { state.back() }, height = 50.dp)
    }
}

// ═════════════════════════ نتیجه ═════════════════════════
@Composable
private fun ResultScreen(s: Stage.Result, state: AppState) {
    val (c1, c2, icon) = when (s.kind) {
        Kind.SUCCESS -> Triple(GreenBright, Teal, "✓")
        Kind.INFO -> Triple(GreenBright, Teal, "i")
        Kind.WARN -> Triple(Color(0xFFF7B731), Color(0xFFE8890C), "!")
        Kind.ERROR -> Triple(Color(0xFFFF6B5E), Color(0xFFC62828), "×")
    }
    val titleColor = when (s.kind) {
        Kind.SUCCESS, Kind.INFO -> GreenInk
        Kind.WARN -> WarnAmber
        Kind.ERROR -> ErrorRed
    }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val pop by animateFloatAsState(
        if (shown) 1f else 0.3f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "pop",
    )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(230.dp), contentAlignment = Alignment.Center) {
            if (s.kind == Kind.SUCCESS) ConfettiBurst(Modifier.fillMaxSize())
            Box(
                Modifier.graphicsLayer { scaleX = pop; scaleY = pop }
                    .size(104.dp)
                    .glowBehind(c1, 1.7f, 0.45f)
                    .clip(CircleShape).background(Brush.linearGradient(listOf(c1, c2)))
                    .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text(icon, color = Color.White, fontSize = 50.sp, fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(6.dp))
        Text(s.title, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = titleColor, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        s.lines.forEach { Text(it, fontSize = 15.sp, color = Ink, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 2.dp)) }
        Spacer(Modifier.height(28.dp))
        GradientButton(
            text = "بازگشت به لیست روزها", onClick = { state.backToDays() },
            modifier = Modifier.fillMaxWidth(), height = 54.dp, fontSize = 16.sp, shimmer = true,
        )
        if (s.canRetry) {
            TextButton(onClick = { state.retry() }) { Text("تلاش دوباره از ابتدا", color = Green) }
        }
    }
}

private fun String.toFa(): String = map { if (it in '0'..'9') "۰۱۲۳۴۵۶۷۸۹"[it - '0'] else it }.joinToString("")
