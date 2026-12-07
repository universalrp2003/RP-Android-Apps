package com.universalrp.tamilkeyboard;

/**
 * Where Send offers the drawing, decided by name only so it can be tested without Android.
 *
 * <p>The owner's corrections on 6–7 December 2026 arrived in this order, and each one is a rule here:
 *
 * <ul>
 *   <li>"the draw pad not need save copy done button, just need send button" — one button, no
 *       save/copy/done.
 *   <li>"draw picture and click send is not working its close the draw pad and shows letter
 *       keyboard" — Send must never end by quietly returning to the letter keys.
 *   <li>"If i draw inside whatsapp chat and send it opens contact list" — a drawing made in a chat
 *       belongs to that chat, not to a chooser that offers WhatsApp's own "Send to…" target
 *       (a new conversation).
 *   <li>and, from Play Store: a drawing made where no chat is involved opening the system chooser
 *       "that was correct".
 * </ul>
 *
 * <p>So Send may do only three things, and never a fourth: hand the picture to the composer that
 * asked for the keyboard; leave it on the clipboard and name the chat to paste it in when that chat
 * can only take pictures through a share target; or, when the app has no picture door at all, open
 * the system chooser. {@link DrawPadActions} performs the route this class chooses.
 */
final class DrawPadRouting {

    /**
     * The three ways a drawing can leave the pad.
     *
     * <p>{@link #CLIPBOARD} exists because of what Android actually offers. A keyboard can insert a
     * picture into another app only when that app's text box opts in ({@code commitContent}), which
     * WhatsApp does not do. The only other picture door WhatsApp opens is its share target — the
     * "Send to…" contact list, i.e. a *new* conversation — and starting another app's share target is
     * never the same as adding the picture to the chat that is already open. So the honest, finishable
     * answer there is the clipboard, with the pad saying where to paste it.
     *
     * <p>An app with no picture door at all (Play Store's search box) is not a chat, so Send uses
     * Android's chooser instead, which is the behaviour the owner confirmed was correct.
     */
    enum Route {
        /** The message box itself took the picture ({@code commitContent}). */
        EDITOR,
        /** The app can receive pictures, but only through its share target: leave it pasteable. */
        CLIPBOARD,
        /** The app has no picture door at all, or there is no app to aim at: the person picks one. */
        CHOOSER
    }

    /**
     * A package name as Android reports it, or null when it reports nothing usable.
     *
     * <p>{@code EditorInfo.packageName} is null in many real apps, and some report the blank string;
     * neither is a package to aim an intent at, and aiming at one would fail after the person has
     * already been told the drawing was sent.
     */
    static String clean(String packageName) {
        if (packageName == null) return null;
        String trimmed = packageName.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * Which route Send takes, given what the editor did and what the host app can accept.
     *
     * @param editorAccepted true when {@code commitContent} put the picture in the composer itself
     * @param hostPackage    the owning app's package as Android reported it, or null
     * @param hostTakesPicture true when that app resolves an activity that receives {@code image/png}
     */
    static Route route(boolean editorAccepted, String hostPackage, boolean hostTakesPicture) {
        if (editorAccepted) return Route.EDITOR;
        // Cleaned here as well as at the call site: a blank name is not a package, and a route must
        // not depend on which caller remembered to trim it.
        if (clean(hostPackage) == null) return Route.CHOOSER;
        // A picture door means a share target, and a share target starts a new conversation. Do not
        // open it behind the person's back: leave the drawing pasteable and name the app instead.
        return hostTakesPicture ? Route.CLIPBOARD : Route.CHOOSER;
    }

    /**
     * True when the picture has gone somewhere the person can see it, so the pad may close.
     *
     * <p>Every route counts only when something actually took the picture: with no surface to take
     * it, {@link DrawPadActions} keeps the pad open and says why. The pad closing with nothing taken
     * is the v1.6 bug, and this is the one place that answers it.
     */
    static boolean closesPadAfter(boolean taken) {
        return taken;
    }
}
