package com.universalrp.vocalremover.processing

import com.universalrp.vocalremover.engine.SeparatedPcm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class OutputStemModeTest {
    @Test
    fun storageRoundTripDefaultsToMusicOnly() {
        assertEquals(OutputStemMode.MUSIC_ONLY, OutputStemMode.fromStorage(null))
        assertEquals(OutputStemMode.MUSIC_ONLY, OutputStemMode.fromStorage(""))
        assertEquals(OutputStemMode.MUSIC_ONLY, OutputStemMode.fromStorage("UNKNOWN_MODE"))
        OutputStemMode.entries.forEach { mode ->
            assertEquals(mode, OutputStemMode.fromStorage(mode.name))
        }
    }

    @Test
    fun exportNamingKeepsStemsDistinctFromInstrumental() {
        val source = "Concert Recording.mp4"
        val instrumentalWav = SeparationExportNaming.wavDisplayName(source, ExportStem.INSTRUMENTAL)
        val extraWav = SeparationExportNaming.wavDisplayName(source, ExportStem.INSTRUMENTAL_EXTRA)
        val vocalsWav = SeparationExportNaming.wavDisplayName(source, ExportStem.VOCALS)
        val karaokeWav = SeparationExportNaming.wavDisplayName(source, ExportStem.KARAOKE_GUIDE)

        assertEquals("Concert Recording_instrumental.wav", instrumentalWav)
        assertEquals("Concert Recording_instrumental_extra.wav", extraWav)
        assertEquals("Concert Recording_vocals.wav", vocalsWav)
        assertEquals("Concert Recording_karaoke_guide.wav", karaokeWav)
        assertEquals(
            setOf(instrumentalWav, extraWav, vocalsWav, karaokeWav).size,
            4,
        )

        val vocalsMp3 = SeparationExportNaming.mp3DisplayName(source, ExportStem.VOCALS)
        val karaokeMp3 = SeparationExportNaming.mp3DisplayName(source, ExportStem.KARAOKE_GUIDE)
        val instrumentalMp3 = SeparationExportNaming.mp3DisplayName(source, ExportStem.INSTRUMENTAL)
        assertTrue(vocalsMp3.endsWith("_vocals.mp3"))
        assertTrue(karaokeMp3.endsWith("_karaoke_guide.mp3"))
        assertTrue(instrumentalMp3.endsWith("_instrumental.mp3"))
        assertNotEquals(vocalsMp3, instrumentalMp3)
        assertNotEquals(karaokeMp3, instrumentalMp3)
    }

    @Test
    fun primaryExportStemRespectsExtraPassAndMode() {
        assertEquals(
            ExportStem.INSTRUMENTAL,
            SeparationExportNaming.primaryExportStem(OutputStemMode.MUSIC_ONLY, extraPass = false),
        )
        assertEquals(
            ExportStem.VOCALS,
            SeparationExportNaming.primaryExportStem(OutputStemMode.VOCALS_ONLY, extraPass = false),
        )
        assertEquals(
            ExportStem.INSTRUMENTAL,
            SeparationExportNaming.primaryExportStem(OutputStemMode.BOTH_STEMS, extraPass = false),
        )
        assertEquals(
            ExportStem.KARAOKE_GUIDE,
            SeparationExportNaming.primaryExportStem(OutputStemMode.KARAOKE_GUIDE, extraPass = false),
        )
        assertEquals(
            ExportStem.INSTRUMENTAL_EXTRA,
            SeparationExportNaming.primaryExportStem(OutputStemMode.BOTH_STEMS, extraPass = true),
        )
    }

    @Test
    fun karaokeGuideMixAddsFifteenPercentVocalsAndClamps() {
        assertEquals(
            0.56f,
            ChunkedSeparationProcessor.mixKaraokeGuideSample(0.50f, 0.40f),
            1e-5f,
        )
        assertEquals(1.0f, ChunkedSeparationProcessor.mixKaraokeGuideSample(0.95f, 0.90f), 1e-6f)
        assertEquals(-1.0f, ChunkedSeparationProcessor.mixKaraokeGuideSample(-0.95f, -0.90f), 1e-6f)
        assertEquals(0.0f, ChunkedSeparationProcessor.mixKaraokeGuideSample(Float.NaN, Float.POSITIVE_INFINITY), 1e-6f)

        val mixed = ChunkedSeparationProcessor.mixKaraokeGuideChannels(
            musicChannels = arrayOf(floatArrayOf(0.4f, -0.95f), floatArrayOf(0.2f, 0.8f)),
            vocalsChannels = arrayOf(floatArrayOf(0.4f, -0.8f), floatArrayOf(-0.2f, 1.0f)),
        )
        assertEquals(2, mixed.size)
        assertEquals(0.46f, mixed[0][0], 1e-5f)
        assertEquals(-1.0f, mixed[0][1], 1e-5f)
        assertEquals(0.17f, mixed[1][0], 1e-5f)
        assertEquals(0.95f, mixed[1][1], 1e-5f)
    }

    @Test
    fun separatedPcmKeepsVocalsAndAccompanimentDistinct() {
        val vocals = arrayOf(floatArrayOf(0.75f, -0.5f))
        val music = arrayOf(floatArrayOf(0.1f, 0.2f))
        val dual = SeparatedPcm(vocalsChannels = vocals, accompanimentChannels = music, sampleRate = 44_100)
        assertEquals(0.75f, dual.vocalsChannels[0][0], 1e-6f)
        assertEquals(0.1f, dual.accompanimentChannels[0][0], 1e-6f)
        assertEquals(0.1f, dual.channels[0][0], 1e-6f)
    }

    @Test
    fun queueAdmissionPreservesSelectedOutputStemMode() {
        val plan = planQueueAdmission(
            existing = emptyList(),
            candidates = listOf(
                AudioQueueItem(
                    id = "1",
                    sourceName = "clip.mp4",
                    sourceUri = "content://media/1",
                    profile = ProcessingProfile.BALANCED,
                    outputStemMode = OutputStemMode.KARAOKE_GUIDE,
                ),
            ),
            maxPendingItems = 10,
        )
        assertEquals(1, plan.acceptedItems.size)
        assertEquals(OutputStemMode.KARAOKE_GUIDE, plan.acceptedItems[0].outputStemMode)
        assertEquals("", plan.acceptedItems[0].vocalsOutputUri)
    }

    @Test
    fun privateSourceCopyRecoveryFindsMultiFormatSourceAndIgnoresPartFiles() {
        val workDir = createTempDirectory("source-recovery-test").toFile()
        try {
            File(workDir, "source.mp4.part").writeBytes(byteArrayOf(1, 2, 3))
            assertEquals(null, PrivateSourceCopyRecovery.findExisting("", workDir))

            val mp4 = File(workDir, "source.mp4").apply { writeBytes(byteArrayOf(4, 5, 6, 7)) }
            assertEquals(mp4, PrivateSourceCopyRecovery.findExisting("/missing/old/path", workDir))
        } finally {
            workDir.deleteRecursively()
        }
    }
}
