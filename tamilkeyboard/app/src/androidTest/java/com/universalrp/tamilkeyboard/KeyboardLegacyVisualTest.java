package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Renders actual key views into pixels; API 29 UiAutomator cannot inspect IME windows. */
@RunWith(AndroidJUnit4.class)
public class KeyboardLegacyVisualTest {
    @Test public void englishAndTamilLabelsRenderInLightAndDarkAtLargeScale() {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Configuration config = new Configuration(app.getResources().getConfiguration());
        config.fontScale = 2f;
        Context scaled = app.createConfigurationContext(config);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            float density = scaled.getResources().getDisplayMetrics().density;
            for (boolean dark : new boolean[]{false, true}) for (String label : new String[]{"q", "க", "வௌ", "தமிழ்"}) {
                FittingKeyButton key = new FittingKeyButton(scaled, 26);
                key.setText(label);
                key.setTextColor(dark ? Color.WHITE : Color.BLACK);
                key.setBackgroundTintList(ColorStateList.valueOf(dark ? Color.rgb(65,68,80) : Color.WHITE));
                int w = (int)(48 * density), h = (int)(52 * density);
                key.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
                key.layout(0, 0, w, h);
                Bitmap image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                key.draw(new Canvas(image));
                int ink = 0;
                for (int y = h/4; y < h*3/4; y++) for (int x = w/5; x < w*4/5; x++) {
                    int pixel = image.getPixel(x, y);
                    int r = Color.red(pixel), g = Color.green(pixel), b = Color.blue(pixel);
                    if (dark ? r > 190 && g > 190 && b > 190 : r < 90 && g < 90 && b < 90) ink++;
                }
                int allInk = 0;
                for (int yy = 0; yy < h; yy++) for (int xx = 0; xx < w; xx++) {
                    int p = image.getPixel(xx, yy);
                    if (Color.alpha(p) > 0 && Color.red(p) < 90 && Color.green(p) < 90 && Color.blue(p) < 90) allInk++;
                }
                String diagnostic = " size=" + key.getTextSize() + " layout=" + key.getLayout() + " layoutSize=" + (key.getLayout() == null ? "null" : key.getLayout().getWidth() + "x" + key.getLayout().getHeight()) + " padding=" + key.getCompoundPaddingLeft() + "," + key.getCompoundPaddingTop() + "," + key.getCompoundPaddingRight() + "," + key.getCompoundPaddingBottom() + " alpha=" + key.getPaint().getAlpha() + " color=" + Integer.toHexString(key.getCurrentTextColor()) + " scroll=" + key.getScrollX() + "," + key.getScrollY() + " bounds=" + w + "x" + h + " pixel=" + Integer.toHexString(image.getPixel(w/2, h/2)) + " allDark=" + allInk;
                image.recycle();
                if (ink < 6) {
                    key.setClipBounds(null);
                    Bitmap retry = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    key.draw(new Canvas(retry));
                    int retryInk = 0;
                    for (int y = h/4; y < h*3/4; y++) for (int x = w/5; x < w*4/5; x++) {
                        int p = retry.getPixel(x, y);
                        if (dark ? Color.red(p) > 190 && Color.green(p) > 190 && Color.blue(p) > 190 : Color.red(p) < 90 && Color.green(p) < 90 && Color.blue(p) < 90) retryInk++;
                    }
                    retry.recycle(); diagnostic += " noClipInk=" + retryInk;
                }
                assertTrue("Invisible " + label + " in " + (dark ? "dark" : "light") + " theme: " + ink + diagnostic, ink >= 6);
            }
        });
    }

    /**
     * The new pad key and the moved language key must stay readable in both themes, including the
     * pencil that has no letters to render. 6 December 2026.
     */
    @Test public void padAndMovedLanguageKeysRenderInLightAndDark() {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Configuration config = new Configuration(app.getResources().getConfiguration());
        config.fontScale = 2f;
        Context scaled = app.createConfigurationContext(config);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            float density = scaled.getResources().getDisplayMetrics().density;
            for (boolean dark : new boolean[]{false, true}) {
                for (String label : new String[]{KeyLayoutPolicy.DRAW_KEY_LABEL,
                        KeyLayoutPolicy.languageLabel(false), KeyLayoutPolicy.languageLabel(true)}) {
                    FittingKeyButton key = new FittingKeyButton(scaled, 26);
                    key.setText(label);
                    key.setTextColor(dark ? Color.WHITE : Color.BLACK);
                    key.setBackgroundTintList(ColorStateList.valueOf(dark ? Color.rgb(65, 68, 80) : Color.WHITE));
                    int w = (int) (48 * density), h = (int) (52 * density);
                    key.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
                    key.layout(0, 0, w, h);
                    Bitmap image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    key.draw(new Canvas(image));
                    int ink = 0;
                    for (int y = h / 4; y < h * 3 / 4; y++) {
                        for (int x = w / 5; x < w * 4 / 5; x++) {
                            int pixel = image.getPixel(x, y);
                            int r = Color.red(pixel), g = Color.green(pixel), b = Color.blue(pixel);
                            if (dark ? r > 190 && g > 190 && b > 190 : r < 90 && g < 90 && b < 90) ink++;
                        }
                    }
                    image.recycle();
                    assertTrue("Invisible key " + label + " in " + (dark ? "dark" : "light") + ": " + ink,
                            ink >= 6);
                }
            }
        });
    }
}
