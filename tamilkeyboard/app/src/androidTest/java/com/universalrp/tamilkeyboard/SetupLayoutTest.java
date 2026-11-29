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
        instrumentation.getTargetContext().getSharedPreferences("keyboard_setup", 0).edit().putInt("selection_prompt_version", 10).commit();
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
        instrumentation.runOnMainSync(() -> scroll.fullScroll(View.FOCUS_UP));
        instrumentation.waitForIdleSync();
        android.app.Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(AboutActivity.class.getName(), null, false);
        instrumentation.runOnMainSync(() -> activity.findViewById(R.id.setup_guide).performClick());
        Activity about = instrumentation.waitForMonitorWithTimeout(monitor, 5000);
        assertNotNull("About button should open the About page", about);
        instrumentation.waitForIdleSync();
        Thread.sleep(500);
        ScrollView aboutScroll = about.findViewById(R.id.about_scroll);
        WindowInsets aboutInsets = aboutScroll.getRootWindowInsets();
        assertNotNull(aboutInsets);
        var aboutSafe = aboutInsets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        int aboutHeight = about.getWindow().getDecorView().getHeight();
        assertVisibleInside(instrumentation, aboutScroll, about.findViewById(R.id.about_back), View.FOCUS_UP, aboutSafe.top, aboutHeight - aboutSafe.bottom);
        // The final app is reachable and scrollable even with a large font.
        View last = about.findViewById(R.id.about_last_app);
        instrumentation.runOnMainSync(() -> aboutScroll.scrollTo(0, Math.max(0, last.getTop() - aboutScroll.getHeight() / 2)));
        instrumentation.waitForIdleSync();
        Thread.sleep(500);
        Rect appBounds = new Rect();
        assertTrue(last.getGlobalVisibleRect(appBounds));
        assertEquals(last.getHeight(), appBounds.height());
        assertTrue(appBounds.top >= aboutSafe.top && appBounds.bottom <= aboutHeight - aboutSafe.bottom);
        instrumentation.runOnMainSync(about::finish);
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
