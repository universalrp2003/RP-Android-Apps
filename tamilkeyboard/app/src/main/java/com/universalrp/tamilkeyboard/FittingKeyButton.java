package com.universalrp.tamilkeyboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;

/** Fit and clip every label inside its own key, including Tamil glyph overhangs. */
final class FittingKeyButton extends Button {
    private int maxSp;
    FittingKeyButton(Context context, int maxSp) {
        super(context);
        this.maxSp = maxSp;
        setSingleLine(true);
        setIncludeFontPadding(false);
        setGravity(Gravity.CENTER);
        setAllCaps(false);
        setPadding(0, 0, 0, 0);
        setMinWidth(0); setMinimumWidth(0); setMinHeight(0); setMinimumHeight(0);
        setTextSize(TypedValue.COMPLEX_UNIT_SP, maxSp);
    }
    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        fit(w, h);
    }
    @Override protected void onTextChanged(CharSequence text, int start, int before, int count) {
        super.onTextChanged(text, start, before, count);
        if (maxSp > 0 && getWidth() > 0) fit(getWidth(), getHeight());
    }
    private void fit(int width, int height) {
        if (maxSp <= 0 || width <= 0 || height <= 0 || getText() == null) return;
        float density = getResources().getDisplayMetrics().density;
        float availableWidth = Math.max(1, width - 10 * density);
        float availableHeight = Math.max(1, height - 8 * density);
        float size = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, maxSp, getResources().getDisplayMetrics());
        String value = getText().toString();
        Paint paint = new Paint(getPaint());
        Rect bounds = new Rect();
        for (int i = 0; i < 50; i++) {
            paint.setTextSize(size);
            paint.getTextBounds(value, 0, value.length(), bounds);
            float ink = Math.max(paint.measureText(value), bounds.width() + 2f * Math.max(0, -bounds.left));
            Paint.FontMetrics fm = paint.getFontMetrics();
            if (ink <= availableWidth && fm.bottom - fm.top <= availableHeight) break;
            size *= 0.90f;
        }
        setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(1, size));
    }
    @Override protected void onDraw(Canvas canvas) {
        int save = canvas.save();
        canvas.clipRect(0, 0, getWidth(), getHeight());
        super.onDraw(canvas);
        canvas.restoreToCount(save);
    }
}
