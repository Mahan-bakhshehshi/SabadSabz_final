package com.samadfood.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** حالت شب/روز و انیمیشن دایره‌ای تغییر تم. */
object Pal {
    var dark by mutableStateOf(false)
    /** عکس صفحه‌ی قبل از تغییر تم؛ تا پایان انیمیشن روی صفحه می‌ماند. */
    var snapshot by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    var origin by mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)
    /** دکمه‌ی تم، مرکز خودش را (مختصات صفحه) می‌دهد. */
    var onToggle: (androidx.compose.ui.geometry.Offset) -> Unit = {}
}

/** برای صفحه‌هایی که با «برگشت» می‌آیند، آیتم‌ها پله‌پله ظاهر نمی‌شوند (روان‌تر). */
object Motion { var stagger = true }

// رنگ‌ها: خواندن‌شان وابسته به Pal.dark است، پس با تغییر تم، همه‌ی صفحه خودکار دوباره کشیده می‌شود.
val Bg: Color get() = if (Pal.dark) Color(0xFF060D09) else Color(0xFFF1F8F3)
val Surf: Color get() = if (Pal.dark) Color(0xFF111C16) else Color.White
val Green = Color(0xFF1B8A4B)
val GreenDark = Color(0xFF0F5C32)                       // فقط برای پس‌زمینه و گرادیانت
val GreenBright = Color(0xFF1FB86A)                     // سبز روشن برای گرادیانت و درخشش
val Teal = Color(0xFF0C7C6E)                            // انتهای گرادیانت برند
val Lime: Color get() = if (Pal.dark) Color(0xFFC4F37E) else Color(0xFF5FAE1C)
val BrandColors = listOf(GreenBright, Color(0xFF139A5B), Teal)
val GreenInk: Color get() = if (Pal.dark) Color(0xFF7FD6A2) else Color(0xFF0F5C32)   // متن سبز
val GreenLight: Color get() = if (Pal.dark) Color(0xFF14291D) else Color(0xFFE4F6EA)
val GreenMid: Color get() = if (Pal.dark) Color(0xFF244A33) else Color(0xFFBFE3CB)
val Ink: Color get() = if (Pal.dark) Color(0xFFE6F2EA) else Color(0xFF16301F)
val Muted: Color get() = if (Pal.dark) Color(0xFF8FA597) else Color(0xFF6B7F72)
val Divider: Color get() = if (Pal.dark) Color(0xFF1F2D25) else Color(0xFFE2E8DC)
val ErrBg: Color get() = if (Pal.dark) Color(0xFF3A1B19) else Color(0xFFFDECEA)
val WarnBg: Color get() = if (Pal.dark) Color(0xFF3A2F12) else Color(0xFFFFF4D6)
val DisabledA: Color get() = if (Pal.dark) Color(0xFF1B2620) else Color(0xFFF1F1F1)
val DisabledB: Color get() = if (Pal.dark) Color(0xFF17211B) else Color(0xFFE9E9E9)
val ErrorRed: Color get() = if (Pal.dark) Color(0xFFFF8A80) else Color(0xFFB3261E)
val WarnAmber: Color get() = if (Pal.dark) Color(0xFFF2C14E) else Color(0xFF9A6B00)

private val Light = lightColorScheme(
    primary = Green, onPrimary = Color.White, primaryContainer = Color(0xFFE8F5EC), onPrimaryContainer = GreenDark,
    secondary = GreenDark, background = Color(0xFFF1F8F3), onBackground = Color(0xFF16301F),
    surface = Color.White, onSurface = Color(0xFF16301F), surfaceVariant = Color(0xFFE8F5EC),
    outline = Color(0xFFBFE3CB), error = Color(0xFFB3261E),
)
private val Dark = darkColorScheme(
    primary = Green, onPrimary = Color.White, primaryContainer = Color(0xFF16291E), onPrimaryContainer = Color(0xFF7FD6A2),
    secondary = Color(0xFF7FD6A2), background = Color(0xFF060D09), onBackground = Color(0xFFE6F2EA),
    surface = Color(0xFF151F19), onSurface = Color(0xFFE6F2EA), surfaceVariant = Color(0xFF16291E),
    outline = Color(0xFF244A33), error = Color(0xFFFF8A80),
)

@Composable
fun SamadTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (Pal.dark) Dark else Light, content = content)
}
