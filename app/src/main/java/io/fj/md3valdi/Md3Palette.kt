package io.fj.md3valdi

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.TypedValue
import com.google.android.material.shape.CornerFamily
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.shape.ShapeAppearanceModel

/**
 * 把 ChatGPT(Valdi) 的原色按色相/明度重映射到 M3 语义槽。
 * Android 12+ 直接取系统 dynamic color 的 accent，没取到就退回 M3 基线紫 #6750A4。
 */
object Md3Palette {

    private const val FALLBACK_ACCENT = 0xFF6750A4.toInt()
    private var accent = FALLBACK_ACCENT
    private var initialized = false

    fun init(ctx: Context) {
        if (initialized) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val id = ctx.resources.getIdentifier("system_accent1_200", "color", "android")
            if (id != 0) {
                val c = try {
                    ctx.getColor(id)
                } catch (t: Throwable) {
                    0
                }
                if (Color.alpha(c) != 0) accent = c
            }
        }
        initialized = true
    }

    fun isDark(ctx: Context): Boolean =
        ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES

    private fun accentHue(ctx: Context): Float {
        val hsv = FloatArray(3)
        Color.colorToHSV(accent, hsv)
        return hsv[0]
    }

    private fun accentSat(ctx: Context): Float {
        val hsv = FloatArray(3)
        Color.colorToHSV(accent, hsv)
        return hsv[1]
    }

    /** 背景：按原色亮度分 4 档，落到 M3 surfaceContainer* 的 tone。 */
    fun surface(ctx: Context, orig: Int): Int {
        val alpha = Color.alpha(orig)
        val hsv = FloatArray(3)
        Color.colorToHSV(orig, hsv)
        val dark = isDark(ctx)
        val level = when {
            hsv[2] >= 0.88f -> 0
            hsv[2] >= 0.60f -> 1
            hsv[2] >= 0.34f -> 2
            else -> 3
        }
        val tone = if (dark) {
            when (level) { 0 -> 0.055f; 1 -> 0.09f; 2 -> 0.13f; else -> 0.17f }
        } else {
            when (level) { 0 -> 0.997f; 1 -> 0.965f; 2 -> 0.93f; else -> 0.89f }
        }
        val sat = if (dark) 0.05f else 0.035f
        return Color.HSVToColor(alpha, floatArrayOf(accentHue(ctx), sat, tone))
    }

    /** 前景（文字/图标）：强调色走 primary，其余按原色亮度走 onSurface / onSurfaceVariant。 */
    fun content(ctx: Context, orig: Int): Int {
        val alpha = Color.alpha(orig)
        val dark = isDark(ctx)
        val hsv = FloatArray(3)
        Color.colorToHSV(orig, hsv)
        val ah = accentHue(ctx)
        val dh = minOf(Math.abs(hsv[0] - ah), 360f - Math.abs(hsv[0] - ah))
        if (hsv[1] > 0.35f && dh < 25f) {
            val tone = if (dark) 0.82f else 0.42f
            return Color.HSVToColor(alpha, floatArrayOf(ah, maxOf(0.55f, accentSat(ctx)), tone))
        }
        val v = if (dark) {
            if (hsv[2] > 0.5f) 0.92f else 0.62f
        } else {
            if (hsv[2] < 0.5f) 0.13f else 0.38f
        }
        return Color.HSVToColor(alpha, floatArrayOf(ah, 0.06f, v))
    }

    /** 文字状态色同步映射，避免 disabled 态沿用原色。 */
    fun contentStateList(ctx: Context, cs: ColorStateList): ColorStateList {
        val states = arrayOf(
            intArrayOf(android.R.attr.state_enabled),
            intArrayOf(-android.R.attr.state_enabled, android.R.attr.state_enabled)
        )
        val base = content(ctx, cs.defaultColor)
        val disabled = Color.HSVToColor(
            Color.alpha(base) * 38 / 100,
            FloatArray(3).also { Color.colorToHSV(base, it) }
        )
        return ColorStateList(states, intArrayOf(base, disabled))
    }

    fun windowBackground(ctx: Context): Int =
        surface(ctx, if (isDark(ctx)) 0xFF121212.toInt() else 0xFFFFFFFF.toInt())

    fun ripple(ctx: Context): Int = if (isDark(ctx)) 0x33FFFFFF else 0x1F000000

    fun dp(ctx: Context, v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics)

    fun shape(ctx: Context, color: Int, radiusPx: Float): MaterialShapeDrawable =
        MaterialShapeDrawable(
            ShapeAppearanceModel.builder()
                .setAllCorners(CornerFamily.ROUNDED, radiusPx)
                .build()
        ).apply {
            fillColor = ColorStateList.valueOf(color)
            elevation = dp(ctx, 1.5f)
        }

    fun shapeWithRipple(ctx: Context, color: Int, radiusPx: Float): Drawable {
        val base = shape(ctx, color, radiusPx)
        val mask = shape(ctx, Color.WHITE, radiusPx).apply { elevation = 0f }
        return android.graphics.drawable.RippleDrawable(
            ColorStateList.valueOf(ripple(ctx)), base, mask
        )
    }
}
