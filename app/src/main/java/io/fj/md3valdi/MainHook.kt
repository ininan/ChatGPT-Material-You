package io.fj.md3valdi

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.Log
import android.view.View
import android.view.WindowInsetsController
import android.widget.TextView
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

private const val TAG = "MD3Valdi"
private const val TARGET = "com.openai.chatgpt"

/** true：把 Valdi 组件实例换成 M3 子类（重绘级）；false：只做样式属性改写。 */
private const val COMPONENT_OVERRIDE = true

class MainHook : IXposedHookLoadPackage {

    override fun handleLoadPackage(lp: XC_LoadPackage.LoadPackageParam) {
        if (lp.packageName != TARGET) return
        Log.i(TAG, "inject ${lp.packageName}/${lp.processName}")
        try {
            hookAppContext(lp.classLoader)
            if (COMPONENT_OVERRIDE) ComponentOverride.install(lp)
            hookViewRef(lp.classLoader)
            hookViewSetters()
            hookTextSetters()
            hookActivity()
        } catch (t: Throwable) {
            XposedBridge.log(t)
        }
    }

    private fun hookAppContext(cl: ClassLoader) {
        val appCls = XposedHelpers.findClassIfExists("com.openai.chatgpt.app.MainApplication", cl) ?: return
        XposedHelpers.findAndHookMethod(appCls, "onCreate", object : XC_MethodHook() {
            override fun afterHookedMethod(p: MethodHookParam) {
                (p.thisObject as? Context)?.let { Md3Palette.init(it) }
            }
        })
    }

    /**
     * Valdi 每个 View 都会走 ViewRef(View, boolean, support) 构造，
     * 这是唯一能拿到"全部 UI 节点"的稳定入口，且类名未被混淆。
     */
    private fun hookViewRef(cl: ClassLoader) {
        val refCls = XposedHelpers.findClassIfExists("com.snap.valdi.ViewRef", cl) ?: run {
            XposedBridge.log("$TAG: ViewRef not found")
            return
        }
        XposedBridge.hookAllConstructors(refCls, object : XC_MethodHook() {
            override fun beforeHookedMethod(p: MethodHookParam) {
                val v = p.args.getOrNull(0) as? View ?: return
                if (shouldSkip(v)) return
                decorate(v)
            }
        })
    }

    private fun decorate(v: View) {
        if (XposedHelpers.getAdditionalInstanceField(v, "md3") != null) return
        XposedHelpers.setAdditionalInstanceField(v, "md3", java.lang.Boolean.TRUE)
        val ctx = v.context ?: return
        Md3Palette.init(ctx)
        if (v is TextView) {
            if (v.typeface == null) v.typeface = Typeface.SANS_SERIF
            v.includeFontPadding = false
            val sp = v.textSize / ctx.resources.displayMetrics.scaledDensity
            v.letterSpacing = if (sp >= 20f) -0.01f else 0.01f
        }
        if (v.isClickable) applyRipple(v)
    }

    private fun applyRipple(v: View) {
        if (XposedHelpers.getAdditionalInstanceField(v, "md3ripple") != null) return
        val ctx = v.context ?: return
        XposedHelpers.setAdditionalInstanceField(v, "md3ripple", java.lang.Boolean.TRUE)
        val radius = Md3Palette.dp(ctx, 12f)
        v.background = Md3Palette.shapeWithRipple(ctx, Color.TRANSPARENT, radius)
    }

    private fun hookViewSetters() {
        XposedBridge.hookAllMethods(View::class.java, "setBackgroundColor", object : XC_MethodHook() {
            override fun beforeHookedMethod(p: MethodHookParam) {
                val c = p.args.getOrNull(0) as? Int ?: return
                if (Color.alpha(c) == 0) return
                val v = p.thisObject as? View ?: return
                if (shouldSkip(v)) return
                p.args[0] = Md3Palette.surface(v.context, c)
            }
        })

        XposedBridge.hookAllMethods(View::class.java, "setBackground", object : XC_MethodHook() {
            override fun beforeHookedMethod(p: MethodHookParam) {
                val v = p.thisObject as? View ?: return
                if (shouldSkip(v)) return
                val ctx = v.context ?: return
                val d = p.args.getOrNull(0) as? Drawable ?: return
                val color = drawableColor(d) ?: return
                if (Color.alpha(color) == 0) return
                var radius = (d as? GradientDrawable)?.let { cornerOf(it) } ?: -1f
                if (radius <= 0f) radius = Md3Palette.dp(ctx, 12f)
                p.args[0] = Md3Palette.shape(ctx, Md3Palette.surface(ctx, color), radius)
            }
        })

        XposedBridge.hookAllMethods(View::class.java, "setClickable", object : XC_MethodHook() {
            override fun afterHookedMethod(p: MethodHookParam) {
                val v = p.thisObject as? View ?: return
                if (p.args.getOrNull(0) as? Boolean == true) applyRipple(v)
            }
        })
    }

    private fun hookTextSetters() {
        XposedBridge.hookAllMethods(TextView::class.java, "setTextColor", object : XC_MethodHook() {
            override fun beforeHookedMethod(p: MethodHookParam) {
                val c = p.args.getOrNull(0) as? Int ?: return
                if (Color.alpha(c) == 0) return
                val v = p.thisObject as? TextView ?: return
                p.args[0] = Md3Palette.content(v.context, c)
            }
        })
    }

    private fun hookActivity() {
        XposedBridge.hookAllMethods(Activity::class.java, "onCreate", object : XC_MethodHook() {
            override fun afterHookedMethod(p: MethodHookParam) {
                val a = p.thisObject as? Activity ?: return
                val w = a.window ?: return
                try {
                    val ctx: Context = a
                    val dark = Md3Palette.isDark(ctx)
                    val bg = Md3Palette.windowBackground(ctx)
                    w.decorView.setBackgroundColor(bg)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        w.setStatusBarColor(Color.TRANSPARENT)
                        w.setNavigationBarColor(Color.TRANSPARENT)
                        w.isNavigationBarContrastEnforced = false
                        val ic = w.insetsController ?: return
                        val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                        ic.setSystemBarsAppearance(if (dark) 0 else mask, mask)
                    } else {
                        @Suppress("DEPRECATION")
                        w.statusBarColor = bg
                        @Suppress("DEPRECATION")
                        w.navigationBarColor = bg
                        @Suppress("DEPRECATION")
                        var flags = w.decorView.systemUiVisibility
                        val mask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                        flags = if (dark) flags and mask.inv() else flags or mask
                        @Suppress("DEPRECATION")
                        w.decorView.systemUiVisibility = flags
                    }
                } catch (t: Throwable) {
                    XposedBridge.log(t)
                }
            }
        })
    }

    private fun shouldSkip(v: View): Boolean {
        val n = v.javaClass.name
        return n.startsWith("com.snap.valdi.views.ValdiRootView") ||
            n.startsWith("com.openai.valdi.compose.ComposeValdiRootView") ||
            n.startsWith("io.fj.md3valdi.")
    }

    private fun drawableColor(d: Drawable?): Int? = when (d) {
        null -> null
        is ColorDrawable -> d.color
        is GradientDrawable -> try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) d.color?.defaultColor else null
        } catch (t: Throwable) {
            null
        }
        else -> null
    }

    /** 反射读 GradientDrawable 的原始圆角，保住气泡/卡片的既有形状。 */
    private fun cornerOf(d: GradientDrawable): Float {
        return try {
            val f = GradientDrawable::class.java.getDeclaredField("mGradientState")
            f.isAccessible = true
            val st = f.get(d) ?: return -1f
            val rf = st.javaClass.getDeclaredField("mRadiusArray")
            rf.isAccessible = true
            val arr = rf.get(st) as? FloatArray
            if (arr != null && arr.isNotEmpty() && arr[0] > 0f) {
                arr[0]
            } else {
                val r2 = st.javaClass.getDeclaredField("mRadius")
                r2.isAccessible = true
                r2.getFloat(st)
            }
        } catch (t: Throwable) {
            -1f
        }
    }
}
