package com.rpideas.secretmessage.wifitest

import com.rpideas.secretmessage.preview.BuildConfig
import com.rpideas.secretmessage.preview.ui.ChatWording
import com.rpideas.secretmessage.preview.ui.SettingsWording

/**
 * Words for the product screens in the published app. Kept short so the chat keeps its space (owner
 * request after the 0.4.0 Internet test); the app is honest that it has not been independently
 * security-reviewed, on the start screen and in About. From 1.1.0 they follow the app's language,
 * so they are built each time they are read.
 */
internal object WifiWording {
    const val SUBTITLE = "End-to-end encrypted"
    const val NOT_REVIEWED = "Not independently security-reviewed · messages are kept until their lifetime ends"

    val chat: ChatWording
        get() = ChatWording(
            subtitle = tr(SUBTITLE),
            badge = "",
            noticeTitle = "",
            noticeBody = "",
            pairingLabel = tr("Safety code confirmed"),
            footer = "",
            emptyTitle = tr("Connected"),
            emptyBody = tr("Messages disappear from both phones after they are viewed and their timer ends."),
            settingsButtonDescription = "Settings",
        )

    val settings: SettingsWording
        get() = SettingsWording(
            title = tr("Settings"),
            // These two settings used to contradict each other: the slider said 60–300 seconds and
            // silently overruled a lifetime of 7 days. Now the lifetime below decides, and the
            // slider is what "not chosen yet" means. The words have to say that.
            timerNote = tr(
                "60 to 300 seconds, used when no lifetime is chosen below. It starts on both phones when " +
                    "the other person views your message. Choose a lifetime and that is what applies instead, " +
                    "even while you are looking at the message. Undelivered messages are removed after 30 seconds.",
            ),
            toneNote = if (BuildConfig.CALCULATOR_MODE_AVAILABLE) tr(
                "The chosen tone plays when a message arrives. A background notification keeps the connection when you switch apps. " +
                    "Calculator mode makes it generic; it never shows names or messages.",
            ) else tr(
                "The chosen tone plays when a message arrives. A required ongoing notification can keep the connection when you switch apps.",
            ),
            aboutTitle = tr("About Secret Message"),
            about = { versionLabel ->
                tr(
                    "Secret Message {0} sends text, drawn letters and pictures between two phones, end-to-end " +
                        "encrypted with MLS (mls-rs with AWS-LC). Both people compare a 20-digit safety code before " +
                        "the first chat; remembered phones with an unchanged key connect directly and can call each " +
                        "other. Messages are kept encrypted on the phone for the lifetime you choose, and are " +
                        "removed when that lifetime runs out; ending a chat does not delete them. Over the Internet the " +
                        "phones connect through a relay that forwards only encrypted data and keeps nothing; on the " +
                        "same Wi-Fi they can connect directly. This app has not been independently security-reviewed, " +
                        "and mls-rs has not had a full third-party audit.",
                    versionLabel,
                )
            },
        )
}
