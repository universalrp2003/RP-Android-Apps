package com.universalrp.tamilkeyboard;

import android.graphics.Color;
import android.graphics.Typeface;
import android.inputmethodservice.InputMethodService;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class KeyboardService extends InputMethodService {
    private boolean tamil, symbols, shifted, restricted = true, numericField;
    private int selectionStart = -1, selectionEnd = -1;
    private String composingTamilBase;
    private SuggestionEngine engine;
    private LinearLayout root, suggestionRow;
    private final int background = Color.rgb(225, 230, 238);
    private int dp(int n) { return (int)(getResources().getDisplayMetrics().density * n + .5f); }
    @Override public void onCreate() {
        super.onCreate();
        engine = new SuggestionEngine(load("en.txt"), load("ta.txt"));
    }
    private List<String> load(String name) {
        List<String> result = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open(name), StandardCharsets.UTF_8))) {
            String line; while ((line = r.readLine()) != null) if (!line.isEmpty()) result.add(line);
        } catch (Exception ignored) { /* A missing dictionary must not stop typing. */ }
        return result;
    }
    static boolean restricted(EditorInfo info) {
        if (info == null) return true;
        int type = info.inputType, cls = type & InputType.TYPE_MASK_CLASS, variation = type & InputType.TYPE_MASK_VARIATION;
        if (cls != InputType.TYPE_CLASS_TEXT) return true;
        if ((type & (InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE)) != 0) return true;
        if ((info.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0) return true;
        return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD || variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            || variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS || variation == InputType.TYPE_TEXT_VARIATION_URI
            || variation == InputType.TYPE_TEXT_VARIATION_FILTER;
    }
    @Override public void onStartInput(EditorInfo info, boolean restarting) {
        super.onStartInput(info, restarting);
        composingTamilBase = null;
        restricted = restricted(info);
        int cls = info == null ? 0 : info.inputType & InputType.TYPE_MASK_CLASS;
        numericField = cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE || cls == InputType.TYPE_CLASS_DATETIME;
        symbols = numericField;
        selectionStart = info == null ? -1 : info.initialSelStart;
        selectionEnd = info == null ? -1 : info.initialSelEnd;
        if (root != null) render();
    }
    @Override public View onCreateInputView() {
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        // Keep the bottom key row clear of system navigation / keyboard-picker controls.
        root.setPadding(dp(3),dp(3),dp(3),dp(52)); root.setBackgroundColor(background);
        render(); return root;
    }
    @Override public void onFinishInput() {
        composingTamilBase = null;
        selectionStart = selectionEnd = -1;
        if (suggestionRow != null) suggestionRow.removeAllViews();
        super.onFinishInput();
    }
    @Override public void onUpdateSelection(int oldStart, int oldEnd, int newStart, int newEnd, int candidatesStart, int candidatesEnd) {
        super.onUpdateSelection(oldStart, oldEnd, newStart, newEnd, candidatesStart, candidatesEnd);
        selectionStart = newStart; selectionEnd = newEnd;
        // Only keep the active forms while the editor reports our composing span
        // and the insertion point is at its end. A cursor move or selection ends it.
        if (composingTamilBase != null && (candidatesStart < 0 || candidatesEnd != newEnd || newStart != newEnd)) {
            finishTamilComposition();
            render();
        } else updateSuggestions();
    }
    private Button button(String label, Runnable action) {
        Button b = new Button(this); b.setText(label); b.setTextSize(15); b.setAllCaps(false); b.setPadding(0,0,0,0); b.setMinWidth(0); b.setMinimumWidth(0); b.setMinHeight(0); b.setMinimumHeight(0);
        b.setOnClickListener(v -> action.run()); return b;
    }
    private void add(LinearLayout row, String label, float weight, Runnable action) {
        Button b = button(label, action);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(48), weight); p.setMargins(dp(1),dp(1),dp(1),dp(1)); row.addView(b,p);
    }
    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this); r.setOrientation(LinearLayout.HORIZONTAL); root.addView(r); return r;
    }
    private void keyRow(String[] keys) {
        LinearLayout r = row();
        for (String key : keys) add(r, key, 1, () -> type(key));
    }
    private void render() {
        if (root == null) return;
        root.removeAllViews();
        suggestionRow = new LinearLayout(this); suggestionRow.setGravity(Gravity.CENTER); suggestionRow.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(suggestionRow, new LinearLayout.LayoutParams(-1,dp(42)));
        if (symbols) {
            keyRow(new String[]{"1","2","3","4","5","6","7","8","9","0"});
            keyRow(new String[]{"@","#","₹","%","&","-","+","(",")","/"});
            keyRow(new String[]{"*","\"","'",":",";","!","?","_","=","\\"});
            if (tamil) keyRow(new String[]{"ஃ", "ௐ"});
        } else if (tamil) {
            String[] left = TamilLayout.leftKeys(composingTamilBase);
            for (int i = 0; i < 4; i++) {
                LinearLayout tamilRow = row();
                for (int j = 0; j < 3; j++) {
                    final int index = i * 3 + j;
                    add(tamilRow, left[index], 1, () -> tamilVowel(index));
                }
                for (String consonant : TamilLayout.CONSONANTS[i]) {
                    add(tamilRow, consonant, 1, () -> tamilConsonant(consonant));
                }
            }
        } else {
            keyRow((shifted ? "Q W E R T Y U I O P" : "q w e r t y u i o p").split(" "));
            keyRow((shifted ? "A S D F G H J K L" : "a s d f g h j k l").split(" "));
            keyRow((shifted ? "Z X C V B N M" : "z x c v b n m").split(" "));
        }
        LinearLayout r = row();
        add(r, symbols ? "ABC" : "?123", 1.1f, () -> { finishTamilComposition(); symbols = !symbols; render(); });
        add(r, "🌐", .8f, () -> { finishTamilComposition(); ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker(); });
        if (!symbols && !tamil) add(r,"⇧", .8f, () -> { shifted = !shifted; render(); });
        add(r, tamil ? "தமிழ்" : "EN", 1.2f, () -> { finishTamilComposition(); tamil = !tamil; symbols = false; render(); });
        add(r, ",", .7f, () -> type(","));
        add(r, "space", 3, () -> type(" "));
        add(r, ".", .7f, () -> type("."));
        add(r, "⌫", 1, this::backspace);
        add(r, "↵", 1, this::enter);
        updateSuggestions();
    }
    private void finishTamilComposition() {
        if (composingTamilBase == null) return;
        InputConnection ic = getCurrentInputConnection();
        composingTamilBase = null;
        if (ic != null) ic.finishComposingText();
    }
    private void tamilConsonant(String consonant) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        // Batch the old span finishing and the new one starting so an intermediate
        // selection notification cannot clear the freshly started composition.
        ic.beginBatchEdit();
        try {
            finishTamilComposition();
            // No surrounding text is read, including in sensitive fields.
            if (ic.setComposingText(consonant, 1)) composingTamilBase = consonant;
            else ic.commitText(consonant, 1);
        } finally { ic.endBatchEdit(); }
        render();
    }
    private void tamilVowel(int index) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (composingTamilBase == null) {
            ic.commitText(TamilLayout.VOWELS[index], 1);
        } else {
            String form = TamilLayout.leftKeys(composingTamilBase)[index];
            if (!ic.setComposingText(form, 1)) finishTamilComposition();
        }
        render();
    }
    private void backspace() {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null && composingTamilBase != null) {
            ic.setComposingText("", 1); finishTamilComposition();
        } else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
        render();
    }
    private void type(String s) {
        finishTamilComposition();
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.commitText(s, 1);
        if (shifted && !s.equals(" ")) shifted = false;
        render();
    }
    private void enter() {
        finishTamilComposition();
        InputConnection ic = getCurrentInputConnection(); EditorInfo info = getCurrentInputEditorInfo();
        if (ic == null || info == null) return;
        int action = info.imeOptions & EditorInfo.IME_MASK_ACTION;
        if ((info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0 && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) ic.performEditorAction(action);
        else ic.commitText("\n", 1);
        render();
    }
    private void updateSuggestions() {
        if (suggestionRow == null) return;
        suggestionRow.removeAllViews();
        InputConnection ic = getCurrentInputConnection();
        if (restricted || ic == null || selectionStart < 0 || selectionStart != selectionEnd) { hint("Suggestions off for this field"); return; }
        CharSequence context = ic.getTextBeforeCursor(128, 0);
        if (context == null) { hint("Suggestions unavailable"); return; }
        List<SuggestionEngine.Suggestion> suggestions = engine.suggest(context.toString(), tamil);
        if (suggestions.isEmpty()) { hint(tamil ? "தமிழ் · offline" : "English · offline"); return; }
        for (SuggestionEngine.Suggestion s : suggestions) {
            Button b = button(s.label, () -> apply(s)); b.setTextSize(13);
            suggestionRow.addView(b, new LinearLayout.LayoutParams(0, dp(40), 1));
        }
    }
    private void hint(String text) {
        TextView t = new TextView(this); t.setText(text); t.setTextColor(Color.DKGRAY); t.setGravity(Gravity.CENTER); t.setTypeface(null,Typeface.NORMAL); suggestionRow.addView(t);
    }
    private void apply(SuggestionEngine.Suggestion s) {
        InputConnection ic = getCurrentInputConnection();
        if (restricted || ic == null || selectionStart < 0 || selectionStart != selectionEnd) return;
        CharSequence selected = ic.getSelectedText(0);
        if (selected != null && selected.length() != 0) { updateSuggestions(); return; }
        CharSequence current = ic.getTextBeforeCursor(s.oldText.length(), 0);
        if (current == null || !current.toString().equals(s.oldText)) { updateSuggestions(); return; }
        finishTamilComposition();
        ic.beginBatchEdit();
        try { if (ic.deleteSurroundingText(s.oldText.length(),0)) ic.commitText(s.replacement,1); }
        finally { ic.endBatchEdit(); }
        render();
    }
}
