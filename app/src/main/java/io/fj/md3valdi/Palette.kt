package io.fj.md3valdi

import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color

/**
 * Material Design 3 运行时调色板。
 *
 * 从系统动态取色（Android 12+ 的 system_accent1_*）生成 MD3 语义色阶，
 * 再把 ChatGPT(Valdi) 原本的颜色按"角色"映射到对应色阶：
 *  - 背景/容器 -> surface 阶梯
 *  - 文本      -> onSurface / onSurfaceVariant / primary
 *  - 描边      -> outline
 *
 * 映射必须幂等：映射结果再次映射要得到自身，否则界面层级会被反复漂移。
 */
object Palette {

    private const val FALLBACK = 0xFF6750A4.toInt()

    const val PRIMARY = 0
    const val SURFACE = 1
    const val TEXT = 2
    const val STROKE = 3

    @Volatile var accent: Int = FALLBACK
        private set
    @Volatile var dark: Boolean = false
        private set
    @Volatile var hue: Float = 265f
        private set
    @Volatile var sat: Float = 0.47f
        private set
    @Volatile var ready: Boolean = false
        private set

    // MD3 tokens
    var primary = FALLBACK; private set
    var onPrimary = 0xFFFFFFFF.toInt(); private set
    var primaryContainer = 0xFFEADDFF.toInt(); private set
    var onPrimaryContainer = 0xFF21005D.toInt(); private set
    var secondary = 0xFF625B71.toInt(); private set
    var tertiary = 0xFF7D5260.toInt(); private set
    var surface = 0xFFFFFBFE.toInt(); private set
    var onSurface = 0xFF1C1B1F.toInt(); private set
    var onSurfaceVariant = 0xFF49454F.toInt(); private set
    var surfaceVariant = 0xFFE7E0EC.toInt(); private set
    var outline = 0xFF79747E.toInt(); private set
    var surfaceLowest = 0xFFFFFFFF.toInt(); private set
    var surfaceLow = 0xFFF7F2FA.toInt(); private set
    var surfaceContainer = 0xFFF3EDF7.toInt(); private set
    var surfaceHigh = 0xFFECE6F0.toInt(); private set
    var surfaceHighest = 0xFFE6E0E9.toInt(); private set

    private val seen = HashMap<Int, Int>(256)

    @Synchronized
    fun refresh(res: Resources?) {
        val r = res ?: Resources.getSystem()
        val cfg = r.configuration
        dark = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        accent = readAccent(r)
        val hsv = FloatArray(3)
        Color.colorToHSV(accent, hsv)
        hue = hsv[0]
        sat = hsv[1].coerceIn(0.18f, 0.85f)
        build()
        seen.clear()
        ready = true
    }

    private fun readAccent(r: Resources): Int {
        if (!dark) {
            for (name in arrayOf("system_accent1_200", "system_accent1_300", "system_accent1_100", "system_accent1_500")) {
                val c = colorRes(r, name) ?: continue
                if (Color.alpha(c) != 0) return c
            }
        } else {
            for (name in arrayOf("system_accent1_300", "system_accent1_200", "system_accent1_400", "system_accent1_100")) {
                val c = colorRes(r, name) ?: continue
                if (Color.alpha(c) != 0) return c
            }
        }
        return FALLBACK
    }

    private fun colorRes(r: Resources, name: String): Int? {
        return try {
            val id = r.getIdentifier(name, "color", "android")
            if (id == 0) null else r.getColor(id, null)
        } catch (t: Throwable) {
            null
        }
    }

    private fun tone(h: Float, s: Float, v: Float): Int =
        Color.HSVToColor(floatArrayOf(norm(h), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f)))

    private fun norm(h: Float): Float {
        var x = h % 360f
        if (x < 0f) x += 360f
        return x
    }

    private fun build() {
        if (!dark) {
            primary = accent
            onPrimary = 0xFFFFFFFF.toInt()
            primaryContainer = tone(hue, sat * 0.35f, 0.92f)
            onPrimaryContainer = tone(hue, sat * 0.70f, 0.16f)
            secondary = tone(hue, sat * 0.28f, 0.40f)
            tertiary = tone(hue + 60f, sat * 0.40f, 0.40f)
            surface = tone(hue, 0.02f, 0.995f)
            onSurface = tone(hue, 0.05f, 0.10f)
            onSurfaceVariant = tone(hue, 0.06f, 0.32f)
            surfaceVariant = tone(hue, 0.05f, 0.90f)
            outline = tone(hue, 0.05f, 0.50f)
            surfaceLowest = tone(hue, 0.015f, 0.998f)
            surfaceLow = tone(hue, 0.035f, 0.975f)
            surfaceContainer = tone(hue, 0.045f, 0.955f)
            surfaceHigh = tone(hue, 0.055f, 0.935f)
            surfaceHighest = tone(hue, 0.065f, 0.915f)
        } else {
            primary = tone(hue, sat * 0.55f, 0.80f)
            onPrimary = tone(hue, sat * 0.75f, 0.20f)
            primaryContainer = tone(hue, sat * 0.60f, 0.32f)
            onPrimaryContainer = tone(hue, sat * 0.35f, 0.92f)
            secondary = tone(hue, sat * 0.20f, 0.80f)
            tertiary = tone(hue + 60f, sat * 0.35f, 0.80f)
            surface = tone(hue, 0.06f, 0.105f)
            onSurface = tone(hue, 0.04f, 0.92f)
            onSurfaceVariant = tone(hue, 0.05f, 0.78f)
            surfaceVariant = tone(hue, 0.06f, 0.30f)
            outline = tone(hue, 0.06f, 0.60f)
            surfaceLowest = tone(hue, 0.09f, 0.055f)
            surfaceLow = tone(hue, 0.07f, 0.115f)
            surfaceContainer = tone(hue, 0.07f, 0.135f)
            surfaceHigh = tone(hue, 0.07f, 0.165f)
            surfaceHighest = tone(hue, 0.07f, 0.205f)
        }
    }

    /** 背景/容器：中性灰阶按亮度分档到 surface 阶梯，彩色背景保持不变。 */
    fun mapSurface(argb: Int): Int = cached(argb, SURFACE)

    /** 文本：深色文字 -> onSurface，中灰 -> onSurfaceVariant，强调色 -> primary。 */
    fun mapText(argb: Int): Int = cached(argb, TEXT)

    /** 描边：中性 -> outline，彩色 -> primary。 */
    fun mapStroke(argb: Int): Int = cached(argb, STROKE)

    /**
     * 绘制层映射：ChatGPT 的界面由 Valdi 在单个 View 上用 Canvas 绘制，
     * 没有原生子 View，所以只能从 Paint 入口改色。
     * 保持原亮度、把色相统一到 accent、压低中性色饱和度 —— 对比度不变，整体染上 MD3 主色。
     */
    fun mapPaint(argb: Int): Int {
        val a = argb ushr 24
        if (a == 0) return argb
        return try {
            val hsv = FloatArray(3)
            Color.colorToHSV(argb, hsv)
            val v = hsv[2]
            val s = hsv[1]
            // 红色留给错误/警示语义，不被主题色覆盖
            if (s > 0.30f && (hsv[0] < 20f || hsv[0] > 345f)) return argb
            val ns = if (s < 0.15f) (if (dark) 0.06f else 0.035f) else s.coerceAtMost(0.75f)
            pack(a, Color.HSVToColor(floatArrayOf(hue, ns, v)))
        } catch (t: Throwable) {
            argb
        }
    }

    private fun cached(argb: Int, role: Int): Int {
        val key = argb xor (role shl 26)
        seen[key]?.let { return it }
        val out = compute(argb, role)
        if (seen.size > 4096) seen.clear()
        seen[key] = out
        return out
    }

    private fun compute(argb: Int, role: Int): Int {
        val a = argb ushr 24
        if (a == 0) return argb
        return try {
            when (role) {
                TEXT -> mapTextInternal(argb, a)
                STROKE -> mapStrokeInternal(argb, a)
                else -> mapSurfaceInternal(argb, a)
            }
        } catch (t: Throwable) {
            argb
        }
    }

    private fun pack(alpha: Int, rgb: Int): Int = (rgb and 0x00FFFFFF) or (alpha shl 24)

    private fun mapSurfaceInternal(argb: Int, a: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(argb, hsv)
        val v = hsv[2]
        val s = hsv[1]
        if (s >= 0.20f) {
            // 彩色元素（按钮、强调块、标签）：深色 -> primary，浅色 -> primaryContainer。
            // 红色保留给错误态。
            if (hsv[0] < 20f || hsv[0] > 345f) return argb
            return pack(a, if (v < 0.55f) primary else primaryContainer)
        }
        val out = if (!dark) {
            when {
                v >= 0.99f -> surfaceLowest
                v >= 0.965f -> surfaceLow
                v >= 0.945f -> surfaceContainer
                v >= 0.925f -> surfaceHigh
                v >= 0.905f -> surfaceHighest
                v < 0.35f -> argb
                else -> surfaceVariant
            }
        } else {
            when {
                v <= 0.085f -> surfaceLowest
                v <= 0.125f -> surfaceLow
                v <= 0.15f -> surfaceContainer
                v <= 0.185f -> surfaceHigh
                v <= 0.25f -> surfaceHighest
                v > 0.75f -> argb
                else -> argb
            }
        }
        return pack(a, out)
    }

    private fun mapTextInternal(argb: Int, a: Int): Int {
        if (a < 0x20) return argb
        val hsv = FloatArray(3)
        Color.colorToHSV(argb, hsv)
        val v = hsv[2]
        val s = hsv[1]
        if (s >= 0.22f) {
            // 彩色文字（链接、强调）：统一到 primary，红色（错误）保留
            if (hsv[0] < 20f || hsv[0] > 345f) return argb
            return pack(a, if (dark && v > 0.65f) primary else primary)
        }
        val out = if (!dark) {
            when {
                v <= 0.28f -> onSurface
                v <= 0.62f -> onSurfaceVariant
                else -> argb
            }
        } else {
            when {
                v >= 0.82f -> onSurface
                v >= 0.45f -> onSurfaceVariant
                else -> argb
            }
        }
        return pack(a, out)
    }

    private fun mapStrokeInternal(argb: Int, a: Int): Int {
        if (a < 0x10) return argb
        val hsv = FloatArray(3)
        Color.colorToHSV(argb, hsv)
        if (hsv[1] >= 0.22f) return pack(a, primary)
        return pack(a, outline)
    }

    fun describe(): String =
        "accent=#${Integer.toHexString(accent)} hue=${hue.toInt()} sat=${(sat * 100).toInt()} " +
            "dark=$dark surface=#${Integer.toHexString(surface)} primary=#${Integer.toHexString(primary)}"
}
