package com.universalrp.tamilkeyboard;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.HorizontalScrollView;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.SharedPreferences;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.Window;
import android.view.WindowInsetsController;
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
    private boolean tamil, symbols, shifted, capsLock, autoShift, manualShiftOverride;
    private boolean autoCapEnabled, autoSpaceEnabled, restricted = true, suggestionsRestricted = true, numericField, restoreAfterDelete, settingsOpen, calculatorOpen, landscape;
    private boolean backspaceHeld, autoWordSpaceEnabled, drawingOpen;
    private String drawNotice;
    private final Handler wordSpaceHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingWordSpace;
    private int wordSpaceDelayIndex = WordSpaceTiming.DEFAULT_INDEX;
    private final Handler repeatHandler = new Handler(Looper.getMainLooper());
    private final Runnable repeatDelete = new Runnable() {
        @Override public void run() {
            if (!backspaceHeld) return;
            backspace();
            repeatHandler.postDelayed(this, 90);
        }
    };
    private long lastShiftTap;
    private int symbolPage, deleteFrom = -1, keyHeight = 48, fontSize = 18, toolbarHeight = 42, screenDp, bottomPaddingDp;
    private int bottomOffsetDp;
    private int measuredBottomPaddingDp = -1;
    private int keyboardColor = Color.rgb(225, 230, 238), keyColor = Color.WHITE, textColor = Color.BLACK;
    private int selectionStart = -1, selectionEnd = -1;
    private String composingTamilBase;
    private SuggestionEngine engine;
    private LinearLayout root, suggestionRow, toolbarControls;
    private HorizontalScrollView suggestionScroll;
    private DrawPadView drawPad;
    private final CompactCalculator calculator = new CompactCalculator();
        // standalone begin
    private String undoBefore, undoAfter, keep;
    private void resetCorrection() { undoBefore = undoAfter = keep = null; }
    private boolean replaceEnding(InputConnection ic, String old, String value) {
        if (restricted || suggestionsRestricted || selectionStart < 0 || selectionStart != selectionEnd) return false;
        CharSequence after = ic.getTextAfterCursor(1,0), selected = ic.getSelectedText(0);
        CharSequence now = ic.getTextBeforeCursor(128,0);
        if (after == null || after.length()!=0 || selected!=null && selected.length()!=0 || !old.contentEquals(now==null?"":now)) return false;
        int start = old.lastIndexOf(' ', old.length()-2)+1;
        ic.beginBatchEdit();
        try {
            if (!ic.setComposingRegion(selectionStart-old.length()+start,selectionStart)) return false;
            return ic.commitText(value,1);
        } finally { ic.endBatchEdit(); }
    }
    private boolean spaceFix(InputConnection ic) {
        int mode=KeyboardPreferences.get(this).getInt("correction",0);
        if (mode==0 || restricted || suggestionsRestricted || symbols) return false;
        CharSequence text=ic.getTextBeforeCursor(128,0);
        if (text==null || text.length()!=selectionStart) return false;
        String before=text.toString(), word=before.substring(before.lastIndexOf(' ')+1);
        if (before.equals(keep) || !word.equals(SuggestionEngine.normalized(word)) || saved().contains(word)) return false;
        String fix=SmartWords.correct(word,mode==2);
        if (fix==null || !replaceEnding(ic,before,fix+" ")) return false;
        undoBefore=before;
        undoAfter=before.substring(0,before.length()-word.length())+fix+" ";
        return true;
    }
    private java.util.Set<String> saved() {
        return KeyboardPreferences.get(this).getStringSet("saved",java.util.Collections.emptySet());
    }
    private void chip(String label,Runnable action) {
        Button b=button(label,action);
        suggestionRow.addView(b,new LinearLayout.LayoutParams(Math.max(dp(72),(int)b.getPaint().measureText(label)+dp(26)),dp(toolbarHeight-2)));
    }
    private void offer(String old,String value) {
        if (value!=null && !old.equals(value)) chip(value,()->apply(new SuggestionEngine.Suggestion(value,old,value)));
    }
    private void smartBar(String text) {
        String word=SuggestionEngine.lastWord(text), key=SuggestionEngine.normalized(word);
        String token=text.substring(text.lastIndexOf(' ')+1);
        boolean ta=!key.isEmpty() && key.charAt(0)>='஀' && key.charAt(0)<='௿';
        toolbarControls.setVisibility(word.isEmpty()?View.VISIBLE:View.GONE);
        suggestionScroll.scrollTo(0,0);
        if (token.startsWith(";")) offer(token,SmartWords.shortcut(token));
        if (token.matches("[1-9][0-9]{0,8}")) {
            offer(token,"₹"+SmartWords.indian(token));
            offer(token,SmartWords.number(Integer.parseInt(token),false)+" rupees");
            offer(token,SmartWords.number(Integer.parseInt(token),true)+" ரூபாய்");
        }
        if (word.isEmpty()) {
            if (text.endsWith(" ")) {
                for(SuggestionEngine.Suggestion s:engine.suggest(text,tamil)) chip(s.label,()->apply(s));
                String next=SmartWords.next(text);
                if(next!=null) for(String n:next.split("\\|")) chip(n,()->{
                    InputConnection ic=getCurrentInputConnection();
                    if(ic!=null && !suggestionsRestricted && selectionStart==selectionEnd && text.equals(String.valueOf(ic.getTextBeforeCursor(128,0))))type(n);
                });
            }
            quickHeightControls();
            return;
        }
        if (key.length()>32) return;
        for(java.util.Map.Entry<String,String> e:SmartWords.STYLE.entrySet()) {
            if(text.equals(e.getKey()) || text.endsWith(" "+e.getKey())) offer(e.getKey(),e.getValue());
        }
        java.util.Set<String> offers=new java.util.LinkedHashSet<>();
        boolean protectedWord=saved().contains(key);
        if(!protectedWord) offers.add(SmartWords.correct(word,true));
        if (!ta && KeyboardPreferences.get(this).getBoolean("tanglish",false)) {
            offers.add(SmartWords.roman(key));
            if(key.equals("palli")) offers.add("பல்லி");
        }
        for(String personal:saved()) if(personal.startsWith(key) && offers.size()<5) offers.add(personal);
        String emoji=SmartWords.EMOJI.get(key);
        if(emoji!=null) java.util.Collections.addAll(offers,emoji.split(" "));
        for(SuggestionEngine.Suggestion s:engine.suggest(text,ta)) offers.add(s.replacement);
        WordIndex.offer(offers,key,ta,engine);
        if(!protectedWord && (!engine.isCompleteWord(key,ta) && !WordIndex.known(key,ta) || SmartWords.FIX.containsKey(key))) {
            chip("Keep",()->{keep=text; suggestionRow.removeAllViews();hint("Kept ✓");});
            chip("+ Save",()->{
                if(suggestionsRestricted || restricted)return;
                java.util.Set<String> words=new java.util.HashSet<>(saved());
                if(words.size()<1000) {
                    words.add(key);KeyboardPreferences.get(this).edit().putStringSet("saved",words).apply();updateSuggestions();
                } else hint("Dictionary full");
            });
        }
        int count=0;
        for(String candidate:offers) {offer(word,candidate);if(++count==10)break;}
    }

        // standalone end
    private int dp(int n) { return (int)(getResources().getDisplayMetrics().density * n + .5f); }
    @Override public void onCreate() {
        super.onCreate();
        // standalone begin
        WordIndex.start(this);
        // standalone end
        engine = new SuggestionEngine(load("en.txt"), load("ta.txt"));
    }
    private List<String> load(String name) {
        List<String> result = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open(name), StandardCharsets.UTF_8))) {
            String line; while ((line = r.readLine()) != null) if (!line.isEmpty()) result.add(line);
        } catch (Exception ignored) { /* A missing dictionary must not stop typing. */ }
        return result;
    }
    static boolean restricted(EditorInfo info) { return restricted(info, false); }
    static boolean restricted(EditorInfo info, boolean allowMoreSuggestions) {
        if (info == null) return true;
        int type = info.inputType, cls = type & InputType.TYPE_MASK_CLASS, variation = type & InputType.TYPE_MASK_VARIATION;
        if (cls != InputType.TYPE_CLASS_TEXT) return true;
        if (!allowMoreSuggestions && (type & (InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE)) != 0) return true;
        if ((info.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0) return true;
        return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD || variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            || variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS || variation == InputType.TYPE_TEXT_VARIATION_URI
            || (!allowMoreSuggestions && variation == InputType.TYPE_TEXT_VARIATION_FILTER);
    }
    @Override public void onStartInput(EditorInfo info, boolean restarting) {
        // standalone begin
        cancelVoice();
        // standalone end
        super.onStartInput(info, restarting);
        stopBackspace(false); cancelWordSpace();
        composingTamilBase = null; restoreAfterDelete = false; settingsOpen = false; calculatorOpen = false; calculator.clear();
        closeDrawingPad();
        shifted = capsLock = autoShift = manualShiftOverride = false; lastShiftTap = 0;
        restricted = restricted(info);
        // standalone begin
        resetCorrection();
        // standalone end
        suggestionsRestricted = restricted(info, KeyboardPreferences.get(this).getBoolean("more_suggestions", false));
        // standalone begin
        if (KeyboardPreferences.get(this).getBoolean("private_mode",false)) restricted=suggestionsRestricted=true;
        // standalone end
        int cls = info == null ? 0 : info.inputType & InputType.TYPE_MASK_CLASS;
        numericField = cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE || cls == InputType.TYPE_CLASS_DATETIME;
        symbols = numericField; symbolPage = 0;
        selectionStart = info == null ? -1 : info.initialSelStart;
        selectionEnd = info == null ? -1 : info.initialSelEnd;
        refreshAutoShift();
        if (root != null) render();
    }
    @Override public View onCreateInputView() {
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setId(R.id.keyboard_root); root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        measuredBottomPaddingDp = -1;
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                updateMeasuredBottomPadding(insets);
                return insets;
            });
        }
        loadAppearance();
        render(); return root;
    }
    // The standard landscape extract UI hides the app; keep the editor visible.
    @Override public boolean onEvaluateFullscreenMode() { return false; }
    @Override public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        configureNavigationBar();
        loadAppearance();
        if (Build.VERSION.SDK_INT >= 30 && root != null) updateMeasuredBottomPadding(root.getRootWindowInsets());
        refreshAutoShift();
        if (root != null) render();
    }
    @SuppressWarnings("deprecation")
    private void configureNavigationBar() {
        if (getWindow() == null || getWindow().getWindow() == null) return;
        Window window = getWindow().getWindow();
        window.setNavigationBarColor(Color.rgb(28, 35, 48));
        window.getDecorView().setBackgroundColor(Color.rgb(28, 35, 48));
        if (Build.VERSION.SDK_INT >= 29) window.setNavigationBarContrastEnforced(true);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) controller.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
        } else {
            View decor = window.getDecorView();
            decor.setSystemUiVisibility(decor.getSystemUiVisibility() & ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
    }
    private void loadAppearance() {
        SharedPreferences prefs = KeyboardPreferences.get(this);
        autoCapEnabled = prefs.getBoolean("auto_caps", false);
        autoSpaceEnabled = prefs.getBoolean("auto_space_punctuation", false);
        autoWordSpaceEnabled = prefs.getBoolean("auto_space_word_pause", false);
        wordSpaceDelayIndex = WordSpaceTiming.safeIndex(prefs.getInt("word_space_delay_index", WordSpaceTiming.DEFAULT_INDEX));
        int requested = KeyboardPreferences.height(prefs);
        screenDp = (int)(getResources().getDisplayMetrics().heightPixels / getResources().getDisplayMetrics().density);
        landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        // Fallback only, until the measured navigation inset arrives (updateMeasuredBottomPadding):
        // older portrait IME windows already exclude system navigation (gap only); the modern
        // reservation assumes an edge-to-edge window. Measured insets replace this per device —
        // some Redmi IME windows sit above the buttons already, where a fixed reservation left
        // a noticeable double gap (owner-reported, 25 Dec 2026).
        bottomPaddingDp = landscape ? (navigationOnSide() ? 4 : 52)
            : (Build.VERSION.SDK_INT < 30 ? KeyboardSizing.BOTTOM_GAP_DP : 52);
        toolbarHeight = landscape ? 32 : 42;
        keyHeight = landscape ? KeyboardSizing.landscapeHeight(prefs.getInt("landscape_height_dp", 0), requested, screenDp, bottomPaddingDp)
            : KeyboardSizing.portraitHeight(requested, screenDp);
        // Vertical move (25 December 2026): extra space below the keys lifts the whole keyboard.
        // Zero (the default, and what every saved setting had until now) is exactly the tested
        // bottom position, Redmi gap included; the dynamic clamp keeps the top row on screen.
        bottomOffsetDp = KeyboardSizing.clampBottomOffset(
                KeyboardPreferences.bottomOffset(prefs),
                KeyboardSizing.bottomOffsetMax(screenDp, keyHeight, landscape));
        // No side padding: the owner reported "both left and right side have noticeable space",
        // which was these 3 dp margins. Keys now reach both edges of the screen.
        applyBottomPadding();
        fontSize = KeyboardPreferences.LETTERS[KeyboardPreferences.index(prefs, "letters", KeyboardPreferences.LETTERS.length, 1)];
        int theme = KeyboardPreferences.index(prefs, "theme", KeyboardThemes.NAMES.length, 0);
        keyboardColor = KeyboardThemes.BACKGROUNDS[theme];
        keyColor = KeyboardThemes.KEYS[theme];
        textColor = KeyboardThemes.TEXT[theme];
        if (root != null) root.setBackgroundColor(keyboardColor);
    }
    private int effectiveBottomPaddingDp() {
        int base = measuredBottomPaddingDp >= 0 ? measuredBottomPaddingDp : bottomPaddingDp;
        return base + bottomOffsetDp;
    }
    private void applyBottomPadding() {
        if (root != null) root.setPadding(0, dp(3), 0, dp(effectiveBottomPaddingDp()));
    }
    private void updateMeasuredBottomPadding(WindowInsets insets) {
        // Portrait only: landscape keeps its tested reservation (side navigation already
        // yields the small gap; the landscape height math and KeyboardLandscapeTest are
        // built around the fallback). The Redmi double-gap bug is portrait button-nav.
        if (insets == null || Build.VERSION.SDK_INT < 30 || landscape) return;
        int measured = KeyboardSizing.bottomPaddingDp(
                insets.getInsets(WindowInsets.Type.navigationBars()).bottom,
                getResources().getDisplayMetrics().density);
        if (measured != measuredBottomPaddingDp) {
            measuredBottomPaddingDp = measured;
            applyBottomPadding();
        }
    }
    @SuppressWarnings("deprecation")
    private boolean navigationOnSide() {
        WindowManager wm = (WindowManager)getSystemService(WINDOW_SERVICE);
        if (wm == null) return false;
        if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets nav = wm.getMaximumWindowMetrics().getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars());
            return nav.bottom == 0 && (nav.left > 0 || nav.right > 0);
        }
        Point real = new Point(), usable = new Point();
        wm.getDefaultDisplay().getRealSize(real); wm.getDefaultDisplay().getSize(usable);
        return real.x - usable.x > dp(12) && real.y - usable.y < dp(8);
    }
    @Override public void onFinishInputView(boolean finishingInput) {
        // standalone begin
        cancelVoice();
        // standalone end
        stopBackspace(false); cancelWordSpace();
        calculator.clear(); calculatorOpen = false; closeDrawingPad();
        super.onFinishInputView(finishingInput);
    }
    @Override public void onDestroy() {
        // standalone begin
        cancelVoice();
        // standalone end
        cancelWordSpace(); stopBackspace(false);
        // The only picture this keyboard ever wrote is removed with the service.
        DrawPadFiles.clear(this);
        super.onDestroy();
    }
    @Override public void onFinishInput() {
        // standalone begin
        cancelVoice();
        // standalone end
        stopBackspace(false); cancelWordSpace();
        composingTamilBase = null; restoreAfterDelete = false; settingsOpen = false; calculatorOpen = false; calculator.clear();
        closeDrawingPad();
        selectionStart = selectionEnd = -1;
        if (suggestionRow != null) suggestionRow.removeAllViews();
        super.onFinishInput();
        // standalone begin
        resetCorrection();
        // standalone end
    }
    @Override public void onUpdateSelection(int oldStart, int oldEnd, int newStart, int newEnd, int candidatesStart, int candidatesEnd) {
        super.onUpdateSelection(oldStart, oldEnd, newStart, newEnd, candidatesStart, candidatesEnd);
        selectionStart = newStart; selectionEnd = newEnd;
        if (newStart != newEnd) cancelWordSpace();
        boolean shiftChanged = refreshAutoShift();
        if (restoreAfterDelete && newStart == newEnd && newStart >= 0 && newStart < deleteFrom) {
            restoreAfterDelete = false;
            if (restorePreviousTamil(newStart)) { if (!backspaceHeld) render(); return; }
        }
        // Only keep the active forms while the editor reports our composing span
        // and the insertion point is at its end. A cursor move or selection ends it.
        if (composingTamilBase != null && (candidatesStart < 0 || candidatesEnd != newEnd || newStart != newEnd)) {
            finishTamilComposition();
            if (!backspaceHeld) render();
        } else if (shiftChanged && !settingsOpen && !backspaceHeld) render();
        else if (!backspaceHeld) updateSuggestions();
    }
    /** How far the keyboard looks for surrounding text; past this the "all" key gives up quietly. */
    private static final int MAX_CLIPBOARD_SCAN = 20_000;

    /** Tamil ⇄ English. The key that calls this lives on the bottom row, beside ?123. */
    private void toggleLanguage() {
        cancelWordSpace();
        restoreAfterDelete = false;
        finishTamilComposition();
        tamil = !tamil;
        symbols = false;
        shifted = autoShift = manualShiftOverride = false;
        lastShiftTap = 0;
        refreshAutoShift();
        render();
    }
    private Button button(String label, Runnable action) {
        Button b = new FittingKeyButton(this, fontSize, landscape); b.setText(label); b.setTextColor(textColor);
        if (landscape) {
            // Android's default Button background has large internal vertical insets,
            // leaving tiny slivers in compact rows. Draw a full-height key instead.
            GradientDrawable normal = new GradientDrawable(); normal.setColor(keyColor); normal.setCornerRadius(dp(5));
            GradientDrawable pressed = new GradientDrawable(); pressed.setColor(keyboardColor); pressed.setCornerRadius(dp(5));
            StateListDrawable states = new StateListDrawable();
            states.addState(new int[]{android.R.attr.state_pressed}, pressed);
            states.addState(new int[]{}, normal); b.setBackground(states);
        } else b.setBackgroundTintList(ColorStateList.valueOf(keyColor));
        // standalone begin
        b.setSoundEffectsEnabled(false);
        b.setOnClickListener(v -> {
            SharedPreferences prefs=KeyboardPreferences.get(this);
            int h=prefs.getInt("feedback",0);
            if(h>0) v.performHapticFeedback(h==1?android.view.HapticFeedbackConstants.KEYBOARD_TAP:android.view.HapticFeedbackConstants.LONG_PRESS);
            int volume=prefs.getInt("click",0);
            if(volume>0) getSystemService(android.media.AudioManager.class).playSoundEffect(android.media.AudioManager.FX_KEY_CLICK,volume/3f);
            if(!restricted && label.length()<=3 && prefs.getBoolean("key_preview",false)) {
                v.animate().scaleX(1.15f).scaleY(1.15f).setDuration(50).withEndAction(()->v.animate().scaleX(1).scaleY(1).setDuration(60));
            }
            action.run();
        });return b;
        // standalone end
        /* embedded begin
        b.setOnClickListener(v -> action.run()); return b;
        embedded end */
    }
    private Button add(LinearLayout row, String label, float weight, Runnable action) {
        Button b = button(label, action);
        // Keep the existing total row height, but give the key the former margin area
        // as well. Adjacent key views now meet without overlapping, so touches in the
        // visual gaps land on the nearest cell instead of disappearing. The normal
        // Button background still draws its own inset; no extra keyboard height is used.
        LinearLayout.LayoutParams p;
        if (settingsOpen || calculatorOpen) {
            p = new LinearLayout.LayoutParams(0, dp(keyHeight), weight);
            p.setMargins(dp(1), dp(1), dp(1), dp(1));
        } else {
            p = new LinearLayout.LayoutParams(0, dp(keyHeight) + 2 * dp(1), weight);
        }
        row.addView(b, p);
        // Hold any key for the text menu: Select all, Copy, Cut, Paste. The owner asked for these
        // after finding that holding a key did nothing. Backspace replaces this listener below with
        // its own hold-to-delete one, which is unaffected.
        b.setOnLongClickListener(view -> { showTextMenu(); return true; });
        return b;
    }

    /**
     * The menu a long press opens: what the system offers when you hold text, but drawn by this
     * keyboard because the chat's editor is a custom buffer with no ActionMode of its own.
     *
     * <p>Each entry is shown only when it can do something — Copy needs a selection, Select all
     * needs any text, Paste needs a readable clipboard — so the menu never shows a dead key. The
     * clipboard is read when the menu opens and never kept.
     */
    private void showTextMenu() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence selected = null;
        boolean hasText = false;
        try {
            selected = ic.getSelectedText(0);
            CharSequence before = ic.getTextBeforeCursor(1, 0);
            CharSequence after = ic.getTextAfterCursor(1, 0);
            hasText = (before != null && before.length() > 0) || (after != null && after.length() > 0)
                    || (selected != null && selected.length() > 0);
        } catch (RuntimeException ignored) {
            // An editor that cannot answer still gets Paste.
        }
        boolean hasSelection = selected != null && selected.length() > 0;
        CharSequence clip = clipboardText();
        final CharSequence selection = selected;

        LinearLayout menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.HORIZONTAL);
        menu.setBackgroundColor(keyboardColor);
        menu.setPadding(dp(3), dp(3), dp(3), dp(3));
        final android.widget.PopupWindow[] holder = new android.widget.PopupWindow[1];
        Runnable close = () -> { if (holder[0] != null) holder[0].dismiss(); };

        for (String action : ClipboardText.actions(hasSelection, hasText)) {
            String label;
            Runnable run;
            if ("paste".equals(action)) {
                // A clip that is not text cannot be pasted, so the key is shown but inert.
                if (!ClipboardText.isPasteable(clip)) continue;
                label = "Paste";
                run = () -> {
                    InputConnection target = getCurrentInputConnection();
                    if (target != null) target.commitText(clip, 1);
                };
            } else {
                label = "all".equals(action) ? "Select all" : ("copy".equals(action) ? "Copy" : "Cut");
                run = () -> runClipboardAction(action, selection);
            }
            Button key = button(label, () -> { close.run(); run.run(); });
            key.setContentDescription(label);
            menu.addView(key, new LinearLayout.LayoutParams(0, dp(toolbarHeight + 8), 1f));
        }
        if (menu.getChildCount() == 0) return;

        android.widget.PopupWindow popup = new android.widget.PopupWindow(
                menu, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, true);
        popup.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        holder[0] = popup;
        popup.showAtLocation(root == null ? menu : root, Gravity.BOTTOM, 0, 0);
    }
    private void addBackspace(LinearLayout row, float weight) {
        Button key = add(row, "⌫", weight, this::backspace);
        key.setContentDescription("Backspace; hold to delete repeatedly");
        key.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    backspaceHeld = true;
                    view.setPressed(true);
                    backspace();
                    repeatHandler.postDelayed(repeatDelete, 450);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (event.getX() < 0 || event.getY() < 0 || event.getX() >= view.getWidth() || event.getY() >= view.getHeight()) {
                        view.setPressed(false); stopBackspace(true);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.setPressed(false); stopBackspace(true); return true;
                default: return true;
            }
        });
    }
    private void stopBackspace(boolean redraw) {
        boolean wasHeld = backspaceHeld;
        backspaceHeld = false;
        repeatHandler.removeCallbacks(repeatDelete);
        if (redraw && wasHeld) render();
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
        if (settingsOpen) { renderSettings(); return; }
        if (calculatorOpen) { renderCalculator(); return; }
        if (drawingOpen) { renderDrawPad(); return; }
        // standalone begin
        // Free vertical move (portrait): drag the pill at the top centre to lift the whole
        // keyboard. The embedded copy has no spare room for a handle row, so it keeps only the
        // Position slider in settings.
        if (!landscape) root.addView(moveHandle(), new LinearLayout.LayoutParams(-1, dp(18)));
        // standalone end
        LinearLayout toolbar = new LinearLayout(this); toolbar.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, dp(toolbarHeight)));
        toolbarControls = new LinearLayout(this); toolbarControls.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.addView(toolbarControls, new LinearLayout.LayoutParams(-2, -1));
        // 6 December 2026, the owner's correction: "you removed keyboard switch globe, it need to
        // be placed keyboard top left first place before pencil". Android's own keyboard chooser
        // is back, first in the row, and the pencil follows it.
        Button globe = button(KeyLayoutPolicy.IME_PICKER_LABEL, this::chooseKeyboard);
        globe.setContentDescription("Switch keyboard");
        toolbarControls.addView(globe, new LinearLayout.LayoutParams(dp(38), dp(toolbarHeight - 2)));
        // The only pencil on the keyboard: the bottom-row one was removed on 6 December 2026
        // ("remove bottom pencil completely because pencil key already there in top left").
        Button draw = button(KeyLayoutPolicy.DRAW_KEY_LABEL, this::openDrawingPad);
        draw.setContentDescription(KeyLayoutPolicy.TOOLBAR_DRAW_KEY_DESCRIPTION);
        toolbarControls.addView(draw, new LinearLayout.LayoutParams(dp(38), dp(toolbarHeight - 2)));
        Button calc = button("▦", () -> { cancelWordSpace(); finishTamilComposition(); restoreAfterDelete = false; calculator.clear(); calculatorOpen = true; render(); });
        calc.setContentDescription("Calculator / கணிப்பான்"); toolbarControls.addView(calc, new LinearLayout.LayoutParams(dp(38), dp(toolbarHeight - 2)));
        Button settings = button("⚙", () -> { cancelWordSpace(); finishTamilComposition(); restoreAfterDelete = false; settingsOpen = true; render(); });
        settings.setContentDescription("Keyboard settings"); toolbarControls.addView(settings, new LinearLayout.LayoutParams(dp(38), dp(toolbarHeight - 2)));
        suggestionRow = new LinearLayout(this); suggestionRow.setGravity(Gravity.CENTER); suggestionRow.setOrientation(LinearLayout.HORIZONTAL);
        suggestionScroll = new HorizontalScrollView(this); suggestionScroll.setHorizontalScrollBarEnabled(false); suggestionScroll.setFillViewport(true);
        suggestionScroll.addView(suggestionRow, new android.widget.FrameLayout.LayoutParams(-2, -1));
        toolbar.addView(suggestionScroll, new LinearLayout.LayoutParams(0, dp(toolbarHeight), 1));
        // standalone begin
        EditorInfo field = getCurrentInputEditorInfo();
        if (numericField && field != null) {
            int kind = field.inputType & InputType.TYPE_MASK_CLASS;
            if (kind == InputType.TYPE_CLASS_NUMBER || kind == InputType.TYPE_CLASS_PHONE) {
                renderNumberPad(field.inputType, kind == InputType.TYPE_CLASS_PHONE);
                return;
            }
        }
        // standalone end
        // ?123 shows ABC only while the symbol pages are open, so the symbols key is not called
        // "ABC" on the normal letter layout. It moved to the bottom row's first position when the
        // draw-pad key took the old language place.
        if (symbols) {
            String[][] page = SymbolLayout.PAGES[symbolPage];
            for (int i = 0; i < page.length - 1; i++) keyRow(page[i]);
            LinearLayout sr = row();
            Button nextPage = add(sr, SymbolLayout.PAGE_LABELS[symbolPage], 1.4f, () -> { symbolPage = (symbolPage + 1) % SymbolLayout.PAGES.length; render(); });
            nextPage.setContentDescription("Next symbols or emoji page");
            for (String mark : page[page.length - 1]) add(sr, mark, 1, () -> type(mark));
            addBackspace(sr, 1.4f);
            if (tamil && symbolPage != 3) keyRow(new String[]{"ஃ", "ௐ", "ஶ"});
        } else if (tamil) {
            String[] left = TamilLayout.leftKeys(composingTamilBase);
            for (int i = 0; i < 4; i++) {
                LinearLayout tamilRow = row();
                for (int j = 0; j < 3; j++) {
                    final int index = i * 3 + j;
                    add(tamilRow, left[index], 1, () -> tamilVowel(index));
                }
                for (int j = 0; j < TamilLayout.CONSONANTS[i].length; j++) {
                    String consonant = TamilLayout.CONSONANTS[i][j];
                    if (i == 3 && j == 5) addBackspace(tamilRow, 1);
                    else add(tamilRow, consonant, 1, () -> tamilConsonant(consonant));
                }
            }
        } else {
            keyRow(new String[]{"1","2","3","4","5","6","7","8","9","0"});
            keyRow((upperCase() ? "Q W E R T Y U I O P" : "q w e r t y u i o p").split(" "));
            keyRow((upperCase() ? "A S D F G H J K L" : "a s d f g h j k l").split(" "));
            LinearLayout letters = row();
            Button shift = add(letters, capsLock ? "⇪" : "⇧", 1.4f, this::pressShift);
            shift.setContentDescription(capsLock ? "Caps lock on; tap to turn off" : "Shift; tap for one capital, double tap or long press for caps lock");
            shift.setOnLongClickListener(v -> { capsLock = true; shifted = autoShift = false; manualShiftOverride = true; lastShiftTap = 0; render(); return true; });
            for (String letter : (upperCase() ? "Z X C V B N M" : "z x c v b n m").split(" ")) add(letters, letter, 1, () -> type(letter));
            addBackspace(letters, 1.4f);
        }
        LinearLayout r = row();
        // 7 December 2026, the third correction after using 1.8 on the phone: the two keys had been
        // left next to each other instead of exchanged — "Still தமிழ் /EN button and ?123 on same
        // placed i asked swap the keys place". So ?123 takes the far-left key and the language
        // switch sits immediately to its right: ?123 · தமிழ் · , · space · . · ↵, with no
        // bottom-row pencil (the toolbar keeps the only one).
        // KeyLayoutPolicy owns that order so it is written once and tested, not re-typed here.
        Button symbolsKey = add(r, symbols ? "ABC" : "?123", 1.1f, () -> { cancelWordSpace(); restoreAfterDelete = false; finishTamilComposition(); symbols = !symbols; symbolPage = 0; lastShiftTap = 0; refreshAutoShift(); render(); });
        symbolsKey.setContentDescription(symbols ? "Letters" : "Numbers and symbols");
        Button languageKey = add(r, KeyLayoutPolicy.languageLabel(tamil), 1.1f, this::toggleLanguage);
        languageKey.setContentDescription("Switch Tamil and English");
        add(r, ",", .75f, () -> type(","));
        add(r, "space", 5.2f, () -> type(" "));
        add(r, ".", .75f, () -> type("."));
        Button enterKey = add(r, "↵", 1.8f, this::enter);
        enterKey.setContentDescription("Enter");
        updateSuggestions();
    }
        // standalone begin
    private void renderNumberPad(int type, boolean phone) {
        boolean decimal = !phone && (type & InputType.TYPE_NUMBER_FLAG_DECIMAL) != 0;
        boolean signed = !phone && (type & InputType.TYPE_NUMBER_FLAG_SIGNED) != 0;
        for (int line = 0; line < 4; line++) {
            LinearLayout keys = row();
            if (line < 3) {
                for (int column = 1; column <= 3; column++) {
                    String digit = Integer.toString(3 * line + column);
                    add(keys, digit, 1, () -> type(digit));
                }
            } else {
                addBackspace(keys, 1);
                add(keys, "0", 1, () -> type("0"));
                add(keys, "↵", 1, this::enter).setContentDescription("Enter");
            }
            if (phone || decimal || signed) {
                String extra = phone ? new String[]{"+", "*", "#", ","}[line]
                    : line == 1 && signed ? "-" : line == 2 && decimal ? "." : "";
                Button key = add(keys, extra, .75f, () -> type(extra));
                if (extra.isEmpty()) key.setVisibility(View.INVISIBLE);
            }
            for (int i = 0; i < keys.getChildCount(); i++) {
                Button key = (Button) keys.getChildAt(i);
                key.getLayoutParams().height = dp(landscape ? keyHeight + 2 : Math.max(56, keyHeight + 10));
                key.setTextSize(landscape ? Math.min(20, keyHeight * .55f) : 26);
            }
        }
        updateSuggestions();
    }
        // standalone end
    private void changeHeight(int amount) {
        SharedPreferences prefs = KeyboardPreferences.get(this);
        if (landscape) {
            int value = Math.max(12, Math.min(KeyboardSizing.landscapeMax(screenDp, effectiveBottomPaddingDp()), keyHeight + amount));
            prefs.edit().putInt("landscape_height_dp", value).apply();
        } else KeyboardPreferences.changeHeight(prefs, amount);
        loadAppearance(); render();
    }

    /** Saves an exact key height from a slider, clamped to the same ranges the −/+ buttons use. */
    private void applyHeightValue(int value) {
        SharedPreferences prefs = KeyboardPreferences.get(this);
        if (landscape) {
            int clamped = Math.max(12, Math.min(
                    KeyboardSizing.landscapeMax(screenDp, effectiveBottomPaddingDp()), value));
            prefs.edit().putInt("landscape_height_dp", clamped).apply();
        } else KeyboardPreferences.setHeight(prefs, value);
    }

    private int heightRangeMin() { return landscape ? 12 : KeyboardPreferences.MIN_HEIGHT; }

    private int heightRangeMax() {
        return landscape ? KeyboardSizing.landscapeMax(screenDp, effectiveBottomPaddingDp())
                : KeyboardPreferences.MAX_HEIGHT;
    }

    private int currentHeightValue() {
        int value = landscape ? keyHeight : KeyboardPreferences.height(KeyboardPreferences.get(this));
        return Math.max(heightRangeMin(), Math.min(heightRangeMax(), value));
    }

    /**
     * The free-resize slider (25 December 2026): continuous 1dp steps between the same ends the
     * −/+ buttons reach. Dragging saves the value and updates the label live, but the keys are
     * only rebuilt when the finger lifts — rebuilding mid-drag would destroy the slider under it.
     */
    private android.widget.SeekBar heightSlider(TextView valueLabel) {
        int min = heightRangeMin(), max = Math.max(min, heightRangeMax());
        android.widget.SeekBar slider = new android.widget.SeekBar(this);
        slider.setMax(max - min);
        slider.setProgress(currentHeightValue() - min);
        // Not "Keyboard height": that phrase is a substring of the +/- buttons' descriptions
        // ("Increase keyboard height"), which would let description searches land on this slider
        // instead of those buttons (found by the API 35 emulator test, 25 December 2026).
        slider.setContentDescription(landscape ? "Resize landscape keyboard" : "Resize keyboard");
        slider.setMinimumWidth(0);
        slider.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                int value = min + progress;
                applyHeightValue(value);
                if (valueLabel != null) valueLabel.setText(value + " dp");
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar bar) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar bar) {
                loadAppearance();
                render();
            }
        });
        return slider;
    }

    /** The move-up slider: previews instantly with padding alone, rebuilds only on release. */
    private android.widget.SeekBar positionSlider(TextView valueLabel) {
        int max = KeyboardSizing.bottomOffsetMax(screenDp, keyHeight, landscape);
        final SharedPreferences prefs = KeyboardPreferences.get(this);
        android.widget.SeekBar slider = new android.widget.SeekBar(this);
        slider.setMax(max);
        slider.setProgress(KeyboardSizing.clampBottomOffset(bottomOffsetDp, max));
        slider.setContentDescription("Keyboard position, up from the bottom");
        slider.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                KeyboardPreferences.setBottomOffset(prefs, progress);
                bottomOffsetDp = KeyboardSizing.clampBottomOffset(progress, max);
                applyBottomPadding();
                if (valueLabel != null) valueLabel.setText(progress == 0 ? "Bottom" : progress + " dp");
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar bar) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar bar) {
                loadAppearance();
                render();
            }
        });
        return slider;
    }

    /**
     * The little pill at the top centre of the keyboard (portrait): drag up or down to move the
     * whole keyboard. Padding alone previews the move while the finger is down — nothing is
     * rebuilt, so the touch is never lost — and the choice is saved on release. Landscape keeps
     * the Position slider only, because its short screen has no spare height for a handle row.
     */
    private View moveHandle() {
        LinearLayout holder = new LinearLayout(this);
        holder.setGravity(Gravity.CENTER);
        View pill = new View(this);
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor((textColor & 0xffffff) | 0x66000000);
        pill.setBackground(shape);
        pill.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(5)));
        holder.addView(pill);
        holder.setContentDescription("Drag to move the keyboard up or down");
        final float[] startY = {0f};
        final int[] startOffset = {0};
        final boolean[] dragging = {false};
        holder.setOnTouchListener((view, event) -> {
            float density = getResources().getDisplayMetrics().density;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    startY[0] = event.getRawY();
                    startOffset[0] = bottomOffsetDp;
                    dragging[0] = true;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!dragging[0]) return true;
                    int movedDp = Math.round((startY[0] - event.getRawY()) / density);
                    int max = KeyboardSizing.bottomOffsetMax(screenDp, keyHeight, landscape);
                    bottomOffsetDp = KeyboardSizing.clampBottomOffset(startOffset[0] + movedDp, max);
                    applyBottomPadding();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (dragging[0]) {
                        dragging[0] = false;
                        KeyboardPreferences.setBottomOffset(KeyboardPreferences.get(this), bottomOffsetDp);
                        loadAppearance();
                    }
                    return true;
                default:
                    return false;
            }
        });
        return holder;
    }
    /**
     * The drawing pad, full width. Tool pages replace the header instead of resizing the paper.
     */
    private int drawPage, tip = 3;
    private boolean expandedPad;
    private long clearDeadline;

    private void drawPage(int page) {
        drawPage = page;
        drawNotice = null;
        render();
    }

    private void padKey(LinearLayout bar, String name, Runnable action) {
        Button key = button(name, action);
        bar.addView(key, new LinearLayout.LayoutParams(0, -1, 1));
    }

    private void drawTools(LinearLayout bar) {
        padKey(bar, "‹", () -> drawPage(drawPage == 1 ? 0 : 1));
        if (drawPage == 1) {
            padKey(bar, tamil ? "நிறம்" : "Color", () -> drawPage(2));
            padKey(bar, tamil ? "அளவு" : "Tip", () -> drawPage(3));
            padKey(bar, tamil ? "வடிவம்" : "Shape", () -> drawPage(4));
            padKey(bar, drawPad.tool == DrawPadView.Tool.ERASER ? "Pen" : "Erase", () -> {
                drawPad.tool = drawPad.tool == DrawPadView.Tool.ERASER ? DrawPadView.Tool.PEN : DrawPadView.Tool.ERASER;
                drawPage(0);
            });
            padKey(bar, "Redo", () -> drawPad.redo());
            padKey(bar, "More", () -> drawPage(5));
        } else if (drawPage == 2) {
            int[] colors = {0xff101010,0xffdc2638,0xff2061ed,0xff139846,0xffffca14,0xffff7212,0xff9136be,0xff904322};
            String[] names = {"Black", "Red", "Blue", "Green", "Yellow", "Orange", "Purple", "Brown"};
            for (int i = 0; i < colors.length; i++) {
                int color = colors[i];
                Button swatch = button("●", () -> selectInk(color));
                swatch.setTextColor(color);
                swatch.setBackgroundColor(0xffeeeeee);
                swatch.setContentDescription(names[i]);
                bar.addView(swatch, new LinearLayout.LayoutParams(0, -1, 1));
            }
            padKey(bar, "+", () -> drawPage(6));
        } else if (drawPage == 3) {
            android.widget.SeekBar slider = new android.widget.SeekBar(this);
            slider.setContentDescription("Tip size");
            slider.setMax(23);
            slider.setProgress(tip - 1);
            bar.addView(slider, new LinearLayout.LayoutParams(0, -1, 4));
            View preview = new View(this) {
                @Override protected void onDraw(android.graphics.Canvas canvas) {
                    android.graphics.Paint paint = new android.graphics.Paint(1);
                    paint.setColor(drawPad == null ? 0xff000000 : drawPad.color);
                    canvas.drawCircle(getWidth()/2f, getHeight()/2f, dp(tip)/2f, paint);
                }
            };
            preview.setBackgroundColor(0xffffffff);
            bar.addView(preview, new LinearLayout.LayoutParams(dp(36), -1));
            padKey(bar, "✓", () -> drawPage(0));
            slider.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(android.widget.SeekBar v, int value, boolean user) {
                    tip = value + 1;
                    drawPad.setStrokeWidthPx(dp(tip));
                    preview.invalidate();
                }
                public void onStartTrackingTouch(android.widget.SeekBar v) {}
                public void onStopTrackingTouch(android.widget.SeekBar v) {}
            });
        } else if (drawPage == 4) {
            String[] icons = {"✎", "⌫", "╱", "▭", "⬭", "➜", "△", "□", "○"};
            for (DrawPadView.Tool tool : DrawPadView.Tool.values()) {
                padKey(bar, icons[tool.ordinal()], () -> { drawPad.tool = tool; drawPage(0); });
                bar.getChildAt(bar.getChildCount()-1).setContentDescription(tool.name());
            }
        } else if (drawPage == 5) {
            for (String action : new String[]{"Save", "Copy", "Share"}) {
                padKey(bar, action, () -> {
                    drawPage = 0;
                    drawNotice = DrawPadActions.explicit(this, padBitmap(),
                            action.equals("Save") ? "Save the drawing to Pictures" : action.equals("Copy") ? "Copy" : "Share the drawing",
                            getCurrentInputConnection(), getCurrentInputEditorInfo());
                    render();
                });
            }
        } else {
            // Three channel sliders work inside the IME window without opening an activity.
            Button sample = button("✓", () -> {});
            sample.setBackgroundColor(drawPad.color);
            int[] rgb = {drawPad.color};
            for (int shift : new int[]{16, 8, 0}) {
                android.widget.SeekBar channel = new android.widget.SeekBar(this);
                channel.setMax(255);
                channel.setProgress((rgb[0] >> shift) & 255);
                channel.setContentDescription(shift == 16 ? "Red" : shift == 8 ? "Green" : "Blue");
                channel.setProgressTintList(ColorStateList.valueOf(0xff000000 | (255 << shift)));
                channel.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                    public void onProgressChanged(android.widget.SeekBar v, int value, boolean user) {
                        rgb[0] = (rgb[0] & ~(255 << shift)) | (value << shift);
                        sample.setBackgroundColor(rgb[0]);
                    }
                    public void onStartTrackingTouch(android.widget.SeekBar v) {}
                    public void onStopTrackingTouch(android.widget.SeekBar v) {}
                });
                bar.addView(channel, new LinearLayout.LayoutParams(0, -1, 2));
            }
            sample.setOnClickListener(v -> selectInk(rgb[0]));
            bar.addView(sample, new LinearLayout.LayoutParams(0, -1, 1));
        }
    }

    private void selectInk(int color) {
        drawPad.color = color;
        if (drawPad.tool == DrawPadView.Tool.ERASER) drawPad.tool = DrawPadView.Tool.PEN;
        drawPage(0);
    }

    private void renderDrawPad() {
        suggestionRow = null;
        toolbarControls = null;
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(header, new LinearLayout.LayoutParams(-1, dp(toolbarHeight)));
        // 7 December 2026, after using 1.9 on the phone: "move globe and keyboard switch to full left
        // its blocking paste to send text". The two keys move to the very left, so the status line —
        // which is where "Drawing copied — paste it in WhatsApp" appears — has the whole right side
        // and cannot be covered. The keys also move ahead of the ✎ Draw title for the same reason.
        Button backToKeys = button("⌨", () -> { closeDrawingPad(); render(); });
        backToKeys.setContentDescription("Back to the letter keys");
        header.addView(backToKeys, new LinearLayout.LayoutParams(dp(38), dp(toolbarHeight - 2)));
        Button switchKeyboard = button(KeyLayoutPolicy.IME_PICKER_LABEL, this::chooseKeyboard);
        switchKeyboard.setContentDescription("Switch keyboard");
        header.addView(switchKeyboard, new LinearLayout.LayoutParams(dp(38), dp(toolbarHeight - 2)));
        Button palette = button(tamil ? "கருவி" : "Tools", () -> drawPage(1));
        palette.setContentDescription("Drawing tools");
        header.addView(palette, new LinearLayout.LayoutParams(dp(58), -1));
        Button expand = button(expandedPad ? "−" : "⛶", () -> { expandedPad = !expandedPad; render(); });
        expand.setContentDescription(expandedPad ? "Restore drawing size" : "Expand drawing area");
        header.addView(expand, new LinearLayout.LayoutParams(dp(40), -1));
        // The status line is the only place a result is reported, so it gets its own width and is
        // allowed two lines: "Drawing copied — paste it in WhatsApp to send it" must be readable.
        TextView notice = new TextView(this);
        notice.setText(drawNotice == null ? "Draw, then tap Send" : drawNotice);
        notice.setTextColor(textColor);
        notice.setAlpha(.9f);
        notice.setMaxLines(2);
        notice.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        header.addView(notice, new LinearLayout.LayoutParams(0, -1, 3.4f));

        if (drawPad == null) {
            drawPad = new DrawPadView(this);
            drawPad.setStrokeWidthPx(dp(tip));
        } else if (drawPad.getParent() instanceof android.view.ViewGroup) {
            // Reused so a status line ("Drawing copied…") cannot erase what was drawn.
            ((android.view.ViewGroup) drawPad.getParent()).removeView(drawPad);
        }
        drawPad.setContentDescription("Drawing pad. Draw with your finger; the drawing is not recognised as text.");
        if (drawPage != 0) {
            header.removeAllViews();
            drawTools(header);
        } else if (drawNotice == null) {
            notice.setText(drawPad.tool.name() + " · " + tip + " dp");
            android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
            dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            dot.setColor(drawPad.color);
            dot.setStroke(dp(1), textColor);
            dot.setBounds(0, 0, dp(16), dp(16));
            notice.setCompoundDrawables(dot, null, null, null);
        }
        // 8 December 2026: "drawing size is very small ... show at 75% screen size". The whole pad
        // panel (header + paper + tools + IME insets) now owns three quarters of the screen. The
        // paper takes what is left after the controls, so Undo/Clear/Send/Paste never get pushed
        // off-screen. This is deliberately independent of the saved letter-key height.
        int panelHeight = KeyboardSizing.drawPadPanelHeight(
                getResources().getDisplayMetrics().heightPixels);
        if (expandedPad) panelHeight = Math.round(getResources().getDisplayMetrics().heightPixels * .94f);
        int chromeHeight = dp(3 + effectiveBottomPaddingDp()) + dp(toolbarHeight)
                + dp(3 + 1) + dp(keyHeight) + 2 * dp(1)
                + dp(keyHeight) + 2 * dp(1);
        int padHeight = KeyboardSizing.drawPadHeight(panelHeight, chromeHeight);
        LinearLayout padHolder = new LinearLayout(this);
        padHolder.setPadding(dp(3), dp(3), dp(3), dp(1));
        padHolder.addView(drawPad, new LinearLayout.LayoutParams(-1, padHeight));
        root.addView(padHolder, new LinearLayout.LayoutParams(-1, -2));

        // The tools row: Undo and Clear are kept, then Send takes the rest of the width. Find them
        // with addTool() rather than add(): add() paints normal keys and these are labelled.
        LinearLayout tools = new LinearLayout(this);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(tools, new LinearLayout.LayoutParams(-1, dp(keyHeight) + 2 * dp(1)));
        Button undo = button("Undo", () -> { if (drawPad != null) drawPad.undo(); });
        undo.setContentDescription("Undo the last stroke");
        // The pad's buttons are the only way back to typing or to another keyboard while it is
        // open, so they are named for screen readers as well as drawn.
        tools.addView(undo, new LinearLayout.LayoutParams(0, -1, 1f));
        Button clear = button("Clear", () -> {
            long now = android.os.SystemClock.elapsedRealtime();
            if (drawPad != null && !drawPad.isEmpty() && now > clearDeadline) {
                clearDeadline = now + 3000;
                drawPage = 0;
                drawNotice = tamil ? "மீண்டும் Clear அழுத்தவும்" : "Tap Clear again to erase";
            } else {
                drawPad.clear();
                clearDeadline = 0;
                drawNotice = null;
            }
            render();
        });
        clear.setContentDescription("Clear the drawing");
        tools.addView(clear, new LinearLayout.LayoutParams(0, -1, 1f));
        Button send = button("Send", this::sendDrawing);
        send.setContentDescription("Send the drawing to the chat");
        tools.addView(send, new LinearLayout.LayoutParams(0, -1, 2.2f));
        // 7 December 2026: "Near send also give paste button so it will paste instead if not working
        // send." Paste is the route a chat that refuses pictures can always take, so it sits beside
        // Send rather than being something the status line has to explain.
        Button paste = button("Paste", this::pasteDrawing);
        paste.setContentDescription("Paste the drawing into the message box");
        tools.addView(paste, new LinearLayout.LayoutParams(0, -1, 1.5f));
        // 25 December 2026: "Some phones the pencil picture paste not working maybe you give save
        // and share ... option so whose mobile not working paste and send they will use". On some
        // phones neither Send nor Paste can hand the picture to the chat, so Save (into Pictures,
        // then attach it like any photo) and Share (Android's chooser) sit on their own visible
        // row under Send/Paste instead of hiding in Tools → More.
        LinearLayout fallback = new LinearLayout(this);
        fallback.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(fallback, new LinearLayout.LayoutParams(-1, dp(keyHeight) + 2 * dp(1)));
        Button save = button("Save", this::saveDrawing);
        save.setContentDescription("Save the drawing to Pictures");
        fallback.addView(save, new LinearLayout.LayoutParams(0, -1, 1f));
        Button share = button("Share", this::shareDrawing);
        share.setContentDescription("Share the drawing to another app");
        fallback.addView(share, new LinearLayout.LayoutParams(0, -1, 1f));
    }

    /**
     * Puts the drawing into the message box as an attachment and hands the person back to their app.
     *
     * <p>This is the explicit version of what Send falls back to: the same {@code commitContent}
     * attempt, but always finished — on success the pad closes and the chat's box has the picture; on
     * refusal the picture is on the clipboard and the pad says so. Nothing is typed, so the message
     * text is never disturbed.
     */
    private void pasteDrawing() {
        if (drawPad == null || drawPad.isEmpty()) {
            drawNotice = "Draw something first";
            render();
            return;
        }
        DrawPadActions.Result result = DrawPadActions.paste(
                this, padBitmap(), getCurrentInputConnection(), getCurrentInputEditorInfo());
        drawPage = 0;
        drawNotice = result.delivered ? null : result.line;
        if (result.delivered) closeDrawingPad();
        render();
    }

    /**
     * Saves the drawing to Pictures/TamilanKeyboard (Android 10+), so on a phone where Send and
     * Paste cannot reach the chat the picture can still go out as an ordinary gallery photo.
     * The pad stays open either way: saving never loses the drawing.
     */
    private void saveDrawing() {
        if (drawPad == null || drawPad.isEmpty()) {
            drawNotice = "Draw something first";
            render();
            return;
        }
        drawPage = 0;
        drawNotice = DrawPadActions.explicit(this, padBitmap(), "Save the drawing to Pictures",
                getCurrentInputConnection(), getCurrentInputEditorInfo());
        render();
    }

    /**
     * Opens Android's chooser for the drawing, for the same phones Save covers: if the pad stays
     * open underneath (a cancelled chooser), nothing is lost and the drawing can still be tried
     * another way.
     */
    private void shareDrawing() {
        if (drawPad == null || drawPad.isEmpty()) {
            drawNotice = "Draw something first";
            render();
            return;
        }
        drawPage = 0;
        drawNotice = DrawPadActions.explicit(this, padBitmap(), "Share the drawing",
                getCurrentInputConnection(), getCurrentInputEditorInfo());
        render();
    }

    /** Android's own keyboard chooser, so another keyboard or voice typing is one tap away. */
    private void chooseKeyboard() {
        cancelWordSpace();
        finishTamilComposition();
        restoreAfterDelete = false;
        InputMethodManager manager = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (manager != null) manager.showInputMethodPicker();
    }

    /**
     * Hands the drawing to the app being typed in, then closes the pad.
     *
     * <p>An empty pad sends nothing: there is no picture to give anyone, and a blank white square
     * in someone's chat is worse than an honest status line.
     */
    private void sendDrawing() {
        if (drawPad == null || drawPad.isEmpty()) {
            drawNotice = "Draw something first";
            render();
            return;
        }
        DrawPadActions.Result result = DrawPadActions.send(
                this, padBitmap(), getCurrentInputConnection(), getCurrentInputEditorInfo(), false);
        // A delivered drawing closes the pad and shows the keys again; anything else stays open with
        // the reason and the drawing intact. "Copied — paste it in WhatsApp" is deliberately one of
        // those: the picture is safe, the pad is still there, and the person is one paste away.
        drawPage = 0;
        drawNotice = result.delivered ? null : result.line;
        if (result.delivered) closeDrawingPad();
        render();
    }

    private Bitmap padBitmap() {
        if (drawPad == null) return null;
        int w = drawPad.getWidth(), h = drawPad.getHeight();
        if (w <= 0 || h <= 0) return null;
        float scale = 1400f / Math.max(w, h);
        return drawPad.render(Math.round(w * scale), Math.round(h * scale));
    }

    private void openDrawingPad() {
        cancelWordSpace();
        restoreAfterDelete = false;
        lastShiftTap = 0;
        finishTamilComposition();
        drawNotice = null;
        drawPage = 0;
        expandedPad = false;
        clearDeadline = 0;
        drawingOpen = true;
        render();
    }

    /**
     * Closes the pad and forgets the strokes.
     *
     * <p>The one hand-off PNG is deliberately left alone: Copy puts its URI on Android's clipboard
     * and the paste can happen after the pad is closed. It is overwritten by the next Copy or Save
     * and removed when the keyboard service is destroyed, so no drawing accumulates.
     */
    private void closeDrawingPad() {
        drawingOpen = false;
        drawNotice = null;
        if (drawPad != null) drawPad.clear();
        drawPad = null;
    }

    private void renderSettings() {
        suggestionRow = null;
        LinearLayout header = row();
        // standalone begin
        add(header, "All settings ↗", 3, () -> {
            settingsOpen = false;
            startActivity(new Intent(this, SetupActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
                .putExtra("full_settings", true));
        });
        // standalone end
        /* embedded begin
        add(header, "Keyboard settings", 3, () -> {});
        embedded end */
        Button about = add(header, "ⓘ", 1, () -> {
            Intent intent = new Intent(this, AboutActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        });
        about.setContentDescription("About and guide / அறிமுகம் மற்றும் வழிகாட்டி");
        add(header, "Done", 1, () -> { settingsOpen = false; manualShiftOverride = false; refreshAutoShift(); render(); });
        LinearLayout height = row();
        add(height, "−", 0.7f, () -> changeHeight(-KeyboardPreferences.HEIGHT_STEP)).setContentDescription(landscape ? "Decrease landscape height in settings" : "Decrease keyboard height");
        // Free resize: drag the slider for any exact height; −/+ keep their 2dp steps.
        TextView heightValue = new TextView(this);
        heightValue.setText(currentHeightValue() + " dp");
        heightValue.setTextColor(textColor);
        heightValue.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams heightSliderParams = new LinearLayout.LayoutParams(0, dp(keyHeight), 2.2f);
        heightSliderParams.setMargins(dp(1), 0, dp(1), 0);
        height.addView(heightSlider(heightValue), heightSliderParams);
        height.addView(heightValue, new LinearLayout.LayoutParams(0, dp(keyHeight), 1.1f));
        add(height, "+", 0.7f, () -> changeHeight(KeyboardPreferences.HEIGHT_STEP)).setContentDescription("Increase keyboard height");
        // Free vertical move: lift the whole keyboard away from the bottom; Reset puts it back.
        LinearLayout position = row();
        add(position, "Position", 1, () -> {});
        TextView positionValue = new TextView(this);
        positionValue.setText(bottomOffsetDp == 0 ? "Bottom" : bottomOffsetDp + " dp");
        positionValue.setTextColor(textColor);
        positionValue.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams positionSliderParams = new LinearLayout.LayoutParams(0, dp(keyHeight), 2f);
        positionSliderParams.setMargins(dp(1), 0, dp(1), 0);
        position.addView(positionSlider(positionValue), positionSliderParams);
        position.addView(positionValue, new LinearLayout.LayoutParams(0, dp(keyHeight), 1f));
        add(position, "Reset", 0.9f, () -> {
            KeyboardPreferences.setBottomOffset(KeyboardPreferences.get(this), 0);
            loadAppearance();
            render();
        }).setContentDescription("Move the keyboard back to the bottom");
        LinearLayout letters = row();
        add(letters, "A−", 1, () -> changeLetters(-1));
        add(letters, "Letter size " + fontSize, 3, () -> {});
        add(letters, "A+", 1, () -> changeLetters(1));
        LinearLayout theme = row();
        String[] names = KeyboardThemes.NAMES;
        int index = KeyboardPreferences.index(KeyboardPreferences.get(this), "theme", names.length, 0);
        add(theme, "Colour: " + names[index], 1, () -> {
            KeyboardPreferences.get(this).edit().putInt("theme", (index + 1) % names.length).apply();
            loadAppearance(); render();
        });
        LinearLayout typing = row();
        add(typing, "Auto caps: " + (autoCapEnabled ? "On" : "Off"), 1, () -> {
            KeyboardPreferences.get(this).edit().putBoolean("auto_caps", !autoCapEnabled).apply();
            loadAppearance(); render();
        });
        add(typing, "Auto space: " + (autoSpaceEnabled ? "On" : "Off"), 1, () -> {
            KeyboardPreferences.get(this).edit().putBoolean("auto_space_punctuation", !autoSpaceEnabled).apply();
            loadAppearance(); render();
        });
        LinearLayout wordSpacing = row();
        Button wordSpace = add(wordSpacing, "Word space: " + (autoWordSpaceEnabled ? "On" : "Off"), 3, () -> {
            cancelWordSpace();
            KeyboardPreferences.get(this).edit().putBoolean("auto_space_word_pause", !autoWordSpaceEnabled).apply();
            loadAppearance(); render();
        });
        wordSpace.setContentDescription("Word space after pause: " + (autoWordSpaceEnabled ? "On" : "Off"));
        Button wordDelay = add(wordSpacing, "Delay: " + WordSpaceTiming.label(wordSpaceDelayIndex) + "s", 2, () -> {
            cancelWordSpace();
            int next = WordSpaceTiming.nextIndex(wordSpaceDelayIndex);
            KeyboardPreferences.get(this).edit().putInt("word_space_delay_index", next).apply();
            loadAppearance(); render();
        });
        wordDelay.setContentDescription("Word space delay: " + WordSpaceTiming.label(wordSpaceDelayIndex) + " seconds; tap to change");
        boolean more = KeyboardPreferences.get(this).getBoolean("more_suggestions", false);
        Button moreSuggestions = add(typing, "More suggestions: " + (more ? "On" : "Off"), 1, () -> {
            KeyboardPreferences.get(this).edit().putBoolean("more_suggestions", !more).apply();
            suggestionsRestricted = restricted(getCurrentInputEditorInfo(), !more);
            render();
        });
        moreSuggestions.setContentDescription("More suggestions: " + (more ? "On" : "Off"));
        renderClipboardRow();
    }

    /**
     * Paste, and — when there is something to act on — copy, cut and select-all.
     *
     * <p>The clipboard is read here, while the keys are drawn, and never kept. A clipboard history
     * inside a keyboard whose whole point is to leave no readable trace would defeat the point, so
     * this offers only what the system clipboard holds right now.
     */
    private void renderClipboardRow() {
        InputConnection ic = getCurrentInputConnection();
        CharSequence selected = null;
        boolean hasText = false;
        if (ic != null) {
            try {
                selected = ic.getSelectedText(0);
                // A selection is text too: selecting the whole message leaves nothing before or
                // after the cursor, and "select all" must not disappear in that state.
                CharSequence before = ic.getTextBeforeCursor(1, 0);
                CharSequence after = ic.getTextAfterCursor(1, 0);
                hasText = (before != null && before.length() > 0) || (after != null && after.length() > 0)
                        || (selected != null && selected.length() > 0);
            } catch (RuntimeException ignored) {
                // An editor that cannot answer gets the paste-only row.
            }
        }
        boolean hasSelection = selected != null && selected.length() > 0;
        CharSequence clip = clipboardText();
        // The key lambdas run later, so they need a value that cannot be reassigned.
        final CharSequence selection = selected;

        LinearLayout row = row();
        boolean pasteable = ClipboardText.isPasteable(clip);
        final CharSequence paste = clip;
        Button pasteKey = add(row, pasteable ? ClipboardText.pasteLabel(paste.toString()) : ClipboardText.NOTHING, 3f,
                () -> {
                    if (!ClipboardText.isPasteable(paste)) return;
                    InputConnection target = getCurrentInputConnection();
                    // commitText replaces the selection, which is what a paste means.
                    if (target != null) target.commitText(paste, 1);
                });
        pasteKey.setContentDescription(pasteable ? "Paste from clipboard" : "Clipboard is empty");
        pasteKey.setEnabled(pasteable);

        for (String action : ClipboardText.actions(hasSelection, hasText)) {
            if ("paste".equals(action)) continue;
            String label = "all".equals(action) ? "⩏" : ("copy".equals(action) ? "⧉" : "✂");
            Button key = add(row, label, 1f, () -> runClipboardAction(action, selection));
            key.setContentDescription(
                    "all".equals(action) ? "Select all" : ("copy".equals(action) ? "Copy" : "Cut"));
        }
    }

    /**
     * Applies a copy/cut/select-all key. Only ever touches the editor it is drawn over.
     *
     * <p>Select-all deliberately selects rather than copies. A key that both selected and copied
     * would put text on the clipboard the person did not ask to copy, and in an app like this a
     * surprise clipboard entry outlives the app.
     */
    private void runClipboardAction(String action, CharSequence selected) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if ("all".equals(action)) {
            // Select backwards from the cursor to the start, then forwards to the end.
            ic.setSelection(0, 0);
            CharSequence before = ic.getTextBeforeCursor(MAX_CLIPBOARD_SCAN, 0);
            ic.setSelection(0, before == null ? 0 : before.length());
            return;
        }
        String copied = ClipboardText.copiedBy(action,
                selected == null ? null : selected.toString(), 0, selected == null ? 0 : selected.length());
        if (copied == null) return;
        copyToClipboard(copied);
        // commitText("") with an active selection deletes exactly that selection, and only on cut.
        if ("cut".equals(action)) ic.commitText("", 1);
    }

    private CharSequence clipboardText() {
        try {
            ClipboardManager manager = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (manager == null || !manager.hasPrimaryClip()) return null;
            ClipData clip = manager.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return null;
            ClipData.Item item = clip.getItemAt(0);
            return item == null ? null : item.coerceToText(this);
        } catch (RuntimeException refused) {
            // Some Android versions refuse clipboard reads to background apps. Show "none" quietly.
            return null;
        }
    }

    private void copyToClipboard(CharSequence text) {
        if (text == null || text.length() == 0) return;
        try {
            ClipboardManager manager = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (manager != null) manager.setPrimaryClip(ClipData.newPlainText("Tamilan Keyboard", text));
        } catch (RuntimeException ignored) { }
    }
    private void renderCalculator() {
        suggestionRow = null; toolbarControls = null;
        LinearLayout header = new LinearLayout(this); header.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(header, new LinearLayout.LayoutParams(-1, dp(toolbarHeight)));
        TextView display = new TextView(this); display.setId(R.id.calculator_display);
        display.setText(calculator.fullText());
        display.setTextColor(textColor); display.setTextSize(landscape ? 16 : 20);
        display.setSingleLine(true);
        display.setContentDescription("Calculator calculation " + calculator.fullText());
        HorizontalScrollView calculationScroll = new HorizontalScrollView(this);
        calculationScroll.setHorizontalScrollBarEnabled(false);
        calculationScroll.addView(display, new android.widget.FrameLayout.LayoutParams(-2, -2));
        header.addView(calculationScroll, new LinearLayout.LayoutParams(0, -2, 3));
        calculationScroll.post(() -> calculationScroll.fullScroll(View.FOCUS_RIGHT));
        Button insert = button("Insert", () -> {
            if (!calculator.error && getCurrentInputConnection() != null) {
                String result = calculator.insertion();
                if (result != null) {
                    getCurrentInputConnection().commitText(result, 1);
                    calculator.clear(); calculatorOpen = false; render();
                }
            }
        });
        insert.setEnabled(!calculator.error && !calculator.waiting); header.addView(insert, new LinearLayout.LayoutParams(0, -1, 1));
        Button done = button("Done", () -> { calculator.clear(); calculatorOpen = false; render(); });
        header.addView(done, new LinearLayout.LayoutParams(0, -1, 1));
        for (String[] keys : new String[][]{{"C", "⌫", "±", "÷"}, {"7", "8", "9", "×"},
                {"4", "5", "6", "−"}, {"1", "2", "3", "+"}, {"0", ".", "="}}) {
            LinearLayout line = row();
            for (String key : keys) add(line, key, key.equals("=") ? 2 : 1, () -> { calculator.press(key); render(); })
                .setContentDescription("Calculator key " + key);
        }
    }
    private void changeLetters(int step) {
        SharedPreferences prefs = KeyboardPreferences.get(this);
        int value = KeyboardPreferences.index(prefs, "letters", KeyboardPreferences.LETTERS.length, 1);
        value = Math.max(0, Math.min(KeyboardPreferences.LETTERS.length - 1, value + step));
        prefs.edit().putInt("letters", value).apply();
        loadAppearance(); render();
    }
    private boolean upperCase() { return shifted || capsLock || autoShift; }
    private boolean refreshAutoShift() {
        boolean previous = autoShift;
        autoShift = false;
        if (autoCapEnabled && !tamil && !symbols && !restricted && !manualShiftOverride && !capsLock
                && selectionStart >= 0 && selectionStart == selectionEnd) {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) autoShift = TypingPolicy.sentenceStart(ic.getTextBeforeCursor(128, 0));
        }
        return previous != autoShift;
    }
    private void pressShift() {
        long now = SystemClock.uptimeMillis();
        if (capsLock) {
            capsLock = shifted = autoShift = false;
            manualShiftOverride = true; lastShiftTap = 0;
        } else if (lastShiftTap != 0 && now - lastShiftTap <= 1000) {
            capsLock = true; shifted = autoShift = false;
            manualShiftOverride = true; lastShiftTap = 0;
        } else {
            shifted = !upperCase(); autoShift = false;
            manualShiftOverride = true; lastShiftTap = now;
        }
        render();
    }
    private void finishTamilComposition() {
        if (composingTamilBase == null) return;
        InputConnection ic = getCurrentInputConnection();
        composingTamilBase = null;
        if (ic != null) ic.finishComposingText();
    }
    private void tamilConsonant(String consonant) {
        cancelWordSpace();
        lastShiftTap = 0;
        restoreAfterDelete = false;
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
        render(); scheduleWordSpace();
    }
    private void tamilVowel(int index) {
        cancelWordSpace();
        lastShiftTap = 0;
        restoreAfterDelete = false;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (composingTamilBase == null) {
            ic.commitText(TamilLayout.VOWELS[index], 1);
        } else {
            String form = TamilLayout.leftKeys(composingTamilBase)[index];
            if (!ic.setComposingText(form, 1)) finishTamilComposition();
        }
        render(); scheduleWordSpace();
    }
    private void backspace() {
        // standalone begin
        InputConnection active=getCurrentInputConnection();
        if(undoAfter!=null && active!=null && selectionStart==undoAfter.length() && replaceEnding(active,undoAfter,undoBefore.substring(undoBefore.lastIndexOf(' ')+1))) {
            keep=undoBefore; undoAfter=undoBefore=null;cancelWordSpace();render();return;
        }
        resetCorrection();
        // standalone end
        cancelWordSpace();
        lastShiftTap = 0; manualShiftOverride = false; shifted = false;
        InputConnection ic = getCurrentInputConnection();
        // Only use editor context in ordinary text fields. Passwords and other
        // restricted fields keep the independent-vowel view after deletion.
        restoreAfterDelete = tamil && !restricted && !symbols && selectionStart >= 0 && selectionStart == selectionEnd;
        deleteFrom = selectionStart;
        if (ic != null && composingTamilBase != null) {
            ic.beginBatchEdit();
            try { ic.setComposingText("", 1); finishTamilComposition(); }
            finally { ic.endBatchEdit(); }
        } else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
        if (!backspaceHeld) render();
    }
    private boolean restorePreviousTamil(int cursor) {
        InputConnection ic = getCurrentInputConnection();
        if (restricted || !tamil || symbols || ic == null || cursor <= 0) return false;
        CharSequence selected = ic.getSelectedText(0);
        if (selected != null && selected.length() != 0) return false;
        CharSequence before = ic.getTextBeforeCursor(16, 0);
        TamilLayout.Syllable syllable = TamilLayout.lastSyllable(before == null ? null : before.toString());
        if (syllable == null || syllable.text.length() > cursor) return false;
        if (!ic.setComposingRegion(cursor - syllable.text.length(), cursor)) return false;
        composingTamilBase = syllable.base;
        return true;
    }
    private void type(String s) {
        cancelWordSpace();
        restoreAfterDelete = false; lastShiftTap = 0;
        finishTamilComposition();
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        boolean addSpace = false;
        // standalone begin
        undoBefore=undoAfter=null;
        if (" ".equals(s) && spaceFix(ic)) { refreshAutoShift();render();return; }
        keep=null;
        // standalone end
        if (autoSpaceEnabled && !restricted && selectionStart >= 0 && selectionStart == selectionEnd
                && (".".equals(s) || "!".equals(s) || "?".equals(s))) {
            CharSequence selected = ic.getSelectedText(0);
            if (selected == null || selected.length() == 0) {
                addSpace = TypingPolicy.spaceAfterPunctuation(s, ic.getTextBeforeCursor(128, 0), ic.getTextAfterCursor(1, 0));
            }
        }
        ic.commitText(addSpace ? s + " " : s, 1);
        if (shifted && s.matches("[A-Z]")) shifted = false;
        manualShiftOverride = false;
        refreshAutoShift();
        render();
        if (!s.isEmpty() && s.codePoints().allMatch(SuggestionEngine::isWord)) scheduleWordSpace();
    }
    private void cancelWordSpace() {
        if (pendingWordSpace != null) wordSpaceHandler.removeCallbacks(pendingWordSpace);
        pendingWordSpace = null;
    }
    // Opt-in heuristic: a pause does not prove the user has finished a word.
    // Never inspect or change restricted fields, selections, or text in the middle of a field.
    private void scheduleWordSpace() {
        cancelWordSpace();
        if (!autoWordSpaceEnabled || restricted || symbols || settingsOpen || calculatorOpen) return;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence before = ic.getTextBeforeCursor(128, 0);
        CharSequence after = ic.getTextAfterCursor(1, 0);
        if (before == null || after == null || after.length() != 0) return;
        String snapshot = before.toString();
        String word = SuggestionEngine.lastWord(snapshot);
        if (!engine.isCompleteWord(word, tamil)) return;
        final boolean wordLanguage = tamil;
        pendingWordSpace = () -> {
            pendingWordSpace = null;
            if (!autoWordSpaceEnabled || restricted || symbols || settingsOpen || calculatorOpen
                    || tamil != wordLanguage || getCurrentInputConnection() != ic
                    || selectionStart < 0 || selectionStart != selectionEnd) return;
            CharSequence selected = ic.getSelectedText(0);
            CharSequence nowBefore = ic.getTextBeforeCursor(128, 0);
            CharSequence nowAfter = ic.getTextAfterCursor(1, 0);
            if ((selected != null && selected.length() != 0) || nowBefore == null || nowAfter == null
                    || !snapshot.contentEquals(nowBefore) || nowAfter.length() != 0) return;
            finishTamilComposition();
            ic.commitText(" ", 1);
            refreshAutoShift(); render();
        };
        wordSpaceHandler.postDelayed(pendingWordSpace, WordSpaceTiming.delayMs(wordSpaceDelayIndex));
    }
    private void enter() {
        cancelWordSpace();
        restoreAfterDelete = false; lastShiftTap = 0; manualShiftOverride = false;
        finishTamilComposition();
        InputConnection ic = getCurrentInputConnection(); EditorInfo info = getCurrentInputEditorInfo();
        if (ic == null || info == null) return;
        int action = info.imeOptions & EditorInfo.IME_MASK_ACTION;
        if ((info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0 && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) ic.performEditorAction(action);
        else ic.commitText("\n", 1);
        render();
    }
    private void updateSuggestions() {
        if (suggestionRow == null || settingsOpen || calculatorOpen) return;
        suggestionRow.removeAllViews();
        // standalone begin
        if (voice != null) { voice.controls(); return; }
        // standalone end
        InputConnection ic = getCurrentInputConnection();
        if (suggestionsRestricted || ic == null || selectionStart < 0 || selectionStart != selectionEnd) {
            toolbarControls.setVisibility(View.VISIBLE); hint("Suggestions off for this field"); return;
        }
        CharSequence context = ic.getTextBeforeCursor(128, 0);
        if (context == null) { toolbarControls.setVisibility(View.VISIBLE); hint("Suggestions unavailable"); return; }
        // standalone begin
        smartBar(context.toString());
        // standalone end
        /* embedded begin
        if (SuggestionEngine.lastWord(context.toString()).isEmpty()) {
            toolbarControls.setVisibility(View.VISIBLE); quickHeightControls(); return;
        }
        // While a word is active, give suggestions the entire bar. Restricted fields
        // never read context and retain the controls instead.
        toolbarControls.setVisibility(View.GONE);
        suggestionScroll.scrollTo(0, 0);
        List<SuggestionEngine.Suggestion> suggestions = engine.suggest(context.toString(), tamil);
        if (suggestions.isEmpty()) { hint(tamil ? "தமிழ் · offline" : "English · offline"); return; }
        for (SuggestionEngine.Suggestion s : suggestions) {
            Button b = button(s.label, () -> apply(s));
            b.setContentDescription(s.label);
            int width = Math.max(dp(100), (int)Math.ceil(b.getPaint().measureText(s.label)) + dp(24));
            suggestionRow.addView(b, new LinearLayout.LayoutParams(width, dp(toolbarHeight - 2)));
        }
        embedded end */
    }
        // standalone begin
    private Voice voice;
    private void cancelVoice() { if (voice != null) voice.close(); }
    private final class Voice implements android.content.ServiceConnection {
        final InputConnection input = getCurrentInputConnection();
        final int cursor = selectionStart;
        final boolean ta = tamil;
        final android.os.Handler handler = new android.os.Handler(getMainLooper());
        final Runnable timeout = () -> fail("Voice typing timed out");
        android.os.Messenger remote;
        boolean bound, decoding;
        boolean partialShown;
        int partialLength;
        String partialPrefix = "";
        String status = "Starting…";

        void start() {
            String pkg = "com.universalrp.speechengine";
            voice = this;
            try {
                int flags = BIND_AUTO_CREATE;
                if (android.os.Build.VERSION.SDK_INT >= 30) flags |= BIND_INCLUDE_CAPABILITIES;
                if (getPackageManager().checkSignatures(getPackageName(), pkg) == android.content.pm.PackageManager.SIGNATURE_MATCH)
                    bound = bindService(new android.content.Intent().setClassName(pkg, pkg + ".InlineService"), this, flags);
            } catch (SecurityException ignored) { }
            if (!bound) {
                status = "RP Speech 0.7+";
                handler.postDelayed(() -> { if (voice == this) { close(); updateSuggestions(); } }, 10000);
                updateSuggestions();
                return;
            }
            handler.postDelayed(timeout, 45000);
            updateSuggestions();
        }
        void close() {
            if (voice != this) return;
            voice = null;
            clearPartial();
            handler.removeCallbacks(timeout);
            if (remote != null) {
                try { remote.send(android.os.Message.obtain(null, 3)); }
                catch (android.os.RemoteException ignored) { /* Already disconnected. */ }
            }
            if (bound) unbindService(this);
        }
        void showPartial(String text) {
            String clean = text.trim();
            int expected = cursor + (partialShown ? partialLength : 0);
            if (clean.isEmpty() || restricted || input == null || input != getCurrentInputConnection() || !isInputViewShown()
                    || restricted(getCurrentInputEditorInfo()) || expected != selectionStart || expected != selectionEnd) {
                clearPartial();
                return;
            }
            if (!partialShown) {
                CharSequence before = input.getTextBeforeCursor(1, 0);
                partialPrefix = before != null && before.length() > 0
                        && !Character.isWhitespace(before.charAt(0)) ? " " : "";
            }
            String shown = partialPrefix + clean;
            input.setComposingText(shown, 1);
            partialShown = true;
            partialLength = shown.length();
        }
        void clearPartial() {
            if (!partialShown) return;
            partialShown = false; partialLength = 0; partialPrefix = "";
            if (input != null && input == getCurrentInputConnection()) {
                input.setComposingText("", 1);
                input.finishComposingText();
            }
        }
        void fail(String message) {
            if (voice != this) return;
            close(); updateSuggestions();
            android.widget.Toast.makeText(KeyboardService.this, message, android.widget.Toast.LENGTH_LONG).show();
        }
        public void onServiceDisconnected(android.content.ComponentName name) { fail("Voice service disconnected"); }
        public void onServiceConnected(android.content.ComponentName name, android.os.IBinder binder) {
            if (voice != this) return;
            remote = new android.os.Messenger(binder);
            android.os.Message request = android.os.Message.obtain(null, 1, ta ? 1 : 0, 0);
            request.replyTo = new android.os.Messenger(new android.os.Handler(getMainLooper(), msg -> {
                if (voice != this) return true;
                String text = msg.getData().getString("text", "");
                if (msg.what == 4) {
                    // Live partial words (offline engine): show them in the editor as
                    // composing text so they appear while speaking; the final result
                    // replaces them on commit. Plain code 4 remains the status line.
                    if (msg.getData().getBoolean("partial", false)) showPartial(text);
                    else { decoding = true; status = text; updateSuggestions(); }
                }
                else if (msg.what == 5) {
                    // Commit BEFORE close(): commitText replaces any live composing
                    // partial in one step. Clearing the partial first (inside close)
                    // would delete the spoken words and move the selection back to
                    // the partial start, breaking the cursor check and losing the
                    // final text entirely.
                    boolean canCommit = !restricted && input != null && input == getCurrentInputConnection()
                            && isInputViewShown() && !restricted(getCurrentInputEditorInfo())
                            && !text.trim().isEmpty()
                            && (partialShown || (cursor == selectionStart && cursor == selectionEnd));
                    if (canCommit) {
                        String prefix;
                        if (partialShown) {
                            // The space before the live words was already computed
                            // when the partial was first shown; reuse it verbatim.
                            prefix = partialPrefix;
                        } else {
                            CharSequence before = input.getTextBeforeCursor(1, 0);
                            prefix = before != null && before.length() > 0
                                    && !Character.isWhitespace(before.charAt(0)) ? " " : "";
                        }
                        partialShown = false; partialLength = 0; partialPrefix = "";
                        input.commitText(prefix + text, 1);
                    }
                    close();
                    updateSuggestions();
                } else fail(text);
                return true;
            }));
            try { remote.send(request); status = ta ? "பேசுங்கள்…" : "Listening…"; updateSuggestions(); }
            catch (android.os.RemoteException e) { fail("Cannot start voice typing"); }
        }
        void control(String label, Runnable action) {
            Button key = button(label, action);
            key.setTextSize(15);
            key.setSingleLine(true);
            key.setPadding(dp(10), 0, dp(10), 0);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, dp(toolbarHeight - 2));
            params.setMarginStart(dp(10));
            suggestionRow.addView(key, params);
        }
        void controls() {
            toolbarControls.setVisibility(View.GONE);
            hint(status);
            if (!bound) control("Get app", () -> {
                close(); updateSuggestions();
                try {
                    startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://universalrp2003.github.io/RP-Android-Apps/#app-speechengine"))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (android.content.ActivityNotFoundException | SecurityException ignored) {
                    android.widget.Toast.makeText(KeyboardService.this, "Open Tamilan Store to install RP Speech Recognition Engine", android.widget.Toast.LENGTH_LONG).show();
                }
            });
            if (!decoding && remote != null) control(ta ? "நிறுத்து" : "Stop", () -> {
                try { remote.send(android.os.Message.obtain(null, 2)); decoding = true; status = "Finishing…"; updateSuggestions(); }
                catch (android.os.RemoteException e) { fail("Voice service disconnected"); }
            });
            control(ta ? "ரத்து" : "Cancel", () -> { close(); updateSuggestions(); });
        }
    }
        // standalone end
    private void quickHeightControls() {
        Button less = button("−", () -> changeHeight(-KeyboardPreferences.HEIGHT_STEP));
        less.setContentDescription("Decrease keyboard height");
        Button more = button("+", () -> changeHeight(KeyboardPreferences.HEIGHT_STEP));
        more.setContentDescription("Increase keyboard height");
        suggestionRow.addView(less, new LinearLayout.LayoutParams(dp(34), dp(toolbarHeight - 2)));
        // Free resize in the bar itself: drag for any exact height, −/+ for 2dp steps.
        suggestionRow.addView(heightSlider(null), new LinearLayout.LayoutParams(0, dp(toolbarHeight - 2), 1));
        // standalone begin
        EditorInfo editor = getCurrentInputEditorInfo();
        if (!restricted && !restricted(editor)) {
            android.widget.ImageButton mic = new android.widget.ImageButton(this);
            mic.setImageResource(R.drawable.dictation);
            mic.setColorFilter(textColor);
            mic.setContentDescription(tamil ? "தமிழில் பேசுங்கள்" : "Dictate in English");
            android.graphics.drawable.GradientDrawable circle = new android.graphics.drawable.GradientDrawable();
            circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            circle.setColor((textColor & 0xffffff) | 0x20000000);
            mic.setBackground(circle);
            mic.setPadding(0,0,0,0);
            mic.setOnClickListener(v -> {
                if (restricted(getCurrentInputEditorInfo())) return;
                finishTamilComposition();
                cancelWordSpace();
                if (voice == null) new Voice().start();
            });
            int diameter = dp(Math.min(36, toolbarHeight - 2));
            suggestionRow.addView(mic, new LinearLayout.LayoutParams(diameter, diameter));
        }
        // standalone end
        suggestionRow.addView(more, new LinearLayout.LayoutParams(dp(34), dp(toolbarHeight - 2)));
    }
    private void hint(String text) {
        TextView t = new TextView(this); t.setText(text); t.setTextColor(textColor); t.setGravity(Gravity.CENTER); t.setTypeface(null,Typeface.NORMAL); suggestionRow.addView(t);
    }
    private void apply(SuggestionEngine.Suggestion s) {
        cancelWordSpace();
        InputConnection ic = getCurrentInputConnection();
        if (suggestionsRestricted || ic == null || selectionStart < 0 || selectionStart != selectionEnd) return;
        CharSequence selected = ic.getSelectedText(0);
        if (selected != null && selected.length() != 0) { updateSuggestions(); return; }
        CharSequence current = ic.getTextBeforeCursor(s.oldText.length(), 0);
        if (current == null || !current.toString().equals(s.oldText)) { updateSuggestions(); return; }
        restoreAfterDelete = false; lastShiftTap = 0; manualShiftOverride = false;
        finishTamilComposition();
        ic.beginBatchEdit();
        try { if (ic.deleteSurroundingText(s.oldText.length(),0)) ic.commitText(s.replacement,1); }
        finally { ic.endBatchEdit(); }
        refreshAutoShift();
        render();
    }
}
