package io.fj.md3valdi

import android.content.Context
import android.view.View
import dalvik.system.BaseDexClassLoader
import dalvik.system.DexClassLoader
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * 组件级替换。
 *
 * Valdi 的 View 生命周期是：工厂 lambda 产出 View -> new ViewRef(view, ...) -> C++ 侧持有 ViewRef。
 * 所以在 ViewRef 构造前把 ref 里那个 View 换成子类实例，C++ 之后拿到的就是我们的组件，
 * 且子类 is-a 原类，属性绑定器的 cast 依然成立。
 */
object ComponentOverride {

    private var payload: ClassLoader? = null

    fun install(lp: XC_LoadPackage.LoadPackageParam) {
        payload = buildPayloadLoader(lp.classLoader)
        if (payload == null) {
            XposedBridge.log("MD3Valdi: payload classloader unavailable")
            return
        }
        val refCls = XposedHelpers.findClassIfExists("com.snap.valdi.ViewRef", lp.classLoader) ?: run {
            XposedBridge.log("MD3Valdi: ViewRef not found")
            return
        }
        XposedBridge.hookAllConstructors(refCls, object : XC_MethodHook() {
            override fun beforeHookedMethod(p: MethodHookParam) {
                val original = p.args.getOrNull(0) as? View ?: return
                replace(original)?.let {
                    p.args[0] = it
                    XposedBridge.log("MD3Valdi: ${original.javaClass.simpleName} -> ${it.javaClass.simpleName}")
                }
            }
        })
    }

    private fun replace(original: View): View? {
        val loader = payload ?: return null
        val target = when (original.javaClass.name) {
            "com.snap.valdi.views.ValdiTextView" -> "io.fj.md3valdi.ui.Md3TextView"
            // ShapeView 同时承担圆形头像等形状，贸然统一圆角会破坏语义，先只留模板
            // "com.snap.valdi.views.ShapeView" -> "io.fj.md3valdi.ui.Md3ShapeView"
            else -> return null
        }
        return try {
            val cls = Class.forName(target, true, loader)
            cls.getConstructor(Context::class.java).newInstance(original.context) as View
        } catch (t: Throwable) {
            XposedBridge.log(t)
            null
        }
    }

    /**
     * payload 类必须由"父加载器 = 目标进程 classloader"的 DexClassLoader 加载，
     * 才能解析到 com.snap.valdi.views.* 这些只存在于目标 APK 里的类。
     */
    private fun buildPayloadLoader(appClassLoader: ClassLoader): ClassLoader? = try {
        val mine = ComponentOverride::class.java.classLoader as BaseDexClassLoader
        val pathList = XposedHelpers.getObjectField(mine, "pathList")
        val elements = XposedHelpers.getObjectField(pathList, "dexElements") as Array<*>
        val apk = elements.mapNotNull { e ->
            XposedHelpers.getObjectField(e, "path") as? String
        }.firstOrNull { it.endsWith(".apk") }
        apk?.let { DexClassLoader(it, null, null, appClassLoader) }
    } catch (t: Throwable) {
        XposedBridge.log(t)
        null
    }
}
