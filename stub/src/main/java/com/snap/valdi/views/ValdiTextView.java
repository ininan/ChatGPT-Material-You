package com.snap.valdi.views;

import android.content.Context;
import android.widget.TextView;

/**
 * 编译期桩：只为让 payload 子类通过编译。
 * 运行时由 DexClassLoader(parent = app classloader) 解析到 ChatGPT 里的真实类，
 * 所以这里只需要方法签名对得上，不需要继承关系一致。
 */
public class ValdiTextView extends TextView {
    public ValdiTextView(Context context) {
        super(context);
    }

    public ValdiTextView(Context context, android.util.AttributeSet attrs) {
        super(context, attrs);
    }

    public void applyValdiStyle(int a, int b) {
    }
}
