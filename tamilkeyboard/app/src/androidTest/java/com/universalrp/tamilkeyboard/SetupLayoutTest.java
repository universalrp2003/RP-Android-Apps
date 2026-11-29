package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Build;
import android.view.View;
import android.view.WindowInsets;
import android.widget.ScrollView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class SetupLayoutTest {
    @Test public void firstAndLastControlsStayInsideSystemBarsAtLargeFont() throws Exception {
        assertTrue("Run on Android 15+", Build.VERSION.SDK_INT >= 35);
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        Intent intent = new Intent(instrumentation.getTargetContext(), SetupActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        Activity activity = instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
        Thread.sleep(1000);
        ScrollView scroll = activity.findViewById(R.id.setup_scroll);
        WindowInsets insets = scroll.getRootWindowInsets();
        assertNotNull(insets);
        var safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        int height = activity.getWindow().getDecorView().getHeight();
        assertTrue(scroll.getPaddingTop() >= safe.top);
        assertTrue(scroll.getPaddingBottom() >= safe.bottom);
        assertVisibleInside(instrumentation, scroll, activity.findViewById(R.id.setup_enable), View.FOCUS_UP, safe.top, height - safe.bottom);
        assertVisibleInside(instrumentation, scroll, activity.findViewById(R.id.setup_notices), View.FOCUS_DOWN, safe.top, height - safe.bottom);
        instrumentation.runOnMainSync(activity::finish);
    }
    private static void assertVisibleInside(android.app.Instrumentation instrumentation, ScrollView scroll,
            View control, int direction, int top, int bottom) throws Exception {
        instrumentation.runOnMainSync(() -> scroll.fullScroll(direction));
        instrumentation.waitForIdleSync();
        Thread.sleep(500);
        Rect visible = new Rect();
        assertTrue(control.getGlobalVisibleRect(visible));
        assertEquals("Control is clipped", control.getHeight(), visible.height());
        assertTrue("Control overlaps status bar: " + visible, visible.top >= top);
        assertTrue("Control overlaps navigation bar: " + visible, visible.bottom <= bottom);
    }
}
