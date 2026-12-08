package io.fj.md3valdi

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import android.widget.Toast
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "MD3Valdi"
private const val TARGET = "com.openai.chatgpt"

/**
 * ChatGPT 的界面由 Valdi 引擎渲染（assets 里 140 个 .valdimodule），
 * 颜色最终落到这些原生出口：
 *   - ShapeView.setFillColor / setStrokeColor      （shape 色块、气泡、卡片）
 *   - TextView.setTextColor                         （全部文本，Valdi 的 rbc1 TextViewHelper 走这里）
 *   - View 的 background（Valdi 自绘 GradientDrawable，每帧用 Paint 画）
 *
 * 所以不去猜混淆后的类名，直接在这些稳定的出口上做 MD3 语义映射。
 */
class MainHook : IXposedHookLoadPackage {

    private val drawableFields = ConcurrentHashMap<Class<*>, Array<Field>>()
    private val paintCache = ConcurrentHashMap<Int, Int>(1024)
    private val radiusPx: Float = 16f * android.content.res.Resources.getSystem().displayMetrics.density
    private var toasted = false
    @Volatile private var textHits = 0
    @Volatile private var shapeHits = 0
    @Volatile private var paintHits = 0
    @Volatile private var canvasHits = 0
    @Volatile private var drawHits = 0
    @Volatile private var drawCalls = 0
    @Volatile private var shaderHits = 0
    @Volatile private var rectHits = 0
    @Volatile private var pathHits = 0
    @Volatile private var fillHits = 0
    @Volatile private var textPaintHits = 0

    override fun handleLoadPackage(lp: XC_LoadPackage.LoadPackageParam) {
        if (lp.packageName != TARGET) return
        try {
            Palette.refresh(null)
            XposedBridge.log("$TAG: init ${Palette.describe()}")
            hookText()
            hookShapeView(lp.classLoader)
            hookBackground()
            hookPaint()
            hookDrawStats()
            hookCanvas()
            hookActivity()
            installSelfCheck()
        } catch (t: Throwable) {
            XposedBridge.log(t)
        }
    }

    /** 未收到任何活动时，主线程延迟自检，把加载状态明确吐出来。 */
    private fun installSelfCheck() {
        Handler(Looper.getMainLooper()).postDelayed({
            XposedBridge.log("$TAG: selfcheck text=$textHits shape=$shapeHits draw=$drawHits/$drawCalls")
        }, 20000)
    }

    /**
     * 真正的兜底入口：Valdi 在单个 View 上用 Canvas 绘制整个界面，
     * 所有颜色最终都经过 Paint.setColor。这里按亮度保真、色相统一的方式重算。
     */
    private fun hookPaint() {
        XposedBridge.hookAllMethods(Paint::class.java, "setColor", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val arg = param.args[0] as? Int ?: return
                val cached = paintCache[arg]
                val mapped = if (cached != null) cached else {
                    val m = Palette.mapPaint(arg)
                    if (paintCache.size > 8192) paintCache.clear()
                    paintCache[arg] = m
                    m
                }
                if (mapped != arg) {
                    param.args[0] = mapped
                    paintHits++
                }
            }
        })
        // 递变/位图着色：颜色不走 setColor，只能挂 ColorFilter 兜一层
        XposedBridge.hookAllMethods(Paint::class.java, "setShader", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                shaderHits++
            }
        })
    }

    /** 统计各种绘制出口，定位 Valdi 到底用什么方式上色。 */
    private fun hookDrawStats() {
        val c = Canvas::class.java
        XposedBridge.hookAllMethods(c, "drawRect", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                rectHits++
            }
        })
        XposedBridge.hookAllMethods(c, "drawPath", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                pathHits++
            }
        })
        XposedBridge.hookAllMethods(c, "drawColor", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val arg = param.args[0] as? Int ?: return
                val mapped = Palette.mapPaint(arg)
                if (mapped != arg) {
                    param.args[0] = mapped
                    fillHits++
                }
            }
        })
        XposedBridge.hookAllMethods(c, "drawText", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                textPaintHits++
            }
        })
    }

    /** 圆角矩形统一到 MD3 形状规则：按元素最小边选 8 / 12 / 16 dp。Valdi 画卡片、按钮、输入框都走这里。 */
    private fun hookCanvas() {
        XposedBridge.hookAllMethods(Canvas::class.java, "drawRoundRect", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    val args = param.args
                    if (args.size == 4) {
                        val rect = args[0] as? android.graphics.RectF ?: return
                        val r = md3Radius(rect.width(), rect.height())
                        args[1] = r
                        args[2] = r
                        canvasHits++
                    } else if (args.size == 7) {
                        val l = args[0] as? Float ?: return
                        val t = args[1] as? Float ?: return
                        val rt = args[2] as? Float ?: return
                        val b = args[3] as? Float ?: return
                        val r = md3Radius(Math.abs(rt - l), Math.abs(b - t))
                        args[4] = r
                        args[5] = r
                        canvasHits++
                    }
                } catch (t: Throwable) {
                }
            }
        })
    }

    /** MD3 形状比例：小控件 8dp、中等 12dp、大容器 16dp。 */
    private fun md3Radius(w: Float, h: Float): Float {
        val min = if (w < h) w else h
        val dp = radiusPx / 16f
        return when {
            min < 40f * dp -> 8f * dp
            min < 120f * dp -> 12f * dp
            else -> 16f * dp
        }
    }

    /** 文本颜色：Valdi 的 TextViewHelper 直接调用 TextView.setTextColor(int)。 */
    private fun hookText() {
        XposedBridge.hookAllMethods(
            TextView::class.java,
            "setTextColor",
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val arg = param.args.firstOrNull() ?: return
                    if (arg is Int) {
                        param.args[0] = Palette.mapText(arg)
                        textHits++
                    }
                }
            }
        )
        XposedBridge.hookAllMethods(
            TextView::class.java,
            "setHintTextColor",
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val arg = param.args.firstOrNull() ?: return
                    if (arg is Int) param.args[0] = Palette.mapText(arg)
                }
            }
        )
    }

    /** Valdi 的 shape 元素：圆角矩形、气泡、按钮底板等。 */
    private fun hookShapeView(cl: ClassLoader) {
        val cls = try {
            Class.forName("com.snap.valdi.views.ShapeView", false, cl)
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: ShapeView not found")
            return
        }
        XposedBridge.hookAllMethods(cls, "setFillColor", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val arg = param.args.firstOrNull() as? Int ?: return
                param.args[0] = Palette.mapSurface(arg)
                shapeHits++
            }
        })
        XposedBridge.hookAllMethods(cls, "setStrokeColor", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val arg = param.args.firstOrNull() as? Int ?: return
                param.args[0] = Palette.mapStroke(arg)
                shapeHits++
            }
        })
    }

    /** 原生 View 背景色 + Valdi 自绘背景 drawable。 */
    private fun hookBackground() {
        XposedBridge.hookAllMethods(View::class.java, "setBackgroundColor", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val arg = param.args.firstOrNull() as? Int ?: return
                param.args[0] = Palette.mapSurface(arg)
            }
        })

        // Valdi 的背景色写在自绘 Drawable 的 int 字段里，每帧用 Paint 重画，
        // 所以在 View.draw 前把它改掉。类判定结果缓存，命中后只做几次反射 setInt。
        XposedBridge.hookAllMethods(View::class.java, "draw", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val v = param.thisObject as? View ?: return
                drawCalls++
                val bg = try {
                    v.background
                } catch (t: Throwable) {
                    null
                } ?: return
                recolorDrawable(bg)
            }
        })
    }

    private fun recolorDrawable(bg: Drawable) {
        val fields = valdiColorFields(bg.javaClass) ?: return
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
                // 单个字段失败不影响其它字段
            }
        }
        if (hit) drawHits++
    }

    /**
     * 判定"Valdi 自绘色块 drawable"：类里有 Paint 字段且持有 int 字段。
     * 返回可改写的 int 字段；不匹配返回 null（缓存空数组表示不匹配）。
     */
    private fun valdiColorFields(cls: Class<*>): Array<Field>? {
        drawableFields[cls]?.let { return if (it.isEmpty()) null else it }
        if (isFrameworkClass(cls)) {
            drawableFields[cls] = emptyArray()
            return null
        }
        val ints = ArrayList<Field>(8)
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
        val result = if (hasPaint && ints.isNotEmpty()) ints.toTypedArray() else emptyArray()
        drawableFields[cls] = result
        return if (result.isEmpty()) null else result
    }

    private fun isFrameworkClass(cls: Class<*>): Boolean {
        val n = cls.name
        return n.startsWith("android.") || n.startsWith("androidx.") ||
            n.startsWith("java.") || n.startsWith("kotlin.")
    }

    /** 系统栏配色与深色图标。状态栏强制用 primary，是模块是否生效最直观的标记。 */
    private fun hookActivity() {
        XposedBridge.hookAllMethods(Activity::class.java, "onResume", object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val a = param.thisObject as? Activity ?: return
                try {
                    Palette.refresh(a.resources)
                    val w = a.window
                    if (w != null) {
                        w.statusBarColor = Palette.primary
                        if (Build.VERSION.SDK_INT >= 26) w.navigationBarColor = Palette.surface
                        val light = !Palette.dark
                        if (Build.VERSION.SDK_INT >= 30) {
                            w.insetsController?.setSystemBarsAppearance(
                                if (light) 8 or 16 else 0,
                                8 or 16
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            a.window.decorView.systemUiVisibility =
                                if (light) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR else 0
                        }
                    }
                    toastOnce(a)
                } catch (t: Throwable) {
                    XposedBridge.log(t)
                }
            }
        })
    }

    private fun toastOnce(a: Activity) {
        if (toasted) return
        toasted = true
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                Toast.makeText(
                    a,
                    "改色$paintHits 填充$fillHits 矩形$rectHits 路径$pathHits 文字$textPaintHits 渐变$shaderHits",
                    Toast.LENGTH_LONG
                ).show()
            } catch (t: Throwable) {
            }
        }, 4000)
    }
}
