package com.universalrp.tamilkeyboard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.view.WindowInsets;
import android.graphics.Insets;
import android.os.Build;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.Switch;
import android.os.Bundle;
import android.provider.Settings;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.EditText;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class SetupActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout layout = new LinearLayout(this); layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(20 * getResources().getDisplayMetrics().density); layout.setPadding(pad,pad,pad,pad);
        TextView title = new TextView(this);
        title.setTextSize(20);
        title.setText("தமிழன் விசைப்பலகை · Tamilan Keyboard");
        layout.addView(title);
        layout.setFocusableInTouchMode(true);
        Button enable = new Button(this); enable.setId(R.id.setup_enable); enable.setText("1 · Enable keyboard");
        enable.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))); layout.addView(enable);
        Button select = new Button(this); select.setText("2 · Choose keyboard");
        select.setOnClickListener(v -> ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker()); layout.addView(select);
        EditText practice = new EditText(this); practice.setHint("Try typing here · இங்கே தட்டச்சு செய்க");
        practice.setId(R.id.practice_field); practice.setSingleLine(false); layout.addView(practice);
        addHeightControl(layout);
        addChoice(layout, "Letter size / எழுத்தின் அளவு", "letters", new String[]{"Small", "Normal", "Large", "Extra large"}, 1);
        addChoice(layout, "Keyboard colour / விசைப்பலகை நிறம்", "theme", new String[]{"Light", "Dark", "Blue"}, 0);
        addToggle(layout, "Auto-capitalise English sentence starts", "auto_caps");
        addToggle(layout, "Auto-space after . ! ? at the end of text", "auto_space_punctuation");
        TextView settingsNote = new TextView(this); settingsNote.setText("Changes apply when the keyboard is next opened. Auto-spacing skips numbers and common address-like text; it may not suit every situation. Both typing options are off by default. Bigger letters shrink to fit."); layout.addView(settingsNote);
        TextView privacy = new TextView(this);
        privacy.setText("Offline suggestions are inserted only when tapped. No internet permission or typing-history storage. Suggestions can be inaccurate; see About & guide for privacy and limitations.");
        layout.addView(privacy);
        Button guide = new Button(this); guide.setText("About & guide / அறிமுகம் மற்றும் வழிகாட்டி");
        guide.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("தமிழன் விசைப்பலகை · Tamilan Keyboard 0.7")
            .setMessage("GET STARTED / தொடங்குவது\nEnable Tamilan Keyboard in Android settings, then select it. Android displays a standard warning for third-party keyboards. Use only a keyboard you trust.\nAndroid அமைப்புகளில் விசைப்பலகையை இயக்கி, தேர்ந்தெடுக்கவும்.\n\nTAMIL / தமிழ்\nTap EN / தமிழ் on the top bar. Tap a consonant such as க; its forms appear in the three left columns. Tap கா to replace க. Backspace tries to restore the previous consonant forms. Independent vowels appear when no consonant is active. This is direct Tamil typing, not transliteration.\nதமிழில் ஒரு மெய் எழுத்தைத் தொட்டால் அதன் வடிவங்கள் இடது பக்கத்தில் தோன்றும்.\n\nENGLISH & SYMBOLS\nTap ⇧ once for the next capital; double-tap or long-press for caps lock. Tap again to unlock. ?123 opens symbols; tap the page key to see more. 🌐 opens Android's keyboard chooser, including Google voice typing if installed.\n\nSETTINGS / அமைப்புகள்\nTap ⚙ above the keys. Change height, letter size and colour. Auto caps and auto space are optional and initially off. Auto caps applies to English sentence starts. Auto space may add a space after . ! ? at the end of ordinary text; it skips numbers, address-like text and restricted fields. It is a heuristic and will not suit every situation.\n\nPRIVACY & LIMITS\nThe keyboard has no internet permission and does not save or learn your typing. Suggestions are offline, must be tapped and are disabled in restricted fields. Android still sends what you type to the selected keyboard. Suggestions use uncurated frequency lists and can be wrong or inappropriate; the only grammar hint is a possible repeated word. Review suggestions before using them. No online help or built-in voice typing is included. Some editors limit cursor context and composition.\n\nWord lists are modified selections from wordfreq 3.1.1 by Robyn Speer; see Dictionary sources and licences for attribution and terms.")
            .setPositiveButton("Close / மூடு", null).show());
        layout.addView(guide);
        Button notices = new Button(this); notices.setId(R.id.setup_notices); notices.setText("Dictionary sources and licences");
        notices.setOnClickListener(v -> {
            StringBuilder text = new StringBuilder("Modified word lists from wordfreq 3.1.1 by Robyn Speer. Data: CC BY-SA 4.0, https://creativecommons.org/licenses/by-sa/4.0/\nSource: https://github.com/rspeer/wordfreq\n\n");
            try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open("wordfreq-notices.txt"), StandardCharsets.UTF_8))) {
                String line; while ((line = r.readLine()) != null) text.append(line).append('\n');
            } catch (Exception ignored) { text.append("See project third-party notices."); }
            new AlertDialog.Builder(this).setTitle("Dictionary attribution").setMessage(text.toString()).setPositiveButton("Close", null).show();
        });
        layout.addView(notices);
        ScrollView scroll = new ScrollView(this);
        scroll.setId(R.id.setup_scroll);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.addView(layout);
        // Android 15 enforces edge-to-edge for target SDK 35+. Keep the entire
        // scrollable page, including its first and last controls, out of system
        // bars, cutouts and the IME. Older Android already fits the decor view.
        if (Build.VERSION.SDK_INT >= 35) {
            scroll.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets safe = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                return insets;
            });
        }
        setContentView(scroll);
        scroll.requestApplyInsets();
    }
    private void addToggle(LinearLayout layout, String label, String key) {
        SharedPreferences prefs = KeyboardPreferences.get(this);
        Switch option = new Switch(this); option.setText(label); option.setShowText(false); option.setMinHeight((int)(48 * getResources().getDisplayMetrics().density)); option.setChecked(prefs.getBoolean(key, false));
        option.setOnCheckedChangeListener((button, checked) -> prefs.edit().putBoolean(key, checked).apply());
        layout.addView(option);
    }
    private void addHeightControl(LinearLayout layout) {
        TextView title = new TextView(this); title.setText("Keyboard height / விசைப்பலகை உயரம்"); title.setTextSize(16); layout.addView(title);
        LinearLayout controls = new LinearLayout(this); controls.setOrientation(LinearLayout.HORIZONTAL);
        TextView value = new TextView(this); value.setGravity(android.view.Gravity.CENTER);
        SharedPreferences prefs = KeyboardPreferences.get(this);
        value.setText(KeyboardPreferences.height(prefs) + " dp");
        Button minus = new Button(this); minus.setText("−"); minus.setContentDescription("Decrease keyboard height");
        Button plus = new Button(this); plus.setText("+"); plus.setContentDescription("Increase keyboard height");
        minus.setOnClickListener(v -> value.setText(KeyboardPreferences.changeHeight(prefs, -KeyboardPreferences.HEIGHT_STEP) + " dp"));
        plus.setOnClickListener(v -> value.setText(KeyboardPreferences.changeHeight(prefs, KeyboardPreferences.HEIGHT_STEP) + " dp"));
        controls.addView(minus, new LinearLayout.LayoutParams(0, -2, 1));
        controls.addView(value, new LinearLayout.LayoutParams(0, -2, 2));
        controls.addView(plus, new LinearLayout.LayoutParams(0, -2, 1));
        layout.addView(controls);
    }
    private void addChoice(LinearLayout layout, String label, String key, String[] values, int fallback) {
        TextView title = new TextView(this); title.setText(label); title.setTextSize(16); layout.addView(title);
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        SharedPreferences prefs = KeyboardPreferences.get(this);
        spinner.setSelection(KeyboardPreferences.index(prefs, key, values.length, fallback));
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) { prefs.edit().putInt(key, position).apply(); }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        layout.addView(spinner);
    }
}
