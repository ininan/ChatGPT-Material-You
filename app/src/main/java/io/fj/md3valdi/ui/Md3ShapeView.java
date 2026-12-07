package io.fj.md3valdi.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;

import com.snap.valdi.views.ShapeView;

import io.fj.md3valdi.Md3Palette;

/** M3 形状/卡片组件，替换 ShapeView 实例，渲染完全由自己接管。 */
public class Md3ShapeView extends ShapeView {

    private final GradientDrawable bg = new GradientDrawable();
    private int fillColor = 0;
    private float radiusPx;

    public Md3ShapeView(Context context) {
        super(context);
        Md3Palette.INSTANCE.init(context);
        radiusPx = Md3Palette.INSTANCE.dp(context, 12f);
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(radiusPx);
    }

    @Override
    public void setBackgroundColor(int color) {
        fillColor = Md3Palette.INSTANCE.surface(getContext(), color);
        bg.setColor(fillColor);
        invalidate();
    }

    public void setCornerRadiusPx(float px) {
        radiusPx = px;
        bg.setCornerRadius(px);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        bg.setBounds(0, 0, getWidth(), getHeight());
        bg.draw(canvas);
    }
}
