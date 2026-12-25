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
import android.widget.SeekBar;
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
        if(getIntent().getBooleanExtra("full_settings",false)) {
            Button done=new Button(this);done.setText("Done • முடிந்தது");
            done.setOnClickListener(v->finish());layout.addView(done);
        }
        layout.setFocusableInTouchMode(true);
        Button enable = new Button(this); enable.setId(R.id.setup_enable); enable.setText("1 · Enable keyboard");
        enable.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))); layout.addView(enable);
        Button select = new Button(this); select.setText("2 · Choose keyboard");
        select.setOnClickListener(v -> ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker()); layout.addView(select);
        EditText practice = new EditText(this); practice.setHint("Try typing here · இங்கே தட்டச்சு செய்க");
        practice.setId(R.id.practice_field); practice.setSingleLine(false); layout.addView(practice);
        addHeightControl(layout);
        addPositionControl(layout);
        addChoice(layout, "Letter size / எழுத்தின் அளவு", "letters", new String[]{"Small", "Normal", "Large", "Extra large"}, 1);
        addChoice(layout, "Keyboard colour / விசைப்பலகை நிறம்", "theme", KeyboardThemes.NAMES, 0);
        addToggle(layout, "Auto-capitalise English sentence starts", "auto_caps");
        addToggle(layout, "Auto-space after . ! ? at the end of text", "auto_space_punctuation");
        TextView settingsNote = new TextView(this); settingsNote.setText("Changes apply when the keyboard is next opened. Auto-spacing skips numbers and common address-like text; it may not suit every situation. Both typing options are off by default. Bigger letters shrink to fit."); layout.addView(settingsNote);
        addChoice(layout,"Spelling / எழுத்துப்பிழை", "correction",new String[]{"Suggestions only", "Smart on Space", "Extended on Space"},0);
        addToggle(layout,"Tanglish on English keys • vanakkam → வணக்கம்", "tanglish");
        addToggle(layout,"Private mode • disable context & suggestions", "private_mode");
        addChoice(layout,"Key vibration • follows system settings", "feedback",new String[]{"Off","Tap","Long press effect"},0);
        addChoice(layout,"Key click", "click",new String[]{"Off","Low","Medium","Full"},0);
        addToggle(layout,"Animate taps", "key_preview");
        addToggle(layout,"More suggestions • include autocomplete fields", "more_suggestions");
        addToggle(layout,"Space after pausing on a complete word", "auto_space_word_pause");
        addChoice(layout,"Word space delay", "word_space_delay_index",new String[]{"0.5 s","1 s","1.8 s","3 s"},1);
        Button manage=new Button(this);manage.setText("Saved words / சேமித்த சொற்கள்");
        manage.setOnClickListener(v->{
            android.widget.EditText edit=new android.widget.EditText(this);
            edit.setHint("One word per line • empty to clear");
            edit.setText(android.text.TextUtils.join("\n",new java.util.TreeSet<>(KeyboardPreferences.get(this).getStringSet("saved",java.util.Collections.emptySet()))));
            new AlertDialog.Builder(this).setTitle("Edit protected words • up to 1000").setView(edit).setNegativeButton("Cancel",null).setPositiveButton("Save",(dialog,which)->{
                java.util.Set<String> words=new java.util.HashSet<>();
                for(String line:edit.getText().toString().split("\n")) {
                    String w=SuggestionEngine.normalized(line.trim());if(w.isEmpty())continue;
                    if(w.length()>32 || !w.codePoints().allMatch(SuggestionEngine::isWord) || words.size()>=1000){android.widget.Toast.makeText(this,"Invalid word or too many words. Nothing changed.",android.widget.Toast.LENGTH_LONG).show();return;}
                    words.add(w);
                }
                KeyboardPreferences.get(this).edit().putStringSet("saved",words).apply();
            }).show();
        });layout.addView(manage);
        TextView privacy = new TextView(this);
        privacy.setText("Space corrections are optional. Immediately press Backspace to undo. + Save stores only chosen words locally. Try ;gm, ;van, ;date, ;time or 123456. No internet permission or typing-history storage. Suggestions can be inaccurate; see About & guide for privacy and limitations.");
        layout.addView(privacy);
        Button guide = new Button(this); guide.setId(R.id.setup_guide); guide.setText("About & guide / அறிமுகம் மற்றும் வழிகாட்டி");
        guide.setOnClickListener(v -> openAbout());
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
        ScreenStyle.apply(layout);
        title.setTextColor(0xff512da8);
        scroll.setBackgroundColor(0xfff3f7ff);
        setContentView(scroll);
        scroll.requestApplyInsets();
        if (state != null) returningFromEnable = state.getBoolean("returning_from_enable", false);
        promptForSelectionAfterInstallOrUpdate();
    }
    private static final int SETUP_PROMPT_VERSION = 11;
    private boolean returningFromEnable;
    private boolean keyboardEnabled() {
        InputMethodManager manager = (InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
        for (android.view.inputmethod.InputMethodInfo method : manager.getEnabledInputMethodList()) {
            if (getPackageName().equals(method.getPackageName()) && KeyboardService.class.getName().equals(method.getServiceName())) return true;
        }
        return false;
    }
    private void promptForSelectionAfterInstallOrUpdate() {
        SharedPreferences state = getSharedPreferences("keyboard_setup", MODE_PRIVATE);
        if (state.getInt("selection_prompt_version", 0) >= SETUP_PROMPT_VERSION) return;
        boolean enabled = keyboardEnabled();
        AlertDialog prompt = new AlertDialog.Builder(this).setTitle("Choose Tamilan Keyboard / விசைப்பலகையைத் தேர்ந்தெடுக்கவும்")
            .setMessage(enabled
                ? "Would you like to select Tamilan Keyboard? Android lets you choose your default keyboard.\nவிசைப்பலகையைத் தேர்ந்தெடுக்க விரும்புகிறீர்களா?"
                : "First enable Tamilan Keyboard in Android settings, then choose it. Android will display its standard keyboard warning.\nமுதலில் Android அமைப்பில் இயக்கி, பின்னர் தேர்ந்தெடுக்கவும்.")
            .setPositiveButton(enabled ? "Choose keyboard / தேர்வு" : "Enable keyboard / இயக்கு", (dialog, which) -> {
                state.edit().putInt("selection_prompt_version", SETUP_PROMPT_VERSION).apply();
                if (enabled) ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker();
                else {
                    returningFromEnable = true;
                    try { startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)); }
                    catch (android.content.ActivityNotFoundException ex) {
                        returningFromEnable = false;
                        android.widget.Toast.makeText(this, "Keyboard settings unavailable", android.widget.Toast.LENGTH_LONG).show();
                    }
                }
            })
            .setNegativeButton("Later / பின்னர்", (dialog, which) -> state.edit().putInt("selection_prompt_version", SETUP_PROMPT_VERSION).apply())
            .setOnCancelListener(dialog -> state.edit().putInt("selection_prompt_version", SETUP_PROMPT_VERSION).apply()).show();
        prompt.getButton(AlertDialog.BUTTON_POSITIVE).setAllCaps(false);
        prompt.getButton(AlertDialog.BUTTON_NEGATIVE).setAllCaps(false);
    }
    @Override protected void onResume() {
        super.onResume();
        if (returningFromEnable) {
            returningFromEnable = false;
            if (keyboardEnabled()) ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker();
        }
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("returning_from_enable", returningFromEnable);
        super.onSaveInstanceState(state);
    }
    private void openAbout() {
        startActivity(new Intent(this, AboutActivity.class));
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
        // Free resize: drag the slider for any exact height; −/+ keep their 2dp steps.
        SeekBar slider = new SeekBar(this);
        slider.setMax(KeyboardPreferences.MAX_HEIGHT - KeyboardPreferences.MIN_HEIGHT);
        slider.setProgress(KeyboardPreferences.height(prefs) - KeyboardPreferences.MIN_HEIGHT);
        slider.setContentDescription("Keyboard height");
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                int current = KeyboardPreferences.MIN_HEIGHT + progress;
                KeyboardPreferences.setHeight(prefs, current);
                value.setText(current + " dp");
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        minus.setOnClickListener(v -> {
            int current = KeyboardPreferences.changeHeight(prefs, -KeyboardPreferences.HEIGHT_STEP);
            value.setText(current + " dp");
            slider.setProgress(current - KeyboardPreferences.MIN_HEIGHT);
        });
        plus.setOnClickListener(v -> {
            int current = KeyboardPreferences.changeHeight(prefs, KeyboardPreferences.HEIGHT_STEP);
            value.setText(current + " dp");
            slider.setProgress(current - KeyboardPreferences.MIN_HEIGHT);
        });
        controls.addView(minus, new LinearLayout.LayoutParams(0, -2, 1));
        controls.addView(slider, new LinearLayout.LayoutParams(0, -2, 2));
        controls.addView(value, new LinearLayout.LayoutParams(0, -2, 1));
        controls.addView(plus, new LinearLayout.LayoutParams(0, -2, 1));
        layout.addView(controls);
    }
    private void addPositionControl(LinearLayout layout) {
        TextView title = new TextView(this); title.setText("Keyboard position / விசைப்பலகை இடம்"); title.setTextSize(16); layout.addView(title);
        SharedPreferences prefs = KeyboardPreferences.get(this);
        int screenDp = (int)(getResources().getDisplayMetrics().heightPixels / getResources().getDisplayMetrics().density);
        int max = KeyboardSizing.bottomOffsetMax(screenDp, KeyboardPreferences.height(prefs), false);
        TextView value = new TextView(this); value.setGravity(android.view.Gravity.CENTER);
        value.setText(positionLabel(KeyboardSizing.clampBottomOffset(KeyboardPreferences.bottomOffset(prefs), max)));
        SeekBar slider = new SeekBar(this);
        slider.setMax(max);
        slider.setProgress(KeyboardSizing.clampBottomOffset(KeyboardPreferences.bottomOffset(prefs), max));
        slider.setContentDescription("Keyboard position, up from the bottom");
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                KeyboardPreferences.setBottomOffset(prefs, progress);
                value.setText(positionLabel(progress));
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        Button reset = new Button(this); reset.setText("Bottom"); reset.setContentDescription("Move the keyboard back to the bottom");
        reset.setOnClickListener(v -> {
            KeyboardPreferences.setBottomOffset(prefs, 0);
            slider.setProgress(0);
            value.setText(positionLabel(0));
        });
        LinearLayout controls = new LinearLayout(this); controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.addView(slider, new LinearLayout.LayoutParams(0, -2, 2));
        controls.addView(value, new LinearLayout.LayoutParams(0, -2, 1));
        controls.addView(reset, new LinearLayout.LayoutParams(0, -2, 1));
        layout.addView(controls);
        TextView note = new TextView(this);
        note.setText("Slide to lift the whole keyboard away from the bottom, or drag the pill at the top centre of the keyboard in portrait. Bottom is the usual place.");
        layout.addView(note);
    }
    private static String positionLabel(int offsetDp) {
        return offsetDp == 0 ? "Bottom" : offsetDp + " dp";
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
