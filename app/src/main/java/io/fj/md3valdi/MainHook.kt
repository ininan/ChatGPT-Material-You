package io.fj.md3valdi

import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.widget.TextView
import android.widget.Toast
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

private const val TAG = "MD3Valdi"
private const val TARGET = "com.openai.chatgpt"

class MainHook : IXposedHookLoadPackage {

    private var shapeHit = 0
    private var bgHit = 0
    private var textHit = 0
    private var drawableHit = 0

    override fun handleLoadPackage(lp: XC_LoadPackage.LoadPackageParam) {
        if (lp.packageName != TARGET) return
        Log.i(TAG, "loaded ${lp.processName}")
        XposedBridge.log("$TAG: loaded ${lp.processName}")
        try {
            hookApplication()
            hookViewBackground()
            hookTextColor()
            hookShapeView(lp.classLoader)
            hookActivity()
        } catch (t: Throwable) {
            XposedBridge.log(t)
        }
    }

    private fun hookApplication() {
        XposedBridge.hookAllMethods(Application::class.java, "onCreate", object : XC_MethodHook() {
            override fun afterHookedMethod(p: MethodHookParam) {
                val ctx = p.thisObject as? Context ?: return
                Md3Palette.init(ctx)
                Log.i(TAG, "palette ready, ${Md3Palette.debugInfo(ctx)}")
                Handler(Looper.getMainLooper()).postDelayed({
                    try {
                        val msg = "MD3Valdi hit bg=$bgHit draw=$drawableHit shape=$shapeHit text=$textHit"
                        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                        Log.i(TAG, msg)
                    } catch (t: Throwable) {
                        XposedBridge.log(t)
                    }
                }, 8000)
            }
        })
    }

    /** 目标所有背景色都走 View.setBackgroundColor 或 ColorDrawable，两个口子一起接。 */
    private fun hookViewBackground() {
        XposedBridge.hookAllMethods(View::class.java, "setBackgroundColor", object : XC_MethodHook() {
            override fun beforeHookedMethod(p: MethodHookParam) {
                val c = p.args.getOrNull(0) as? Int ?: return
                if (Color.alpha(c) != 255) return
                val v = p.thisObject as? View ?: return
                bgHit++
                val m = Md3Palette.bg(v.context, c)
                if (m == c) return
                p.args[0] = m
                if (bgHit <= 5) {
                    Log.i(TAG, "bg ${Integer.toHexString(c)} -> ${Integer.toHexString(m)}")
                }
            }
        })

        XposedBridge.hookAllMethods(View::class.java, "setBackground", object : XC_MethodHook() {
            override fun beforeHookedMethod(p: MethodHookParam) {
                val v = p.thisObject as? View ?: return
                when (val d = p.args.getOrNull(0)) {
                    is ColorDrawable -> {
                        val c = d.color
                        if (Color.alpha(c) != 255) return
                        drawableHit++
                        val m = Md3Palette.bg(v.context, c)
                        if (m != c) d.color = m
                    }
                    is GradientDrawable -> {
                        val c = try {
                            d.color?.defaultColor ?: return
                        } catch (t: Throwable) {
                            return
                        }
                        if (Color.alpha(c) != 255) return
                        drawableHit++
                        val m = Md3Palette.bg(v.context, c)
                        if (m != c) {
                            try {
                                d.setColor(m)
                            } catch (t: Throwable) {
                                XposedBridge.log(t)
                            }
                        }
                    }
                }
            }
        })
    }

    private fun hookTextColor() {
        XposedBridge.hookAllMethods(TextView::class.java, "setTextColor", object : XC_MethodHook() {
            override fun beforeHookedMethod(p: MethodHookParam) {
                val c = p.args.getOrNull(0) as? Int ?: return
                if (Color.alpha(c) != 255) return
                val v = p.thisObject as? TextView ?: return
                textHit++
                val m = Md3Palette.fg(v.context, c)
                if (m != c) p.args[0] = m
            }
        })
    }

    /**
     * Valdi 的圆角块/气泡/头像背板全部由 ShapeView 用 fillPaint 自绘，
     * 不走 View 背景，只能从 onDraw 入口改填充色。
     */
    private fun hookShapeView(cl: ClassLoader) {
        val cls = XposedHelpers.findClassIfExists("com.snap.valdi.views.ShapeView", cl)
        if (cls == null) {
            Log.w(TAG, "ShapeView missing")
            return
        }
        val fillField = XposedHelpers.findFieldIfExists(cls, "fillColor")
        val paintField = XposedHelpers.findFieldIfExists(cls, "fillPaint")
        if (fillField == null || paintField == null) {
            Log.w(TAG, "ShapeView fields missing")
            return
        }
        XposedBridge.hookAllMethods(cls, "onDraw", object : XC_MethodHook() {
            override fun beforeHookedMethod(p: MethodHookParam) {
                val v = p.thisObject as? View ?: return
                val orig = try {
                    fillField.getInt(p.thisObject)
                } catch (t: Throwable) {
                    return
                }
                if (Color.alpha(orig) == 0) return
                shapeHit++
                val m = Md3Palette.bg(v.context, orig)
                if (m == orig) return
                try {
                    fillField.setInt(p.thisObject, m)
                    (paintField.get(p.thisObject) as? Paint)?.color = m
                    if (shapeHit <= 5) {
                        Log.i(TAG, "shape ${Integer.toHexString(orig)} -> ${Integer.toHexString(m)}")
                    }
                } catch (t: Throwable) {
                    XposedBridge.log(t)
                }
            }
        })
        Log.i(TAG, "ShapeView hooked")
    }

    private fun hookActivity() {
        XposedBridge.hookAllMethods(Activity::class.java, "onCreate", object : XC_MethodHook() {
            override fun afterHookedMethod(p: MethodHookParam) {
                val a = p.thisObject as? Activity ?: return
                val ctx: Context = a
                Md3Palette.init(ctx)
                val w = a.window ?: return
                val bg = Md3Palette.windowBackground(ctx)
                try {
                    w.decorView.setBackgroundColor(bg)
                } catch (t: Throwable) {
                    XposedBridge.log(t)
                }
                try {
                    val bar = Md3Palette.primary(ctx)
                    w.statusBarColor = bar
                    w.navigationBarColor = bar
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        w.isNavigationBarContrastEnforced = false
                        w.isStatusBarContrastEnforced = false
                    }
                } catch (t: Throwable) {
                    XposedBridge.log(t)
                }
                Log.i(TAG, "window tinted ${Integer.toHexString(bg)} in ${a.javaClass.name}")
            }
        })
    }
}
