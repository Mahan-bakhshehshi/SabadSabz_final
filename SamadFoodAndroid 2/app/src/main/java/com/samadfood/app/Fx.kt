package com.samadfood.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ═════════════════════ گرادیانت‌های برند ═════════════════════
val BrandD: Brush get() = Brush.linearGradient(BrandColors)          // مورب
val BrandV: Brush get() = Brush.verticalGradient(BrandColors)        // عمودی
val BrandH: Brush get() = Brush.horizontalGradient(BrandColors)      // افقی

// ═════════════════════ پس‌زمینه‌ی شفق ═════════════════════
/** سه لکه‌ی نورِ نرم که آهسته روی زمینه شناورند + شبکه‌ی نقطه‌ای بسیار کمرنگ. */
@Composable
fun AuroraBackground(forceDark: Boolean? = null, modifier: Modifier = Modifier) {
    // ثابت و یک‌بار کشیده‌شده (کش می‌شود)؛ انیمیشنِ دائمیِ تمام‌صفحه برنامه را کند می‌کرد
    val dark = forceDark ?: Pal.dark
    val base = if (forceDark == true) Color(0xFF062A1A) else Bg
    val cA = if (dark) Color(0xFF14C46B) else Color(0xFF45D68A)
    val cB = if (dark) Color(0xFF0E8F8A) else Color(0xFF5ADBD0)
    val cC = if (dark) Color(0xFF9BE15D) else Color(0xFFD5F27A)
    val kA = if (dark) 0.30f else 0.28f
    val kB = if (dark) 0.26f else 0.26f
    val kC = if (dark) 0.16f else 0.20f
    val dot = if (dark) Color.White.copy(alpha = 0.05f) else Color(0xFF0F5C32).copy(alpha = 0.07f)
    Box(
        modifier.fillMaxSize().background(base).drawWithCache {
            val w = size.width
            val h = size.height
            val m = maxOf(w, h)
            fun blob(c: Color, a: Float, cx: Float, cy: Float, r: Float) = Brush.radialGradient(
                listOf(c.copy(alpha = a), c.copy(alpha = a * 0.45f), c.copy(alpha = 0f)),
                center = Offset(cx, cy), radius = r,
            )
            val bA = blob(cA, kA, w * 0.30f, h * 0.14f, m * 0.62f)
            val bB = blob(cB, kB, w * 0.78f, h * 0.62f, m * 0.70f)
            val bC = blob(cC, kC, w * 0.40f, h * 0.97f, m * 0.55f)
            val fade = 70.dp.toPx()
            val top = Brush.verticalGradient(listOf(base, base.copy(alpha = 0f)), startY = 0f, endY = fade)
            val gap = 26.dp.toPx()
            val pts = ArrayList<Offset>()
            var y = gap / 2f
            while (y < h) {
                var x = gap / 2f
                while (x < w) { pts.add(Offset(x, y)); x += gap }
                y += gap
            }
            val sw = 1.6.dp.toPx()
            onDrawBehind {
                drawRect(bA); drawRect(bB); drawRect(bC)
                drawRect(top, size = Size(w, fade))
                drawPoints(pts, PointMode.Points, dot, strokeWidth = sw, cap = StrokeCap.Round)
            }
        }
    )
}

// ═════════════════════ لمس با جهش فنری ═════════════════════
fun Modifier.bounceClick(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (pressed && enabled) 0.95f else 1f,
        spring(dampingRatio = 0.5f, stiffness = 420f), label = "bounce",
    )
    Modifier
        .graphicsLayer { scaleX = s; scaleY = s }
        .clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick)
}

// ═════════════════════ شیشه‌ای ═════════════════════
private val GlassDefault = RoundedCornerShape(24.dp)

/** سطح نیمه‌شفاف با لبه‌ی گرادیانتیِ نورانی؛ پس‌زمینه‌ی شفق از پشتش دیده می‌شود. */
fun Modifier.glass(shape: Shape = GlassDefault, strong: Boolean = false): Modifier {
    val dark = Pal.dark
    val fill = if (dark) Color(0xFF14231B).copy(alpha = if (strong) 0.94f else 0.58f)
    else Color.White.copy(alpha = if (strong) 0.96f else 0.72f)
    val edge = if (dark) listOf(Color.White.copy(alpha = 0.22f), Color(0xFF2BD17E).copy(alpha = 0.12f), Color.White.copy(alpha = 0.05f))
    else listOf(Color.White, Color(0xFFB7E4C7), Color(0xFFD9EEE0))
    return this
        .background(fill, shape)
        .border(1.dp, Brush.linearGradient(edge), shape)
        .clip(shape)
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier, shape: Shape = GlassDefault, strong: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.glass(shape, strong), content = content)
}

/** درخشش نرمِ رنگی پشت یک المان (بیرون از کادرش هم کشیده می‌شود). */
fun Modifier.glowBehind(color: Color, radiusScale: Float = 1f, alpha: Float = 0.5f): Modifier = drawBehind {
    val r = size.minDimension * radiusScale
    drawCircle(
        Brush.radialGradient(listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)), center = center, radius = r),
        radius = r, center = center,
    )
}

/** دو دایره‌ی شفاف تزئینی روی کارت‌های گرادیانتی. */
fun Modifier.orbs(): Modifier = drawBehind {
    drawCircle(Color.White.copy(alpha = 0.11f), radius = size.height * 1.1f, center = Offset(size.width * 0.06f, size.height * 0.05f))
    drawCircle(Color.White.copy(alpha = 0.07f), radius = size.height * 0.7f, center = Offset(size.width * 0.96f, size.height * 1.05f))
}

// ═════════════════════ دکمه‌ها ═════════════════════
/** دکمه‌ی گرادیانتی با درخشش، براق‌شدگی و (اختیاری) نور عبوری. */
@Composable
fun GradientButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, height: Dp = 54.dp, fontSize: TextUnit = 16.sp,
    colors: List<Color> = BrandColors, shimmer: Boolean = false,
) {
    val shape = RoundedCornerShape(50)
    val glow = colors.getOrElse(1) { Green }
    Box(
        modifier.height(height)
            .bounceClick(enabled, onClick)
            .then(if (enabled) Modifier.shadow(12.dp, shape, ambientColor = glow, spotColor = glow) else Modifier)
            .clip(shape)
            .background(
                if (enabled) Brush.horizontalGradient(colors) else Brush.horizontalGradient(listOf(DisabledA, DisabledB)),
                shape,
            )
            .drawBehind {
                if (enabled) {
                    drawRect(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0f)),
                            endY = size.height * 0.55f,
                        )
                    )
                    if (false && shimmer) {
                        val cx = 0.5f * size.width
                        val half = size.width * 0.18f
                        drawRect(
                            Brush.horizontalGradient(
                                listOf(Color.White.copy(alpha = 0f), Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0f)),
                                startX = cx - half, endX = cx + half,
                            )
                        )
                    }
                }
            }
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = if (enabled) Color.White else Muted,
            fontSize = fontSize, fontWeight = FontWeight.ExtraBold,
        )
    }
}

/** دکمه‌ی خطی و شفاف (کارهای فرعی). */
@Composable
fun GhostButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    height: Dp = 48.dp, color: Color? = null,
) {
    val shape = RoundedCornerShape(50)
    val c = color ?: GreenInk
    Box(
        modifier.height(height)
            .bounceClick(true, onClick)
            .clip(shape)
            .background(c.copy(alpha = 0.08f), shape)
            .border(1.5.dp, c.copy(alpha = 0.55f), shape)
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = c, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
}

// ═════════════════════ جلوه‌های متحرک ═════════════════════
/** حلقه‌های رادار که از مرکز پخش می‌شوند (برای «در حال رصد»). */
@Composable
fun RadarRings(modifier: Modifier = Modifier, color: Color = Green) {
    val t = rememberInfiniteTransition(label = "radar")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2800, easing = LinearEasing), RepeatMode.Restart), label = "rp")
    Canvas(modifier) {
        val r0 = size.minDimension * 0.32f
        val r1 = size.minDimension * 0.50f
        for (i in 0..2) {
            val q = (p + i / 3f) % 1f
            drawCircle(
                color.copy(alpha = (1f - q) * 0.45f),
                radius = r0 + (r1 - r0) * q, center = center,
                style = Stroke(width = 2.dp.toPx()),
            )
        }
    }
}

/** نقطه‌ی زنده با هاله‌ی تپنده. */
@Composable
fun PulseDot(color: Color, dot: Dp = 9.dp) {
    val t = rememberInfiniteTransition(label = "pulse")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "pp")
    Canvas(Modifier.size(dot * 2)) {
        val r = this.size.minDimension / 4f
        drawCircle(color.copy(alpha = (1f - p) * 0.5f), radius = r + r * 1.6f * p)
        drawCircle(color, radius = r)
    }
}

private class Confetto(val angle: Float, val speed: Float, val w: Float, val h: Float, val color: Color, val spin: Float)

/** انفجار کاغذرنگی یک‌بارهٔ کوتاه (برای رزرو موفق). */
@Composable
fun ConfettiBurst(modifier: Modifier = Modifier) {
    val prog = remember { Animatable(0f) }
    LaunchedEffect(Unit) { prog.animateTo(1f, tween(1900, easing = LinearOutSlowInEasing)) }
    val parts = remember {
        val r = kotlin.random.Random(11)
        val cols = listOf(Color(0xFF22C06B), Color(0xFFB6F36A), Color(0xFF2DD4BF), Color(0xFFFFD166), Color(0xFF34D399), Color(0xFFFF8A65))
        List(54) {
            Confetto(
                angle = r.nextFloat() * 2f * PI.toFloat(),
                speed = 0.30f + r.nextFloat() * 0.70f,
                w = 2.5f + r.nextFloat() * 3f,
                h = 1.5f + r.nextFloat() * 2f,
                color = cols[r.nextInt(cols.size)],
                spin = (r.nextFloat() - 0.5f) * 900f,
            )
        }
    }
    Canvas(modifier) {
        val p = prog.value
        if (p < 1f) {
            val reach = size.width * 0.48f
            val a = (1f - p * p).coerceIn(0f, 1f)
            for (c in parts) {
                val d = c.speed * reach * p
                val x = center.x + cos(c.angle) * d
                val y = center.y + sin(c.angle) * d + size.height * 0.30f * p * p
                val w = c.w * density
                val h = c.h * density
                rotate(c.spin * p, Offset(x, y)) {
                    drawRect(c.color.copy(alpha = a), topLeft = Offset(x - w, y - h), size = Size(w * 2f, h * 2f))
                }
            }
        }
    }
}
