package com.universalrp.tamilkeyboard;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;

/** Fit and clip every label inside its own key, including Tamil glyph overhangs. */
@android.annotation.SuppressLint("AppCompatCustomView")
final class FittingKeyButton extends Button {
    private int maxSp;
    private final int verticalAllowanceDp;
    FittingKeyButton(Context context, int maxSp) {
        this(context, maxSp, false);
    }
    FittingKeyButton(Context context, int maxSp, boolean compact) {
        super(context);
        this.maxSp = maxSp;
        this.verticalAllowanceDp = compact ? 2 : 8;
        setSingleLine(true);
        // setSingleLine enables horizontal scrolling; on some Android versions
        // that creates a million-pixel layout and centres the text off-screen.
        setHorizontallyScrolling(false);
        setIncludeFontPadding(false);
        setGravity(Gravity.CENTER);
        setAllCaps(false);
        setPadding(0, 0, 0, 0);
        setMinWidth(0); setMinimumWidth(0); setMinHeight(0); setMinimumHeight(0);
        setTextSize(TypedValue.COMPLEX_UNIT_SP, maxSp);
    }
    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        // TextView creates its text layout during measurement. Fit before that,
        // not in onSizeChanged after the text layout has already been built.
        fit(MeasureSpec.getSize(widthSpec), MeasureSpec.getSize(heightSpec));
        super.onMeasure(widthSpec, heightSpec);
    }
    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        // Confine glyph overhang to this key without overriding TextView drawing.
        setClipBounds(new Rect(0, 0, w, h));
    }
    private void fit(int width, int height) {
        if (maxSp <= 0 || width <= 0 || height <= 0 || getText() == null) return;
        float density = getResources().getDisplayMetrics().density;
        float availableWidth = Math.max(1, width - 10 * density);
        float availableHeight = Math.max(1, height - verticalAllowanceDp * density);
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
        float fitted = Math.max(1, size);
        if (Math.abs(getTextSize() - fitted) > 0.5f) setTextSize(TypedValue.COMPLEX_UNIT_PX, fitted);
    }
}
