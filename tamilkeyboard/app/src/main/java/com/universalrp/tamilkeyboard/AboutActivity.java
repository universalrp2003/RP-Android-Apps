package com.universalrp.tamilkeyboard;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Offline About and guide. External links are opened only on a user's tap. */
public final class AboutActivity extends Activity {
    private static final String WEBSITE = "https://universalrp2003.github.io/RP-Android-Apps/";
    private static final String GITHUB = "https://github.com/universalrp2003/RP-Android-Apps";
    private static final String[][] APPS = {
        {"Ramesh Radio · தமிழன் வானொலி", "ramesh-radio"},
        {"Live Guard · கைபேசி காவலன்", "live-guard"},
        {"System App Disabler · சிஸ்டம் செயலி முடக்கி", "system-app-disabler"},
        {"Kurippu Note · குறிப்பு", "kurippu"},
        {"Weekly Money · வார வசூல்", "weekly-money"},
        {"Android TV Guard · டிவி காவலன்", "tv-guard"},
        {"SMS Guard · குறுஞ்செய்தி காவலன்", "sms-guard"},
        {"Vasanthi AI · என்னைச் சுற்றி", "vasanthi-ai"},
        {"Animal Sounds · விலங்கு ஒலிகள்", "animal-sounds"},
        {"Elderly Launcher · முதியவர் திரை", "elderly-launcher"},
        {"Oor Arivippu · ஊர் அறிவிப்பு", "oor-arivippu"},
        {"Voice Notes · குரல் குறிப்பு", "voice-notes"},
        {"DailyVault · தினக்கணக்கு", "daily-vault"},
        {"RP Vocal Remover Studio · இசை மட்டும் வேண்டும்", "rp-vocal-remover-studio"},
        {"PulseEQ · ஒலி சமநிலையாக்கி", "pulseeq"},
        {"Secret Message · இரகசிய செய்தி", "secret-message"},
        {"Phone to Phone · தொலைபேசி தொடர்பு", "phone-to-phone"},
        {"Daily Collection · தின வசூல்", "daily-collection"},
        {"Smart File Manager · ஸ்மார்ட் கோப்பு மேலாளர்", "smart-file-manager"},
        {"Smart Gallery · ஸ்மார்ட் கேலரி", "smart-gallery"},
        {"RP Smart Announcer · அறிவிப்பான்", "announcer"},
        {"RP Speech Recognition Engine · குரல் தட்டச்சு", "speechengine"},
        {"RP Voice Engine · குரல்", "voiceengine"},
        {"RP Astrology · ஆர்.பி. ஜோதிடம்", "rpastrology"},
        {"Site Ledger · சைட் கணக்கு", "site-ledger"},
        {"Tamilan Store · தமிழன் செயலி அங்காடி", "tamilan-store"}
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(20 * getResources().getDisplayMetrics().density);
        content.setPadding(pad, pad, pad, pad);
        TextView heading = label("அறிமுகம் · About", 22);
        content.addView(heading);
        Button back = new Button(this); back.setId(R.id.about_back);
        back.setText("Back / பின்செல்"); back.setOnClickListener(v -> finish()); content.addView(back);
        content.addView(label("தமிழன் விசைப்பலகை · Tamilan Keyboard 1.23", 18));
        content.addView(label("Voice typing • குரல் தட்டச்சு\nInstall RP Speech Recognition Engine 0.7+ and grant its microphone permission. Tap the mic and speak. Pause or tap Stop to type directly. Cancel discards speech.", 16));
        content.addView(label("உருவாக்கம் / Created by: Rameshprathap R · RP Ideas\nமென்பொருள் உதவி / Software assistance: Arena.ai Agent Mode.", 16));
        content.addView(label("Free, no ads or tracking. Updates require your confirmation.\nஇலவசம்; விளம்பரமும் கண்காணிப்பும் இல்லை.", 16));
        content.addView(label("Official links open in your browser only when tapped; the browser has its own privacy practices.\nஇணைப்புகள் நீங்கள் அழுத்தினால் மட்டும் உலாவியில் திறக்கும்.", 16));
        content.addView(label("Check for updates / புதுப்பிப்பைப் பாருங்கள்\nInstalled version: 1.23. On the official page, look for the version badge below the app name (for example, v0.6). Only a higher version is an update; a test build can be newer than the public release. This app cannot automatically check or verify whether an update is available.", 16));
        link(content, "Check version on official website / புதிய பதிப்பைப் பார்", WEBSITE + "#app-tamilan-keyboard", false);
        link(content, "Official website / அதிகாரப்பூர்வ இணையதளம்", WEBSITE, false);
        link(content, "GitHub / மூல நிரல்", GITHUB, false);
        link(content, "Keyboard guide and pictures / வழிகாட்டி", WEBSITE + "tamilan-keyboard-guide.html", false);
        content.addView(label("Other RP Ideas apps / எங்கள் பிற செயலிகள்", 20));
        content.addView(label("Tap an app to see its official website listing. This list is bundled and may not include future releases.\nசெயலியைத் தொட்டால் அதன் இணையப் பக்கம் திறக்கும்.", 16));
        for (int i = 0; i < APPS.length; i++) {
            link(content, APPS[i][0], WEBSITE + "#app-" + APPS[i][1], i == APPS.length - 1);
        }
        content.addView(label("Guide / வழிகாட்டி", 20));
        content.addView(label("DRAW / வரைதல்\nTap Tools for ink, tip size, shapes, eraser and redo. Color → + mixes red, green and blue. Save and Share sit under Send/Paste for phones where those cannot reach the chat: Save puts the picture in Pictures/TamilanKeyboard (Android 10+) to attach like any photo, and Share opens Android's chooser. More still offers Copy. Expand before drawing for the largest page. Tap Clear twice to erase.\nகருவி: நிறம், கோட்டின் அளவு, வடிவம் மாற்றலாம். பெரிய தாளுக்கு முதலில் விரிவாக்கவும். அழிக்க Clear இருமுறை அழுத்தவும்.", 16));
        content.addView(label("GET STARTED / தொடங்குவது\nEnable Tamilan Keyboard in Android settings, then select it. Android displays a standard warning for third-party keyboards. Use only a keyboard you trust.\nAndroid அமைப்புகளில் விசைப்பலகையை இயக்கி, தேர்ந்தெடுக்கவும்.\n\nTAMIL / தமிழ்\nTap EN / தமிழ் at the left end of the bottom key row. Tap a consonant such as க; its forms appear in the three left columns. Tap கா to replace க. Backspace tries to restore the previous consonant forms. Independent vowels appear when no consonant is active. This is direct Tamil typing, not transliteration.\nதமிழில் ஒரு மெய் எழுத்தைத் தொட்டால் அதன் வடிவங்கள் இடது பக்கத்தில் தோன்றும்.\n\nENGLISH & SYMBOLS\nThe top bar gives suggestions the full width while typing; tap space to bring back the controls. Tap the calculator icon for offline left-to-right arithmetic; The calculator shows the full calculation. Insert sends the expression and result to the editor, Done closes it. Division may be approximate, marked ≈; operations run left to right. Calculations are not saved. Tap ⇧ once for the next capital; double-tap or long-press for caps lock. Tap again to unlock. ?123 sits beside தமிழ் at the left end of the bottom key row and opens symbols; tap the page key to see three symbol pages and a fourth emoji page. ✎ at the top bar, after 🌐, opens a full-width drawing pad in a panel about 75% of the screen height: draw with your finger, then Send. Send puts the picture into the chat you are typing in: straight into that chat's own message box when it accepts pictures, otherwise into that same app's picture screen, so the drawing stays in the chat you were writing in. The picture is also copied so you can paste it. Only when no chat is involved, such as a search box, does Android's share chooser appear. Undo and Clear are beside Send, Paste sits next to Send for a chat that takes pictures only by pasting, and Save and Share sit under them for phones where Send and Paste cannot reach the chat at all: Save stores the picture in Pictures/TamilanKeyboard so it can be attached like any photo, and Share opens Android's chooser. Drawings are kept in memory only and are never recognised as text. 🌐 opens Android's keyboard chooser. To use the phone's voice typing, choose an enabled voice input or another keyboard with a microphone. The provider may need a language download; offline support and privacy depend on that provider, device and language. Test with Wi-Fi and mobile data off; this keyboard cannot guarantee how another service processes speech.\n\nSETTINGS / அமைப்புகள்\nTap ⚙ above the keys. Change height with − and + (2 dp steps; landscape keeps its own), letter size and colour. More suggestions is optional and off by default: it can offer offline words in ordinary text fields even when the app asks for no suggestions or uses autocomplete. Password, email, web address, numeric and private-input fields remain protected. Some apps do not provide usable context. Landscape has a separate height: use − and + to adjust it; increasing it can use more than half the screen. Auto caps, punctuation auto space, and word space after pause are optional and initially off. Word space after pause inserts a space for an exact offline dictionary word at the end of ordinary text. Tap Delay to choose 0.5, 1.0, 1.8 or 3.0 seconds; the default is 1.0 second. A pause in a longer word can split it, and unknown words still need the space key; turn it off if it interrupts typing. Auto caps applies to English sentence starts. Auto space may add a space after . ! ? at the end of ordinary text; it skips numbers, address-like text and restricted fields. It is a heuristic and will not suit every situation.\n\nPRIVACY & LIMITS\nThe keyboard has no internet permission and only saves words you explicitly approve. Open ⚙ → All settings for Tanglish, spelling, saved words, privacy and feedback. Optional spelling fixes apply on Space; immediate Backspace undoes them. Suggestions are offline and are disabled in restricted fields. Android still sends what you type to the selected keyboard. Suggestions use uncurated frequency lists and can be wrong or inappropriate; the only grammar hint is a possible repeated word. Review suggestions before using them. No built-in online grammar service or voice typing is included. Some editors limit cursor context and composition.\n\nWord lists are modified selections from wordfreq 3.1.1 by Robyn Speer; see Dictionary sources and licences for attribution and terms.", 16));
        ScrollView scroll = new ScrollView(this);
        scroll.setId(R.id.about_scroll); scroll.setFillViewport(true); scroll.setClipToPadding(false); scroll.addView(content);
        if (Build.VERSION.SDK_INT >= 35) {
            scroll.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                return insets;
            });
        }
        ScreenStyle.apply(content);
        heading.setTextColor(0xff512da8);
        scroll.setBackgroundColor(0xfff3f7ff);
        setContentView(scroll); scroll.requestApplyInsets();
    }
    private TextView label(String value, int size) {
        TextView text = new TextView(this); text.setText(value); text.setTextSize(size);
        int gap = (int)(8 * getResources().getDisplayMetrics().density);
        text.setPadding(0, gap, 0, gap); return text;
    }
    private void link(LinearLayout content, String title, String url, boolean last) {
        Button button = new Button(this); button.setAllCaps(false); button.setText(title);
        if (last) button.setId(R.id.about_last_app);
        button.setOnClickListener(v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)); }
            catch (ActivityNotFoundException e) { Toast.makeText(this, "No browser available / உலாவி இல்லை", Toast.LENGTH_LONG).show(); }
        });
        content.addView(button);
    }
}
