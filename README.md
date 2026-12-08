# ChatGPT MD3 (Valdi 运行时主题引擎)

给 ChatGPT Android 套上 Material Design 3 配色与 Material You 动态取色的 LSPosed 模块。

目标应用：`com.openai.chatgpt`（适配版本 1.2026.328 / versionCode 2632815）

## 为什么不是 Compose 主题

ChatGPT Android 的界面由 **Valdi** 渲染（assets 里有 140 个 `.valdimodule`，native 引擎在
`split_config.arm64_v8a.apk` 的 `libvaldi.so`）。改 Compose 的 `MaterialTheme` 或主题 data class
对它无效，因为那些界面根本不走 Compose。

Valdi 的颜色最终落到几个稳定的原生出口，本模块就在这些出口做映射：

| 出口 | 覆盖内容 |
| --- | --- |
| `ShapeView.setFillColor / setStrokeColor` | 气泡、卡片、按钮底板等 shape 色块 |
| `TextView.setTextColor` | 全部文本（Valdi 的 TextViewHelper 直接调这个） |
| `View.setBackgroundColor` | 原生背景色 |
| `View.draw` 前的自绘 Drawable | Valdi 的 GradientDrawable 背景（类名被 R8 混淆，按"有 Paint 字段 + 有 int 色值字段"特征识别并缓存） |

## 调色板

`Palette.kt` 从系统动态色（Android 12+ 的 `system_accent1_*`）生成一套 MD3 语义色阶，
低版本回退到 `#6750A4`。颜色按**角色**映射，避免把深色按钮上的白字也一起改掉：

- 背景/容器 → `surface / surfaceContainer{Low,High,Highest} / surfaceVariant`，按原亮度分档
- 文本 → `onSurface`（深色） / `onSurfaceVariant`（中灰） / `primary`（强调）
- 描边 → `outline` / `primary`

映射结果写入幂等缓存：映射过的颜色再次进来必须得到自身，否则界面层级会逐帧漂移。

## 使用

1. 安装 `md3valdi-debug.apk`
2. 在 LSPosed 管理器里启用模块，作用域勾选 **ChatGPT**
3. 强制停止 ChatGPT 后重新打开

启动约 1.5 秒后会出现一次 Toast 提示，说明模块已在当前进程生效。
LSPosed 日志里过滤 `MD3Valdi` 可以看到色板信息：

```
MD3Valdi: init accent=#ffcebdf0 hue=265 sat=47 dark=false surface=#fffbf7ff primary=#ffcebdf0
```

## 构建

推送到 `main` 由 GitHub Actions 云编译，产物在 Actions run 的 `md3valdi-debug` artifact。

## 已知边界

这是运行时主题引擎，不是重写界面：颜色、表面层级、系统栏会 MD3 化，但布局结构、
组件形态（FAB / NavigationBar / TopAppBar 的排布）仍由 Valdi 决定，Xposed 无法替换。
如果 ChatGPT 后续版本改了 Valdi 的颜色出口，需要重新核对 `MainHook.kt` 里的 hook 点。
