package io.fj.md3valdi

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.WeakHashMap

private const val TAG = "MD3Valdi"
private const val TARGET = "com.openai.chatgpt"

/**
 * ChatGPT 的主题是一个 data class（1.2026.328 为 Lier），由一个静态 @Composable
 * getter 提供：nb21.q0(Lj7s;)Lier;。拿到对象后原地重写它的颜色 token。
 */
class MainHook : IXposedHookLoadPackage {

    private val done = Collections.synchronizedMap(WeakHashMap<Any, Boolean>())
    @Volatile private var paths: List<Array<Field>> = emptyList()
    private var changedTokens = 0
    private val sample = StringBuilder()
    private var matched = ""
    private var themeName = ""
    private var toastShown = false

    override fun handleLoadPackage(lp: XC_LoadPackage.LoadPackageParam) {
        if (lp.packageName != TARGET) return
        try {
            Md3Palette.init()
            val hit = findThemeGetter(lp.classLoader)
            if (hit == null) {
                XposedBridge.log("$TAG: no Compose theme getter matched")
                return
            }
            matched = hit.first
            themeName = hit.second.name
            paths = buildPaths(hit.second)
            XposedBridge.log(
                "$TAG: theme $matched -> $themeName, ${paths.size} color tokens, ${Md3Palette.debug()}"
            )
            XposedBridge.hookMethod(hit.third, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val theme = param.result ?: return
                    if (done.containsKey(theme)) return
                    done[theme] = true
                    recolor(theme)
                }
            })
            hookToast()
        } catch (t: Throwable) {
            XposedBridge.log(t)
        }
    }

    private fun findThemeGetter(cl: ClassLoader): Triple<String, Class<*>, Method>? {
        for ((owner, name) in CANDIDATES) {
            val cls = try {
                Class.forName(owner, false, cl)
            } catch (t: Throwable) {
                continue
            }
            val methods = try {
                cls.declaredMethods
            } catch (t: Throwable) {
                continue
            }
            for (m in methods) {
                if (!Modifier.isStatic(m.modifiers)) continue
                if (m.parameterCount != 1) continue
                if (m.name != name) continue
                val rt = m.returnType
                if (rt.isPrimitive || rt.name == "void") continue
                if (!looksLikeTheme(rt)) continue
                m.isAccessible = true
                return Triple("$owner#$name", rt, m)
            }
        }
        return null
    }

    /** 主题对象必须有 c 组，该组是纯 long 颜色组且含 g（背景）。 */
    private fun looksLikeTheme(c: Class<*>): Boolean {
        val group = try {
            c.getDeclaredField("c")
        } catch (t: Throwable) {
            return false
        }
        if (group.type.isPrimitive) return false
        val g = group.type
        val longs = g.declaredFields.count { it.type == Long::class.javaPrimitiveType }
        if (longs < 5) return false
        return try {
            g.getDeclaredField("g").type == Long::class.javaPrimitiveType
        } catch (t: Throwable) {
            false
        }
    }

    private fun buildPaths(root: Class<*>): List<Array<Field>> {
        val out = ArrayList<Array<Field>>()
        val bearing = HashMap<Class<*>, Boolean>()
        fun walk(cls: Class<*>, prefix: List<Field>, depth: Int, seen: MutableSet<Class<*>>) {
            if (depth > 3 || out.size > 4000) return
            if (!seen.add(cls)) return
            for (f in cls.declaredFields) {
                if (Modifier.isStatic(f.modifiers)) continue
                val t = f.type
                if (t == Long::class.javaPrimitiveType) {
                    try {
                        f.isAccessible = true
                        out.add((prefix + f).toTypedArray())
                    } catch (e: Throwable) {
                    }
                } else if (!t.isPrimitive && t != String::class.java && !t.isArray && t != Class::class.java) {
                    if (!colorBearing(t, 2, bearing)) continue
                    try {
                        f.isAccessible = true
                    } catch (e: Throwable) {
                        continue
                    }
                    walk(t, prefix + f, depth + 1, seen)
                }
            }
            seen.remove(cls)
        }
        walk(root, emptyList(), 0, HashSet())
        return out
    }

    /** 类自身或其 2 层内子对象是否直接持有 long 类型的颜色 token。 */
    private fun colorBearing(c: Class<*>, depth: Int, cache: MutableMap<Class<*>, Boolean>): Boolean {
        cache[c]?.let { return it }
        if (c.declaredFields.any { it.type == Long::class.javaPrimitiveType }) {
            cache[c] = true
            return true
        }
        if (depth <= 0) {
            cache[c] = false
            return false
        }
        val found = c.declaredFields.any { f ->
            val t = f.type
            !t.isPrimitive && t != String::class.java && !t.isArray && t != Class::class.java &&
                colorBearing(t, depth - 1, cache)
        }
        cache[c] = found
        return found
    }

    private fun recolor(root: Any) {
        var n = 0
        for (path in paths) {
            var holder: Any? = root
            for (i in 0 until path.size - 1) {
                holder = try {
                    path[i].get(holder)
                } catch (t: Throwable) {
                    null
                } ?: break
            }
            val target = holder ?: continue
            val f = path[path.size - 1]
            val v = try {
                f.getLong(target)
            } catch (t: Throwable) {
                continue
            }
            if ((v and 0xFFFFFFFFL) != 0L) continue
            val argb = (v ushr 32).toInt()
            if ((argb ushr 24) == 0) continue
            val mapped = Md3Palette.map(argb)
            if (mapped == argb) continue
            try {
                f.setLong(target, mapped.toLong() shl 32)
                n++
                if (sample.length < 180) {
                    sample.append(Integer.toHexString(argb)).append('>')
                        .append(Integer.toHexString(mapped)).append(' ')
                }
            } catch (t: Throwable) {
                XposedBridge.log(t)
            }
        }
        changedTokens = n
        Log.i(TAG, "recolored $n tokens")
    }

    private fun hookToast() {
        XposedBridge.hookAllMethods(Activity::class.java, "onCreate", object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val a = param.thisObject as? Activity ?: return
                if (toastShown) return
                toastShown = true
                Handler(Looper.getMainLooper()).postDelayed({
                    try {
                        val msg = "MD3Valdi $matched tokens=${paths.size} changed=$changedTokens " +
                                "acc=#${Integer.toHexString(Md3Palette.accent)} " +
                                "hue=${Md3Palette.hue.toInt()} dark=${Md3Palette.dark}"
                        Toast.makeText(a, msg, Toast.LENGTH_LONG).show()
                        Log.i(TAG, msg)
                        Log.i(TAG, "sample=$sample")
                    } catch (t: Throwable) {
                        XposedBridge.log(t)
                    }
                }, 9000)
            }
        })
    }

    private companion object {
        /** 各 ChatGPT 版本的主题 getter，先到先匹配，结构校验通过才采用。 */
        val CANDIDATES = listOf(
            "nb21" to "q0",
            "owg" to "D",
            "e9j1" to "t",
            "m9j1" to "t",
            "dqo0" to "A",
            "qtf0" to "v",
            "dg61" to "B",
            "qvc1" to "B",
            "fn91" to "L",
            "hrw0" to "w",
            "mv70" to "K",
            "h5t0" to "c",
            "i5t0" to "c"
        )
    }
}
