package io.fj.md3valdi

import android.content.res.Resources
import android.graphics.Color

/**
 * ChatGPT 的主题对象把颜色存成 Compose Color（inline value class，实参是 long，
 * ARGB 打包在高 32 位，低 32 位是色彩空间 id，sRGB 时为 0）。
 */
object Md3Palette {
    private const val FALLBACK = 0xFF6750A4.toInt()

    @Volatile var accent: Int = FALLBACK
        private set
    @Volatile var hue: Float = 265f
        private set
    @Volatile var sat: Float = 0.45f
        private set
    @Volatile var dark: Boolean = false
        private set

    fun init() {
        accent = readAccent()
        val hsv = FloatArray(3)
        Color.colorToHSV(accent, hsv)
        hue = hsv[0]
        sat = hsv[1]
        dark = (Resources.getSystem().configuration.uiMode and 0x30) == 0x20
    }

    private fun readAccent(): Int {
        val res = Resources.getSystem()
        for (name in arrayOf(
            "system_accent1_200",
            "system_accent1_300",
            "system_accent1_100",
            "system_accent1_500"
        )) {
            val id = res.getIdentifier(name, "color", "android")
            if (id == 0) continue
            val c = try {
                res.getColor(id, null)
            } catch (t: Throwable) {
                continue
            }
            if ((c ushr 24) != 0) return c
        }
        return FALLBACK
    }

    /** 灰阶只加色调，彩色整体迁到取色 hue；红色保留给错误态。映射幂等。 */
    fun map(argb: Int): Int {
        val a = argb ushr 24
        if (a == 0) return argb
        val hsv = FloatArray(3)
        Color.colorToHSV(argb, hsv)
        var h = hsv[0]
        var s = hsv[1]
        val v = hsv[2]
        if (s < 0.12f) {
            h = hue
            s = if (dark) 0.10f else 0.06f
        } else {
            if (h < 20f || h > 340f) return argb
            h = hue
            if (s < 0.35f) s = 0.35f
        }
        return Color.HSVToColor(a, floatArrayOf(h, s, v))
    }

    fun debug(): String =
        "accent=#${Integer.toHexString(accent)} hue=${hue.toInt()} sat=${(sat * 100).toInt()} dark=$dark"
}
