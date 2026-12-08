package io.fj.md3valdi

import android.app.Activity
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * MD3 视图重绘层。
 *
 * 不走 Valdi 内部：直接拿到 DecorView 遍历整棵原生 View 树，
 * 对每个组件重设背景色、圆角、文字色，并在首屏做入场动效。
 * 只要界面是原生 View 组成，这条路就绕过了所有混淆问题。
 */
class ViewDeck(private val activity: Activity) {

    private val done = WeakHashMap<View, Boolean>(256)
    private val fieldCache = ConcurrentHashMap<Class<*>, Array<Field>>()
    private var lastScan = 0L
    private var entrancePlayed = false

    @Volatile var restyled = 0
        private set
    @Volatile var touchedDrawables = 0
        private set

    fun start() {
        val decor = try {
            activity.window?.decorView
        } catch (t: Throwable) {
            null
        } ?: return

        decor.viewTreeObserver.addOnGlobalLayoutListener {
            val now = System.currentTimeMillis()
            if (now - lastScan < 90L) return@addOnGlobalLayoutListener
            lastScan = now
            try {
                scan(decor)
                playEntrance(decor)
            } catch (t: Throwable) {
                // 单次扫描失败不能影响界面
            }
        }
    }

    private fun scan(v: View) {
        if (!done.containsKey(v)) {
            done[v] = true
            try {
                restyle(v)
            } catch (t: Throwable) {
            }
        }
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                val c = try {
                    v.getChildAt(i)
                } catch (t: Throwable) {
                    null
                } ?: continue
                scan(c)
            }
        }
    }

    private fun restyle(v: View) {
        if (v is TextView) {
            val mapped = Palette.mapText(v.currentTextColor)
            if (mapped != v.currentTextColor) v.setTextColor(mapped)
        }
        val bg = v.background ?: return
        if (restyleDrawable(bg) && bg is GradientDrawable) {
            // 统一 MD3 形状：中等圆角。原本是直角的卡片/按钮会明显变圆。
            val r = dp(16f)
            bg.mutate()
            bg.cornerRadius = r
        }
        restyled++
    }

    private fun restyleDrawable(bg: Drawable): Boolean {
        if (bg is GradientDrawable) {
            val cs = try {
                bg.color
            } catch (t: Throwable) {
                null
            }
            if (cs != null) {
                val src = cs.defaultColor
                val mapped = Palette.mapSurface(src)
                if (mapped != src) {
                    bg.setColor(mapped)
                    touchedDrawables++
                }
            }
            return true
        }
        return restyleByFields(bg)
    }

    /** Valdi 自绘的色块 drawable：类名混淆，按"有 Paint 字段 + 有 int 色值字段"识别。 */
    private fun restyleByFields(bg: Drawable): Boolean {
        val cls = bg.javaClass
        val name = cls.name
        if (name.startsWith("android.") || name.startsWith("androidx.")) return false
        val fields = fieldCache[cls] ?: detect(cls).also { fieldCache[cls] = it }
        if (fields.isEmpty()) return false
        var hit = false
        for (f in fields) {
            try {
                val v = f.getInt(bg)
                if (v <= 0xFFFF) continue
                if ((v ushr 24) == 0) continue
                val mapped = Palette.mapSurface(v)
                if (mapped != v) {
                    f.setInt(bg, mapped)
                    hit = true
                }
            } catch (t: Throwable) {
            }
        }
        if (hit) touchedDrawables++
        return hit
    }

    private fun detect(cls: Class<*>): Array<Field> {
        val ints = ArrayList<Field>(6)
        var hasPaint = false
        var c: Class<*>? = cls
        var depth = 0
        while (c != null && c != Object::class.java && depth < 5) {
            for (f in c.declaredFields) {
                if (Modifier.isStatic(f.modifiers)) continue
                if (f.type == Int::class.javaPrimitiveType) {
                    try {
                        f.isAccessible = true
                        ints.add(f)
                    } catch (t: Throwable) {
                    }
                } else if (Paint::class.java.isAssignableFrom(f.type)) {
                    hasPaint = true
                }
            }
            c = c.superclass
            depth++
        }
        return if (hasPaint && ints.isNotEmpty()) ints.toTypedArray() else emptyArray()
    }

    /** 首屏入场动效：内容区直接子视图淡入 + 轻微上移。只播一次。 */
    private fun playEntrance(decor: View) {
        if (entrancePlayed) return
        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        if (content.childCount == 0) return
        entrancePlayed = true
        for (i in 0 until content.childCount) {
            val c = content.getChildAt(i) ?: continue
            c.alpha = 0f
            c.translationY = dp(10f)
            c.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(260L)
                .setStartDelay((i * 40).toLong())
                .start()
        }
    }

    private fun dp(v: Float): Float =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            v,
            activity.resources.displayMetrics
        )
}
