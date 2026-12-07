package io.fj.md3valdi.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.widget.TextView;

import io.fj.md3valdi.Md3Palette;

import com.snap.valdi.views.ValdiTextView;

/** M3 排版的文本组件，替换 ValdiTextView 实例。 */
public class Md3TextView extends ValdiTextView {

    public Md3TextView(Context context) {
        super(context);
        // payload 类由独立 DexClassLoader 加载，持有自己那份 Md3Palette，必须就地初始化
        Md3Palette.INSTANCE.init(context);
        setIncludeFontPadding(false);
        setLetterSpacing(0.01f);
        if (getTypeface() == null || getTypeface() == Typeface.DEFAULT) {
            setTypeface(Typeface.SANS_SERIF);
        }
    }

    @Override
    public void setTextColor(int color) {
        super.setTextColor(Md3Palette.INSTANCE.content(getContext(), color));
    }

    @Override
    public void setTextColor(ColorStateList colors) {
        if (colors == null) {
            super.setTextColor((ColorStateList) null);
            return;
        }
        super.setTextColor(Md3Palette.INSTANCE.contentStateList(getContext(), colors));
    }

    @Override
    public void setTextSize(int unit, float size) {
        super.setTextSize(unit, size);
        float sp = getTextSize() / getResources().getDisplayMetrics().scaledDensity;
        setLetterSpacing(sp >= 20f ? -0.01f : 0.01f);
    }
}
