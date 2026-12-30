package com.universalrp.animalvoice

import org.junit.Assert.*
import org.junit.Test
import java.net.URL

class ReferenceAudioTest {
    @Test fun allowsOnlyHttpsWikimediaHosts() {
        assertTrue(ReferenceAudio.allowed(URL("https://en.wikipedia.org/wiki/House_Crow")))
        assertTrue(ReferenceAudio.allowed(URL("https://commons.wikimedia.org/wiki/File:Caw.ogg")))
        assertTrue(ReferenceAudio.allowed(URL("https://upload.wikimedia.org/wikipedia/commons/c/caw.ogg")))
        assertTrue(ReferenceAudio.allowed(URL("https://upload.wikimedia.org:443/wikipedia/commons/c/caw.ogg")))
        assertFalse(ReferenceAudio.allowed(URL("http://upload.wikimedia.org/wikipedia/commons/c/caw.ogg")))
        assertFalse(ReferenceAudio.allowed(URL("https://upload.wikimedia.org.evil.example/caw.ogg")))
        assertFalse(ReferenceAudio.allowed(URL("https://evil@upload.wikimedia.org/caw.ogg")))
        assertFalse(ReferenceAudio.allowed(URL("https://upload.wikimedia.org:444/caw.ogg")))
        assertFalse(ReferenceAudio.allowed(URL("https://example.com/caw.ogg")))
    }

    @Test fun acceptsOnlyReuseSafeCreativeCommonsLicences() {
        assertEquals("CC BY 2.0", ReferenceAudio.licence("https://creativecommons.org/licenses/by/2.0")?.name)
        assertEquals("CC BY 3.0", ReferenceAudio.licence("https://creativecommons.org/licenses/by/3.0/")?.name)
        assertEquals("CC BY 4.0", ReferenceAudio.licence("https://creativecommons.org/licenses/by/4.0")?.name)
        assertEquals("CC BY-SA 2.0", ReferenceAudio.licence("https://creativecommons.org/licenses/by-sa/2.0/")?.name)
        assertEquals("CC BY-SA 3.0", ReferenceAudio.licence("https://creativecommons.org/licenses/by-sa/3.0/")?.name)
        assertEquals("CC BY-SA 4.0", ReferenceAudio.licence("https://creativecommons.org/licenses/by-sa/4.0/")?.name)
        assertEquals("CC0 1.0", ReferenceAudio.licence("https://creativecommons.org/publicdomain/zero/1.0/")?.name)
        assertEquals("https://creativecommons.org/publicdomain/zero/1.0/", ReferenceAudio.licence("https://creativecommons.org/publicdomain/zero/1.0")?.url)

        assertNull(ReferenceAudio.licence("https://creativecommons.org/licenses/by-nc/4.0/"))
        assertNull(ReferenceAudio.licence("https://creativecommons.org/licenses/by-nd/4.0/"))
        assertNull(ReferenceAudio.licence("https://creativecommons.org/licenses/by-nc-sa/4.0/"))
        assertNull(ReferenceAudio.licence("http://creativecommons.org/licenses/by/4.0/"))
        assertNull(ReferenceAudio.licence("https://creativecommons.org.evil.example/licenses/by/4.0/"))
        assertNull(ReferenceAudio.licence("https://creativecommons.org/licenses/by/4.0/?x=1"))
        assertNull(ReferenceAudio.licence("https://creativecommons.org/licenses/by/4.0/#fragment"))
        assertNull(ReferenceAudio.licence("not a URL"))
    }

    @Test fun acceptsOnlyApprovedAudioMimeTypes() {
        assertTrue(ReferenceAudio.validMime("audio/ogg"))
        assertTrue(ReferenceAudio.validMime("audio/ogg; codecs=vorbis"))
        assertTrue(ReferenceAudio.validMime("audio/mpeg"))
        assertTrue(ReferenceAudio.validMime("audio/wav"))
        assertTrue(ReferenceAudio.validMime("audio/x-wav"))
        assertTrue(ReferenceAudio.validMime("audio/flac"))
        assertTrue(ReferenceAudio.validMime(" AUDIO/MPEG "))

        assertFalse(ReferenceAudio.validMime(null))
        assertFalse(ReferenceAudio.validMime(""))
        assertFalse(ReferenceAudio.validMime("application/ogg"))
        assertFalse(ReferenceAudio.validMime("video/mp4"))
        assertFalse(ReferenceAudio.validMime("audio/aac"))
        assertFalse(ReferenceAudio.validMime("text/html"))
    }
}
