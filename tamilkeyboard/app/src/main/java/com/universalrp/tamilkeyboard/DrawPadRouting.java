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
 * <p>So the only three things Send may do, in this order, are: hand the picture to the composer that
 * asked for the keyboard; hand it to the app that owns that composer; or — only when neither can take
 * a picture — open the system chooser. {@link DrawPadActions} performs the route this class chooses.
 */
final class DrawPadRouting {

    /**
     * The four ways a drawing can leave the pad, in the order they are tried.
     *
     * <p>{@link #HOST} and {@link #CLIPBOARD} are both "the app the person is typing in" — the
     * difference is whether that app can take a picture at all. WhatsApp cannot, and Android offers
     * no way for any keyboard to add a picture to one of its chats; its only picture entry points are
     * its own attach control and Android's share UI, whose WhatsApp entry is "Send to…", a new
     * conversation. So for such an app the honest, finishable answer is the clipboard.
     */
    enum Route {
        /** The message box itself took the picture ({@code commitContent}). */
        EDITOR,
        /** The app that owns the message box takes pictures, and was offered this one. */
        HOST,
        /** The app owns a message box but takes no pictures: leave the drawing pasteable for it. */
        CLIPBOARD,
        /** No app to aim at (a search box, a browser page), so the person picks one. */
        CHOOSER
    }

    private DrawPadRouting() { }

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
     * Which route to try, given what the editor did and which app owns it.
     *
     * @param editorAccepted true when {@code commitContent} put the picture in the composer itself
     * @param hostPackage    the owning app's package, already cleaned, or null if unknown
     */
    static Route route(boolean editorAccepted, String hostPackage) {
        if (editorAccepted) return Route.EDITOR;
        // Cleaned here as well as at the call site: a blank name is not a package to aim at, and a
        // route decision must not depend on which caller remembered to trim it.
        return clean(hostPackage) == null ? Route.CHOOSER : Route.HOST;
    }

    /**
     * The route actually taken once the app has been asked whether it accepts pictures.
     *
     * @param route  what {@link #route} decided
     * @param offers true when that app resolved a picture-taking activity ({@code ACTION_SEND} with
     *               {@code image/png}); false means the app has no way to receive a picture
     */
    static Route resolve(Route route, boolean offers) {
        if (route == Route.HOST && !offers) return Route.CLIPBOARD;
        return route;
    }

    /**
     * True when the picture has gone somewhere the person can see it, so the pad may close.
     *
     * <p>Every route counts only when something actually took the picture: a host that has no
     * activity for a picture answers false and {@link DrawPadActions} moves on to the chooser. The
     * pad closing with nothing taken is the v1.6 bug, and this is the one place that answers it.
     */
    static boolean closesPadAfter(boolean taken) {
        return taken;
    }
}
