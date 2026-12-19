package com.universalrp.tamilkeyboard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * A pad you can draw on with a finger.
 *
 * <p>One stroke is a list of points in the pad's own 0…1 coordinates, so the drawing keeps its
 * shape whatever the pad's pixel size is — a stroke drawn on a tall pad and a stroke drawn on a
 * short landscape pad become the same picture. Nothing is recognised, interpreted or uploaded:
 * this is a doodle surface, and the only way out is [render] (save) or [share] (send to another
 * app the person picks).
 *
 * <p>Every stroke is kept in memory only. The pad holds no history, writes no file of its own and
 * is cleared when the keyboard closes.
 */
final class DrawPadView extends View {

    enum Tool { PEN, ERASER, LINE, RECTANGLE, OVAL, ARROW, TRIANGLE, SQUARE, CIRCLE }
    Tool tool = Tool.PEN;
    int color = Color.BLACK;
    private final List<Stroke> undone = new ArrayList<>();

    static final class Stroke {
        Tool tool;
        int color;
        float width;
        final List<float[]> points = new ArrayList<>();
        float[] toXy(int width, int height) {
            float[] xy = new float[points.size() * 2];
            for (int i = 0; i < points.size(); i++) {
                xy[i * 2] = points.get(i)[0] * width;
                xy[i * 2 + 1] = points.get(i)[1] * height;
            }
            return xy;
        }
    }

    interface Listener { void onStrokesChanged(); }

    private final List<Stroke> strokes = new ArrayList<>();
    private Stroke current;
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Absolute width in px, so a stroke keeps its weight on any pad size at any height setting. */
    private float strokeWidthPx;
    /**
     * The paper stays white regardless of keyboard theme, so a
     * copied or saved drawing is readable everywhere. A dark-theme keyboard would otherwise export
     * black ink on a dark square and the picture would look blank.
     */
    static final int PAPER = Color.WHITE;
    static final int INK = Color.BLACK;
    private Listener listener;

    DrawPadView(Context context) {
        super(context);
        setBackgroundColor(PAPER);
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setStrokeJoin(Paint.Join.ROUND);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription("Drawing pad. Draw with your finger; the drawing is not recognised as text.");
    }

    void setListener(Listener listener) { this.listener = listener; }

    void setStrokeWidthPx(float width) { strokeWidthPx = width; }

    /** The colour the picture is drawn on; white unless a test needs another paper colour. */
    int paperColor() { return PAPER; }

    boolean isEmpty() { return strokes.isEmpty(); }

    int strokeCount() { return strokes.size(); }

    void undo() {
        if (strokes.isEmpty()) return;
        undone.add(strokes.remove(strokes.size() - 1));
        invalidate();
        if (listener != null) listener.onStrokesChanged();
    }

    void redo() {
        if (undone.isEmpty()) return;
        strokes.add(undone.remove(undone.size() - 1));
        invalidate();
        if (listener != null) listener.onStrokesChanged();
    }

    void clear() {
        undone.clear();
        strokes.clear();
        current = null;
        invalidate();
        if (listener != null) listener.onStrokesChanged();
    }

    // Rebase only when adding ink, not on every layout: repeated expand/restore
    // cycles must never shrink the drawing. Both history stacks share one frame.
    private int frameW, frameH;

    private float fit() {
        return Math.min((float)getWidth() / frameW, (float)getHeight() / frameH);
    }

    private void beginFrame() {
        int w = getWidth(), h = getHeight();
        if (frameW == w && frameH == h) return;
        if (!strokes.isEmpty()) {
            float scale = fit();
            for (Stroke stroke : strokes) {
                for (float[] point : stroke.points) {
                    point[0] = .5f + (point[0] - .5f) * frameW * scale / w;
                    point[1] = .5f + (point[1] - .5f) * frameH * scale / h;
                }
                stroke.width *= scale;
            }
        }
        frameW = w;
        frameH = h;
    }

    private void paintMarks(Canvas canvas) {
        if (strokes.isEmpty()) return;
        float scale = fit();
        canvas.save();
        canvas.translate((getWidth()-frameW*scale)/2f, (getHeight()-frameH*scale)/2f);
        canvas.scale(scale, scale);
        for (Stroke stroke : strokes) drawStroke(canvas, stroke);
        canvas.restore();
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.drawColor(PAPER);
        paintMarks(canvas);
    }

    private void drawStroke(Canvas canvas, Stroke stroke) {
        if (stroke.points.isEmpty()) return;
        ink.setColor(stroke.color);
        ink.setStrokeWidth(stroke.width);
        float[] xy = stroke.toXy(frameW, frameH);
        int last = xy.length - 2;
        float x = xy[0], y = xy[1], endX = xy[last], endY = xy[last + 1];
        if (last == 0 || (last == 2 && x == endX && y == endY)) {
            canvas.drawCircle(x, y, stroke.width / 2f, dotPaint());
            return;
        }
        if (stroke.tool == Tool.SQUARE || stroke.tool == Tool.CIRCLE) {
            float side = Math.min(Math.abs(endX - x), Math.abs(endY - y));
            endX = x + Math.copySign(side, endX - x);
            endY = y + Math.copySign(side, endY - y);
        }
        float l = Math.min(x, endX), r = Math.max(x, endX);
        float t = Math.min(y, endY), b = Math.max(y, endY);
        Path path = new Path();
        path.moveTo(x, y);
        switch (stroke.tool) {
            case RECTANGLE: case SQUARE:
                canvas.drawRect(l, t, r, b, ink);
                return;
            case OVAL: case CIRCLE:
                canvas.drawOval(l, t, r, b, ink);
                return;
            case TRIANGLE:
                path.moveTo((l + r) / 2, t);
                path.lineTo(r, b); path.lineTo(l, b); path.close();
                break;
            case LINE: case ARROW:
                path.lineTo(endX, endY);
                if (stroke.tool == Tool.ARROW) {
                    double angle = Math.atan2(endY - y, endX - x);
                    double len = Math.min(Math.hypot(endX - x, endY - y) * .4, stroke.width * 4 + 18);
                    for (int sign : new int[]{-1, 1}) {
                        path.moveTo(endX, endY);
                        path.lineTo(endX - (float)(len * Math.cos(angle + sign * .55)),
                                endY - (float)(len * Math.sin(angle + sign * .55)));
                    }
                }
                break;
            default:
                for (int i = 2; i < last; i += 2) {
                    path.quadTo(xy[i], xy[i+1], (xy[i]+xy[i+2])/2, (xy[i+1]+xy[i+3])/2);
                }
                path.lineTo(endX, endY);
        }
        canvas.drawPath(path, ink);
    }

    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Paint dotPaint() {
        dot.setColor(ink.getColor());
        dot.setStyle(Paint.Style.FILL);
        return dot;
    }

    private float strokeWidth(float requested) {
        // Never so thin it vanishes, never so thick it fills the pad, and it scales with the key
        // height the person chose instead of being a fixed number of pixels.
        float base = requested > 0 ? requested : getResources().getDisplayMetrics().density * 3f;
        float cap = Math.min(getWidth(), getHeight()) / 8f;
        return Math.max(2f, Math.min(base, Math.max(2f, cap)));
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                undone.clear();
                beginFrame();
                current = new Stroke();
                current.tool = tool;
                current.color = tool == Tool.ERASER ? PAPER : color;
                current.width = strokeWidth(strokeWidthPx);
                strokes.add(current);
                addPoint(event);
                invalidate();
                if (listener != null) listener.onStrokesChanged();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (current != null) { addPoint(event); invalidate(); }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (current != null) { addPoint(event); current = null; invalidate(); }
                performClick();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void addPoint(MotionEvent event) {
        if (getWidth() <= 0 || getHeight() <= 0) return;
        float x = Math.max(0f, Math.min(1f, event.getX() / getWidth()));
        float y = Math.max(0f, Math.min(1f, event.getY() / getHeight()));
        if (current.tool != Tool.PEN && current.tool != Tool.ERASER && current.points.size() == 2)
            current.points.remove(1);
        current.points.add(new float[]{x, y});
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }

    /**
     * The drawing as a PNG. Returns null when there is nothing drawn, so a key can never hand an
     * empty white square to another app or the clipboard.
     *
     * <p>The bitmap is opaque: the pad colour is filled first, because a sharing target may show a
     * transparent background as black and the person's drawing would disappear into it.
     */
    Bitmap render(int width, int height) {
        if (getWidth() <= 0 || getHeight() <= 0 || strokes.isEmpty() || width <= 0 || height <= 0) return null;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(PAPER);
        canvas.scale((float) width / getWidth(), (float) height / getHeight());
        paintMarks(canvas);
        return bitmap;
    }
}
