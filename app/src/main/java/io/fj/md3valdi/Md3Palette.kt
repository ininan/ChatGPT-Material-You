package io.fj.md3valdi

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.util.SparseIntArray

/**
 * Material You 取色：从系统 wallpaper 派生的 accent 生成一整套语义槽，
 * 把目标的品牌色整体迁移到这把色阶上。映射结果对输入幂等，可以反复套用。
 */
object Md3Palette {

    private const val FALLBACK_ACCENT = 0xFF6750A4.toInt()

    private var accent = FALLBACK_ACCENT
    private var hue = -1f
    private var sat = 0.45f
    private var initialized = false
    private var lastDark: Boolean? = null

    private val cache = SparseIntArray()

    fun init(ctx: Context) {
        if (!initialized) {
            initialized = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                for (name in arrayOf("system_accent1_200", "system_accent1_300", "system_accent1_100")) {
                    val id = ctx.resources.getIdentifier(name, "color", "android")
                    if (id == 0) continue
                    val c = try {
                        ctx.getColor(id)
                    } catch (t: Throwable) {
                        0
                    }
                    if (Color.alpha(c) != 0) {
                        accent = c
                        break
                    }
                }
            }
            val hsv = FloatArray(3)
            Color.colorToHSV(accent, hsv)
            hue = hsv[0]
            sat = maxOf(hsv[1], 0.45f)
        }
        val dark = isDark(ctx)
        if (lastDark != null && lastDark != dark) cache.clear()
        lastDark = dark
    }

    fun isDark(ctx: Context): Boolean =
        ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES

    /** 背景语义：灰阶按亮度进 surface 阶梯，彩色元素整体迁到 primary / primaryContainer。 */
    fun bg(ctx: Context, orig: Int): Int {
        val a = Color.alpha(orig)
        if (a == 0) return orig
        if (Color.red(orig) == 0 && Color.green(orig) == 0 && Color.blue(orig) == 0 && a == 0) return orig
        val hit = cache.get(orig, Int.MIN_VALUE)
        if (hit != Int.MIN_VALUE) return hit
        val dark = isDark(ctx)
        val hsv = FloatArray(3)
        Color.colorToHSV(orig, hsv)
        val out = if (hsv[1] < 0.12f) {
            val tone = if (dark) {
                when {
                    hsv[2] < 0.12f -> 0.055f
                    hsv[2] < 0.26f -> 0.095f
                    hsv[2] < 0.45f -> 0.135f
                    else -> 0.175f
                }
            } else {
                when {
                    hsv[2] > 0.95f -> 0.995f
                    hsv[2] > 0.85f -> 0.965f
                    hsv[2] > 0.60f -> 0.930f
                    else -> 0.895f
                }
            }
            Color.HSVToColor(a, floatArrayOf(hue, if (dark) 0.09f else 0.05f, tone))
        } else {
            if (dark) {
                if (hsv[2] > 0.45f) Color.HSVToColor(a, floatArrayOf(hue, sat, 0.78f))
                else Color.HSVToColor(a, floatArrayOf(hue, sat * 0.55f, 0.30f))
            } else {
                if (hsv[2] > 0.45f) Color.HSVToColor(a, floatArrayOf(hue, sat, 0.42f))
                else Color.HSVToColor(a, floatArrayOf(hue, sat * 0.35f, 0.88f))
            }
        }
        cache.put(orig, out)
        return out
    }

    /** 前景语义：彩色文字（链接、按钮字）→ primary，其余保持明暗对比只染主色调。 */
    fun fg(ctx: Context, orig: Int): Int {
        val a = Color.alpha(orig)
        if (a == 0) return orig
        val hsv = FloatArray(3)
        Color.colorToHSV(orig, hsv)
        val dark = isDark(ctx)
        if (hsv[1] >= 0.12f) {
            return Color.HSVToColor(a, floatArrayOf(hue, sat, if (dark) 0.80f else 0.40f))
        }
        val v = if (dark) {
            if (hsv[2] > 0.50f) 0.92f else 0.72f
        } else {
            if (hsv[2] < 0.50f) 0.12f else 0.42f
        }
        return Color.HSVToColor(a, floatArrayOf(hue, 0.06f, v))
    }

    fun primary(ctx: Context): Int =
        Color.HSVToColor(floatArrayOf(hue, sat, if (isDark(ctx)) 0.78f else 0.42f))

    fun debugInfo(ctx: Context): String =
        "accent=#${Integer.toHexString(accent)} hue=${hue.toInt()} sat=${(sat * 100).toInt()} dark=${isDark(ctx)}"

    fun windowBackground(ctx: Context): Int =
        bg(ctx, if (isDark(ctx)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
}
