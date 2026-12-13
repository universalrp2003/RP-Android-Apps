package com.universalrp.pulseeq.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioFolderRulesTest {
    private val byName = Comparator<String> { a, b -> AudioFolderRules.compareNames(a, b) }

    @Test fun audioMimeTypesAreSongsWhateverTheExtension() {
        assertTrue(AudioFolderRules.isSong("Dhilip Varman - Ponvaanam.m4a", "audio/mp4"))
        assertTrue(AudioFolderRules.isSong("#தமிழ் திரை - மெதுவா.m4a", "audio/mp4"))
        assertTrue(AudioFolderRules.isSong("recording", "audio/mpeg"))
        assertTrue(AudioFolderRules.isSong("voice.ogg", "application/ogg"))
        assertTrue(AudioFolderRules.isSong("LOUD.MP3", "AUDIO/MPEG"))
    }

    @Test fun genericMimeTypesFallBackToTheExtension() {
        assertTrue(AudioFolderRules.isSong("song.flac", "application/octet-stream"))
        assertTrue(AudioFolderRules.isSong("song.OPUS", null))
        assertTrue(AudioFolderRules.isSong("song.mp3", ""))
        assertFalse(AudioFolderRules.isSong("notes.txt", "application/octet-stream"))
        assertFalse(AudioFolderRules.isSong("mp3", null))
        assertFalse(AudioFolderRules.isSong(null, null))
    }

    @Test fun otherFilesPlaylistsAndHiddenEntriesAreNotSongs() {
        assertFalse(AudioFolderRules.isSong("cover.jpg", "image/jpeg"))
        assertFalse(AudioFolderRules.isSong("clip.mp4", "video/mp4"))
        assertFalse(AudioFolderRules.isSong("song.mp3", "text/plain"))
        assertFalse(AudioFolderRules.isSong("all.m3u", "audio/x-mpegurl"))
        assertFalse(AudioFolderRules.isSong("all.m3u8", "audio/mpegurl"))
        assertFalse(AudioFolderRules.isSong("radio.pls", "audio/x-scpls"))
        assertFalse(AudioFolderRules.isSong("list.m3u", "application/octet-stream"))
        assertFalse(AudioFolderRules.isSong(".trashed-1700000000-song.mp3", "audio/mpeg"))
    }

    @Test fun namesSortLikeAFileManager() {
        val names = listOf(
            "10 - last.mp3",
            "BrutishHeavyMusic - PSYTRANCE.m4a",
            "2 - second.mp3",
            "ayngaran Music - Endhan Nenjil.m4a",
            "1 - first.mp3",
            "4K Cinemas Music - Nila Kaayuthu.m4a",
            "#தமிழ் திரை - மெதுவா.m4a",
            "7by7 Music Style - Naan Pokkiri.m4a",
        )

        val sorted = names.sortedWith(byName)

        assertEquals(
            listOf(
                "#தமிழ் திரை - மெதுவா.m4a",
                "1 - first.mp3",
                "2 - second.mp3",
                "4K Cinemas Music - Nila Kaayuthu.m4a",
                "7by7 Music Style - Naan Pokkiri.m4a",
                "10 - last.mp3",
                "ayngaran Music - Endhan Nenjil.m4a",
                "BrutishHeavyMusic - PSYTRANCE.m4a",
            ),
            sorted,
        )
    }

    @Test fun comparisonIsAStableTotalOrder() {
        assertEquals(0, AudioFolderRules.compareNames("Track 7.mp3", "Track 7.mp3"))
        assertTrue(AudioFolderRules.compareNames("Track 7.mp3", "Track 07.mp3") != 0)
        assertEquals(
            -AudioFolderRules.compareNames("Track 7.mp3", "Track 07.mp3").coerceIn(-1, 1),
            AudioFolderRules.compareNames("Track 07.mp3", "Track 7.mp3").coerceIn(-1, 1),
        )
        assertTrue(AudioFolderRules.compareNames("Song", "Song 2") < 0)
        assertTrue(AudioFolderRules.compareNames("song 9", "Song 10") < 0)
        assertTrue(AudioFolderRules.compareNames("a99999999999999999999", "a100000000000000000000") < 0)
    }

    @Test fun shuffledNamesAlwaysSortToTheSameOrder() {
        val names = (1..40).map { "Track $it.mp3" } + listOf("track 3.MP3", "Track 003.mp3", "Intro.mp3", "zz.mp3")
        val expected = names.sortedWith(byName)
        val random = java.util.Random(20261213L)

        repeat(25) {
            val shuffled = names.shuffled(random)
            assertEquals(expected, shuffled.sortedWith(byName))
        }
    }
}
