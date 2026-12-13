package com.universalrp.pulseeq.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SongNamesTest {
    private val storage = "com.android.externalstorage.documents"

    @Test fun phoneStorageIdsCarryTheFileName() {
        assertEquals(
            "Dhilip Varman - Ponvaanam.m4a",
            SongNames.fromDocumentId(storage, "primary:Download/YTDLnis/Audio/Dhilip Varman - Ponvaanam.m4a"),
        )
        assertEquals("song.mp3", SongNames.fromDocumentId(storage, "primary:song.mp3"))
        assertEquals("#தமிழ் திரை - மெதுவா.m4a", SongNames.fromDocumentId(storage, "1A2B-3C4D:Music/#தமிழ் திரை - மெதுவா.m4a"))
    }

    @Test fun opaqueOrMissingIdsAreLeftToTheProvider() {
        assertNull(SongNames.fromDocumentId("com.android.providers.media.documents", "audio:1234"))
        assertNull(SongNames.fromDocumentId("com.android.providers.downloads.documents", "msf:77"))
        assertNull(SongNames.fromDocumentId(storage, null))
        assertNull(SongNames.fromDocumentId(storage, "  "))
        assertNull(SongNames.fromDocumentId(storage, "primary:Music/"))
        assertNull(SongNames.fromDocumentId(null, "primary:Music/song.mp3"))
    }

    @Test fun listNamesDropOnlyAnAudioExtension() {
        assertEquals("Dhilip Varman - Ponvaanam", SongNames.display("Dhilip Varman - Ponvaanam.m4a"))
        assertEquals("LOUD", SongNames.display("LOUD.MP3"))
        assertEquals("K6 | REMIX SONG", SongNames.display(" K6 | REMIX SONG.opus "))
        // A dot inside the title is part of the title, not an extension.
        assertEquals("Vol. 2 live", SongNames.display("Vol. 2 live"))
        assertEquals("notes.txt", SongNames.display("notes.txt"))
        assertEquals("Mr. X", SongNames.display("Mr. X.flac"))
    }

    @Test fun aNameThatIsOnlyAnExtensionStaysVisible() {
        assertEquals(".mp3", SongNames.display(".mp3"))
        assertEquals("", SongNames.display(""))
    }
}
