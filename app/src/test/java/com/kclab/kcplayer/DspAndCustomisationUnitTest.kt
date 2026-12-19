package com.kclab.kcplayer

import com.kclab.kcplayer.data.model.HeadphoneChannelEffect
import com.kclab.kcplayer.data.model.VoiceChangerPreset
import com.kclab.kcplayer.player.AudioDspConfig
import com.kclab.kcplayer.player.AudioDspEngine
import com.kclab.kcplayer.player.EqualizerPresetCatalog
import com.kclab.kcplayer.ui.components.AppLogoStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DspAndCustomisationUnitTest {

    @Test
    fun equalizerCatalog_containsAllPresets_andNormalizesLegacyAlias() {
        assertTrue(EqualizerPresetCatalog.presetNames.size >= 20)
        assertTrue(EqualizerPresetCatalog.presetNames.contains("Flat"))
        assertTrue(EqualizerPresetCatalog.presetNames.contains("Sub-Bass"))
        assertTrue(EqualizerPresetCatalog.presetNames.contains("Cinema"))
        assertTrue(EqualizerPresetCatalog.presetNames.contains("Custom"))
        assertEquals("Vocal Boost", EqualizerPresetCatalog.normalizePresetName("Vocal"))
        assertEquals("Bass Boost", EqualizerPresetCatalog.normalizePresetName("bass boost"))

        val edmBands = EqualizerPresetCatalog.bandsForPreset("EDM")
        assertEquals(5, edmBands.size)
        assertTrue((edmBands[0] ?: 0) > 500)
    }

    @Test
    fun equalizerPreAmp_matchesVlcUnityGainForFlat() {
        val flatTenBands = List(10) { 0f }
        val preAmp = AudioDspEngine.computeEqualizerPreAmpDb(flatTenBands)
        assertEquals(12.0f, preAmp, 0.01f)

        val heavyBoost = List(10) { 10f }
        val boostPreAmp = AudioDspEngine.computeEqualizerPreAmpDb(heavyBoost)
        assertTrue(boostPreAmp in 7.5f..12.0f)
    }

    @Test
    fun compositeEq_combinesBassBoostAndKaraokeVocalCut() {
        val bassOnly = AudioDspEngine.computeComposite10BandEqDb(
            AudioDspConfig(equalizerEnabled = true, bassBoostStrength = 1000)
        )
        assertTrue(bassOnly[0] > 7.0f)

        val karaoke = AudioDspEngine.computeComposite10BandEqDb(
            AudioDspConfig(karaokeEnabled = true, karaokeStrength = 1.0f)
        )
        assertTrue("Vocal core 1kHz band must be strongly attenuated", karaoke[5] <= -12.0f)
    }

    @Test
    fun vlcMediaOptions_buildExpectedNativeFiltersAndRouting() {
        val cfg = AudioDspConfig(
            surround3DEnabled = true,
            surround3DStrength = 0.8f,
            loudnessNormalizationEnabled = true,
            stereoWidening = 0.5f,
            voiceChangerPreset = VoiceChangerPreset.ROBOT,
            headphoneChannelEffect = HeadphoneChannelEffect.CROSSFEED
        )
        val opts = AudioDspEngine.buildVlcMediaAudioOptions(cfg)
        assertTrue(opts.contains(":stereo-mode=5"))
        assertTrue(opts.any { it.startsWith(":audio-filter=") && it.contains("spatializer") && it.contains("normvol") && it.contains("stereo_widen") && it.contains("chorus_flanger") })
        assertTrue(opts.contains(":no-audio-time-stretch"))
    }

    @Test
    fun customisationConfigAndLogoStyle_resolveDefaultsAndKeys() {
        val fontOption = com.kclab.kcplayer.ui.theme.AppFontCatalog.byKey("plus_jakarta")
        assertEquals("plus_jakarta", fontOption.key)
        assertEquals(7, com.kclab.kcplayer.ui.theme.AppFontCatalog.options.size)
        val builtTypo = com.kclab.kcplayer.ui.theme.buildAppTypography("outfit", 1.1f)
        assertEquals(22f, builtTypo.titleLarge.fontSize.value, 0.01f)

        assertEquals(AppLogoStyle.SYSTEM_THEME, AppLogoStyle.fromKey(null))
        assertEquals(AppLogoStyle.SYSTEM_THEME, AppLogoStyle.fromKey("unknown"))
        assertEquals(AppLogoStyle.DARK_CIRCLE, AppLogoStyle.fromKey("dark_circle"))
        assertEquals(AppLogoStyle.LIGHT_CIRCLE, AppLogoStyle.fromKey("LIGHT_CIRCLE"))
        assertEquals(5, AppLogoStyle.entries.size)

        assertEquals(4, AudioAlbumArtStyle.entries.size)
        assertEquals(AudioAlbumArtStyle.ROUNDED_CARD, AudioAlbumArtStyle.fromKey(null))
        assertEquals(AudioAlbumArtStyle.DISC_STYLE, AudioAlbumArtStyle.fromKey("disc_style"))
        assertEquals(AudioAlbumArtStyle.CIRCLE_ART, AudioAlbumArtStyle.fromKey("CIRCLE_ART"))
        assertEquals(AudioAlbumArtStyle.VINYL_SLEEVE, AudioAlbumArtStyle.fromKey("vinyl_sleeve"))

        val defaults = AppCustomizationConfig()
        assertFalse(defaults.customisationEnabled)
        assertEquals("plus_jakarta", defaults.appFontKey)
        assertEquals(1.0f, defaults.appFontScale, 0.001f)
        assertEquals(AppLogoStyle.SYSTEM_THEME, defaults.appLogoStyle)
        assertEquals(AudioAlbumArtStyle.ROUNDED_CARD, defaults.audioAlbumArtStyle)
        assertTrue(defaults.showTopBarLogo)
        assertFalse(defaults.navBarIndicatorPill)
        assertFalse(defaults.navBarHeightDp < 50)
    }

    @Test
    fun virtualShorts_onlyAppliesAbove2m30AndPicksPeakCluster() {
        val baseItem = com.kclab.kcplayer.data.model.MediaItem(
            id = "vid_test_1",
            title = "Sample Video",
            fileName = "sample.mp4",
            filePath = "/storage/emulated/0/Movies/sample.mp4",
            folderName = "Movies",
            uri = "content://media/external/video/media/1",
            mediaType = com.kclab.kcplayer.data.model.MediaType.VIDEO,
            durationMs = 150_000L
        )
        // Strictly <= 2:30 (150_000 ms) must play completely without Virtual Shorts clipping
        assertEquals(150_000L, com.kclab.kcplayer.util.SilentSubjectFramingHelper.COMPLETE_VIDEO_MAX_DURATION_MS)
        assertTrue(com.kclab.kcplayer.util.SilentSubjectFramingHelper.shouldPlayCompleteVideo(baseItem))

        // > 2:30 (151_000 ms) becomes a Virtual Short
        val longItem = baseItem.copy(id = "vid_test_2", durationMs = 151_000L)
        assertFalse(com.kclab.kcplayer.util.SilentSubjectFramingHelper.shouldPlayCompleteVideo(longItem))

        // Peak selector should lock onto the high-energy cluster around 120s..150s inside a 240s video
        val probeTimes = LongArray(10) { idx -> 20_000L + idx * 20_000L }
        val audioScores = doubleArrayOf(0.08, 0.10, 0.12, 0.15, 0.88, 0.96, 0.91, 0.22, 0.11, 0.09)
        val videoScores = doubleArrayOf(0.15, 0.18, 0.20, 0.25, 0.82, 0.95, 0.87, 0.30, 0.14, 0.12)
        val peakWindow = com.kclab.kcplayer.util.VirtualShortsSmartEngine.selectBestPeakWindowFromScores(
            probeTimesMs = probeTimes,
            audioScores = audioScores,
            videoScores = videoScores,
            totalDurationMs = 240_000L
        )!!
        assertTrue("Peak start (${peakWindow.first}) should begin near climax", peakWindow.first in 90_000L..140_000L)
        val span = peakWindow.second - peakWindow.first
        assertTrue(
            "Virtual short span ($span) must be within 18s..42s",
            span in com.kclab.kcplayer.util.VirtualShortsSmartEngine.MIN_CLIP_MS..com.kclab.kcplayer.util.VirtualShortsSmartEngine.MAX_CLIP_MS
        )
    }
}
