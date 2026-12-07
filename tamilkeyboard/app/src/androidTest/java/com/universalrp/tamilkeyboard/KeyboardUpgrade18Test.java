package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;
import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * The published 1.5 app is installed first, then the 1.8 candidate over it with the same key.
 *
 * <p>The two halves run in separate instrumentation runs on purpose: the settings are written by
 * the old APK and read back by the new one, so this proves an in-place update keeps the owner's
 * appearance choices instead of resetting them. The baseline is still the published 1.5, so this
 * proves the whole chain a phone goes through: 1.5 → the 1.8 build in one signed install. (1.5
 * already pinned the 1.4 → 1.5 case the same way; KeyboardUpgrade16Test and KeyboardUpgrade17Test
 * record the candidates the owner tried on the phone.)
 */
@RunWith(AndroidJUnit4.class)
public class KeyboardUpgrade18Test {
    private Context context() { return InstrumentationRegistry.getInstrumentation().getTargetContext(); }

    @Test public void prepare15Settings() throws Exception {
        Context c = context();
        assertEquals("1.5", c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName);
        assertTrue(c.getSharedPreferences("keyboard_appearance", 0).edit()
            .putInt("theme", 2).putInt("height_dp", 56).putBoolean("auto_caps", true)
            .putBoolean("auto_space_word_pause", true).putInt("word_space_delay_index", 2).commit());
        assertTrue(c.getSharedPreferences("upgrade_smoke", 0).edit().putString("marker", "preserve-me").commit());
    }

    @Test public void verify18Settings() throws Exception {
        Context c = context();
        assertEquals("1.8", c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName);
        assertEquals(18, c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode);
        var p = c.getSharedPreferences("keyboard_appearance", 0);
        assertEquals(2, p.getInt("theme", -1));
        assertEquals(56, p.getInt("height_dp", -1));
        assertTrue(p.getBoolean("auto_caps", false));
        assertTrue(p.getBoolean("auto_space_word_pause", false));
        assertEquals(2, p.getInt("word_space_delay_index", -1));
        assertEquals("preserve-me", c.getSharedPreferences("upgrade_smoke", 0).getString("marker", ""));
        p.edit().clear().commit();
        c.getSharedPreferences("upgrade_smoke", 0).edit().clear().commit();
    }
}
