package com.universalrp.tamilkeyboard;
import static org.junit.Assert.*;
import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class KeyboardUpgrade12Test {
    private Context context() { return InstrumentationRegistry.getInstrumentation().getTargetContext(); }
    @Test public void preparePublic11Settings() throws Exception {
        Context c = context();
        assertEquals("1.1", c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName);
        assertTrue(c.getSharedPreferences("keyboard_appearance", 0).edit().putInt("theme", 2).putInt("height_dp", 56).putBoolean("auto_caps", true).commit());
        assertTrue(c.getSharedPreferences("upgrade_smoke", 0).edit().putString("marker", "preserve-me").commit());
    }
    @Test public void prepareCandidate12Settings() throws Exception {
        Context c = context();
        assertEquals("1.2", c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName);
        assertTrue(c.getSharedPreferences("keyboard_appearance", 0).edit().putInt("theme", 2).putInt("height_dp", 56).putBoolean("auto_caps", true).commit());
        assertTrue(c.getSharedPreferences("upgrade_smoke", 0).edit().putString("marker", "preserve-me").commit());
    }
    @Test public void prepareCandidate13Settings() throws Exception {
        Context c = context();
        assertEquals("1.3", c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName);
        assertTrue(c.getSharedPreferences("keyboard_appearance", 0).edit().putInt("theme", 2).putInt("height_dp", 56).putBoolean("auto_caps", true).putBoolean("auto_space_word_pause", true).commit());
        assertTrue(c.getSharedPreferences("upgrade_smoke", 0).edit().putString("marker", "preserve-me").commit());
    }
    @Test public void verifyUpgradeFrom13() throws Exception {
        Context c = context();
        var p = c.getSharedPreferences("keyboard_appearance", 0);
        assertTrue("The owner's enabled word spacing must stay enabled", p.getBoolean("auto_space_word_pause", false));
        assertEquals("New delay defaults to one second", 1, p.getInt("word_space_delay_index", 1));
        verifyUpgradePreservesSettings();
    }
    @Test public void verifyUpgradePreservesSettings() throws Exception {
        Context c = context();
        assertEquals("1.4", c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName);
        var p = c.getSharedPreferences("keyboard_appearance", 0);
        assertEquals(2, p.getInt("theme", -1)); assertEquals(56, p.getInt("height_dp", -1));
        assertTrue(p.getBoolean("auto_caps", false));
        assertEquals("preserve-me", c.getSharedPreferences("upgrade_smoke", 0).getString("marker", ""));
        p.edit().clear().commit(); c.getSharedPreferences("upgrade_smoke", 0).edit().clear().commit();
    }
}
