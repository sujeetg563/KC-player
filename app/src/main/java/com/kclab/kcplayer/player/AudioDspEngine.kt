package com.kclab.kcplayer.player

import android.media.audiofx.BassBoost
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import com.kclab.kcplayer.data.model.HeadphoneChannelEffect
import com.kclab.kcplayer.data.model.VoiceChangerPreset
import kotlin.math.roundToInt

/**
 * Shared 5-band Equalizer preset catalog (millibels: -1500 .. +1500 = -15dB .. +15dB).
 */
object EqualizerPresetCatalog {
    val presetNames: List<String> = listOf(
        "Flat",
        "Bass Boost",
        "Sub-Bass",
        "Treble Boost",
        "Vocal Boost",
        "Rock",
        "Pop",
        "Jazz",
        "Classical",
        "Dance",
        "EDM",
        "Hip-Hop",
        "R&B / Soul",
        "Acoustic",
        "Heavy Metal",
        "Indie",
        "Cinema",
        "Podcast",
        "Night Mode",
        "Soft",
        "Custom"
    )

    private val presetMap: Map<String, Map<Int, Int>> = mapOf(
        "flat" to mapOf(0 to 0, 1 to 0, 2 to 0, 3 to 0, 4 to 0),
        "bass boost" to mapOf(0 to 900, 1 to 650, 2 to 150, 3 to 50, 4 to 100),
        "sub-bass" to mapOf(0 to 1150, 1 to 750, 2 to 100, 3 to -50, 4 to 50),
        "treble boost" to mapOf(0 to 50, 1 to 100, 2 to 300, 3 to 750, 4 to 1050),
        "vocal boost" to mapOf(0 to -250, 1 to 150, 2 to 800, 3 to 650, 4 to 200),
        "vocal" to mapOf(0 to -250, 1 to 150, 2 to 800, 3 to 650, 4 to 200),
        "rock" to mapOf(0 to 650, 1 to 350, 2 to -150, 3 to 450, 4 to 700),
        "pop" to mapOf(0 to -150, 1 to 400, 2 to 600, 3 to 450, 4 to -100),
        "jazz" to mapOf(0 to 450, 1 to 250, 2 to -200, 3 to 300, 4 to 550),
        "classical" to mapOf(0 to 550, 1 to 350, 2 to -100, 3 to 400, 4 to 650),
        "dance" to mapOf(0 to 800, 1 to 450, 2 to 150, 3 to 500, 4 to 750),
        "edm" to mapOf(0 to 950, 1 to 550, 2 to -100, 3 to 650, 4 to 900),
        "hip-hop" to mapOf(0 to 900, 1 to 700, 2 to 50, 3 to 200, 4 to 450),
        "r&b / soul" to mapOf(0 to 650, 1 to 500, 2 to 250, 3 to 200, 4 to 450),
        "acoustic" to mapOf(0 to 350, 1 to 200, 2 to 350, 3 to 500, 4 to 400),
        "heavy metal" to mapOf(0 to 750, 1 to 250, 2 to -350, 3 to 600, 4 to 850),
        "indie" to mapOf(0 to 300, 1 to 150, 2 to 350, 3 to 550, 4 to 350),
        "cinema" to mapOf(0 to 750, 1 to 400, 2 to 250, 3 to 500, 4 to 650),
        "podcast" to mapOf(0 to -400, 1 to 150, 2 to 750, 3 to 600, 4 to 100),
        "night mode" to mapOf(0 to -350, 1 to 250, 2 to 450, 3 to 300, 4 to -250),
        "soft" to mapOf(0 to -150, 1 to -50, 2 to 150, 3 to -100, 4 to -200)
    )

    fun normalizePresetName(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.equals("Vocal", ignoreCase = true)) return "Vocal Boost"
        return presetNames.firstOrNull { it.equals(trimmed, ignoreCase = true) } ?: "Flat"
    }

    fun bandsForPreset(presetName: String): Map<Int, Int> {
        return presetMap[presetName.trim().lowercase()] ?: mapOf(0 to 0, 1 to 0, 2 to 0, 3 to 0, 4 to 0)
    }
}

data class AudioDspConfig(
    val equalizerEnabled: Boolean = false,
    val bandLevels: Map<Int, Int> = mapOf(0 to 0, 1 to 0, 2 to 0, 3 to 0, 4 to 0),
    val bassBoostStrength: Int = 0,
    val virtualizerStrength: Int = 0,
    val surround3DEnabled: Boolean = false,
    val surround3DStrength: Float = 0.65f,
    val slowReverbEnabled: Boolean = false,
    val reverbWetMix: Float = 0.45f,
    val voiceChangerPreset: VoiceChangerPreset = VoiceChangerPreset.NORMAL,
    val headphoneChannelEffect: HeadphoneChannelEffect = HeadphoneChannelEffect.NORMAL,
    val karaokeEnabled: Boolean = false,
    val karaokeStrength: Float = 0.85f,
    val channelBalance: Float = 0f,
    val stereoWidening: Float = 0f,
    val downmixToMono: Boolean = false,
    val loudnessNormalizationEnabled: Boolean = false,
    val audioPassthroughEnabled: Boolean = false,
    val volumeBoost: Float = 1.0f,
    val dynamicAutoPanPhase: Float = 0f
) {
    val hasAnyAcousticEqEffect: Boolean
        get() = equalizerEnabled ||
            bassBoostStrength > 0 ||
            surround3DEnabled ||
            slowReverbEnabled ||
            karaokeEnabled ||
            voiceChangerPreset != VoiceChangerPreset.NORMAL ||
            stereoWidening > 0.05f ||
            loudnessNormalizationEnabled

    fun structuralFilterSignature(): String {
        val panModeBucket = when {
            downmixToMono -> "mono"
            headphoneChannelEffect != HeadphoneChannelEffect.NORMAL -> headphoneChannelEffect.name
            channelBalance <= -0.65f -> "bal_left"
            channelBalance >= 0.65f -> "bal_right"
            else -> "stereo"
        }
        return listOf(
            panModeBucket,
            surround3DEnabled.toString(),
            (surround3DStrength * 10).roundToInt().toString(),
            slowReverbEnabled.toString(),
            (reverbWetMix * 10).roundToInt().toString(),
            voiceChangerPreset.name,
            (stereoWidening > 0.08f).toString(),
            loudnessNormalizationEnabled.toString(),
            audioPassthroughEnabled.toString()
        ).joinToString("|")
    }
}

/**
 * Pure acoustic & LibVLC DSP configuration builder plus safe Android AudioEffect hardware wrapper.
 */
class AudioDspEngine {

    private var boundSessionId: Int = -1
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var presetReverb: PresetReverb? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    fun applyAndroidAudioEffects(sessionId: Int, config: AudioDspConfig) {
        val targetSession = if (sessionId > 0) sessionId else 0
        val needsBass = config.bassBoostStrength > 0
        val needsVirt = config.surround3DEnabled ||
            config.stereoWidening > 0.05f ||
            config.virtualizerStrength > 0 ||
            config.headphoneChannelEffect == HeadphoneChannelEffect.CROSSFEED ||
            config.headphoneChannelEffect == HeadphoneChannelEffect.AUTO_PAN_8D
        val needsReverb = config.slowReverbEnabled || config.surround3DEnabled
        val needsLoudness = config.loudnessNormalizationEnabled || config.volumeBoost > 1.02f

        if (!needsBass && !needsVirt && !needsReverb && !needsLoudness && boundSessionId == -1) {
            return
        }

        if (boundSessionId != targetSession) {
            release()
            boundSessionId = targetSession
        }

        // 1. Hardware BassBoost
        runCatching {
            if (needsBass) {
                val fx = bassBoost ?: BassBoost(0, targetSession).also { bassBoost = it }
                if (fx.strengthSupported) {
                    fx.setStrength(config.bassBoostStrength.coerceIn(0, 1000).toShort())
                }
                fx.enabled = true
            } else {
                bassBoost?.enabled = false
            }
        }

        // 2. Hardware Virtualizer (3D Surround, Stereo Widening, Crossfeed, 8D)
        runCatching {
            if (needsVirt) {
                val fx = virtualizer ?: Virtualizer(0, targetSession).also { virtualizer = it }
                val virtStrength = when {
                    config.headphoneChannelEffect == HeadphoneChannelEffect.AUTO_PAN_8D -> {
                        val mod = ((kotlin.math.abs(config.dynamicAutoPanPhase) * 350f) + 600f).roundToInt()
                        mod.coerceIn(300, 1000)
                    }
                    config.surround3DEnabled -> (config.surround3DStrength * 1000f).roundToInt().coerceIn(250, 1000)
                    config.headphoneChannelEffect == HeadphoneChannelEffect.CROSSFEED -> 700
                    else -> maxOf(config.virtualizerStrength, (config.stereoWidening * 950f).roundToInt()).coerceIn(0, 1000)
                }
                if (fx.strengthSupported) {
                    fx.setStrength(virtStrength.toShort())
                }
                fx.enabled = true
            } else {
                virtualizer?.enabled = false
            }
        }

        // 3. Hardware PresetReverb (Slow + Reverb Hall / Subtle 3D Room)
        runCatching {
            if (needsReverb) {
                val fx = presetReverb ?: PresetReverb(0, targetSession).also { presetReverb = it }
                fx.preset = when {
                    config.slowReverbEnabled && config.reverbWetMix >= 0.45f -> PresetReverb.PRESET_LARGEHALL
                    config.slowReverbEnabled -> PresetReverb.PRESET_PLATE
                    else -> PresetReverb.PRESET_MEDIUMHALL
                }
                fx.enabled = true
            } else {
                presetReverb?.enabled = false
            }
        }

        // 4. Hardware LoudnessEnhancer (Loudness Normalization + Pre-Amp Volume Boost)
        runCatching {
            if (needsLoudness) {
                val fx = loudnessEnhancer ?: LoudnessEnhancer(targetSession).also { loudnessEnhancer = it }
                val normBoostMb = if (config.loudnessNormalizationEnabled) 450 else 0
                val extraPreampMb = ((config.volumeBoost - 1.0f).coerceIn(0f, 1.0f) * 900f).roundToInt()
                fx.setTargetGain((normBoostMb + extraPreampMb).coerceIn(0, 1350))
                fx.enabled = true
            } else {
                loudnessEnhancer?.enabled = false
            }
        }
    }

    fun release() {
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { presetReverb?.release() }
        runCatching { loudnessEnhancer?.release() }
        bassBoost = null
        virtualizer = null
        presetReverb = null
        loudnessEnhancer = null
        boundSessionId = -1
    }

    companion object {
        /**
         * LibVLC's internal EQ applies ~12 dB of headroom scaling when Equalizer is active
         * (its own Flat preset uses preAmp = 12.0f dB). Leaving preAmp at 0f drops volume noticeably
         * whenever EQ turns ON. This formula preserves exact unity loudness for Flat (+12 dB)
         * and prevents volume dips or harsh clipping on custom presets.
         */
        fun computeEqualizerPreAmpDb(bandDbValues: List<Float>): Float {
            if (bandDbValues.isEmpty()) return 12.0f
            val avgDb = bandDbValues.average().toFloat()
            val maxPositive = bandDbValues.maxOrNull()?.coerceAtLeast(0f) ?: 0f
            val compensated = 12.0f - (maxPositive * 0.22f) - (avgDb.coerceAtMost(0f) * 0.45f)
            return compensated.coerceIn(7.5f, 16.5f)
        }

        /**
         * Computes a unified 10-band ISO equalizer response (dB) merging user 5-band EQ +
         * active Bass Boost, 3D Surround air, Slow+Reverb warmth, Voice Changer timbre,
         * and Karaoke center-vocal suppression.
         */
        fun computeComposite10BandEqDb(config: AudioDspConfig): FloatArray {
            val out = FloatArray(10)

            // 1. User 5-band EQ interpolated cleanly across VLC's 10 ISO bands
            // 5-band centers roughly align to: 0(60Hz)->[0,1], 1(230Hz)->[2,3], 2(910Hz)->[4,5], 3(3.6kHz)->[6,7], 4(14kHz)->[8,9]
            if (config.equalizerEnabled) {
                val b0 = (config.bandLevels[0] ?: 0) / 100f
                val b1 = (config.bandLevels[1] ?: 0) / 100f
                val b2 = (config.bandLevels[2] ?: 0) / 100f
                val b3 = (config.bandLevels[3] ?: 0) / 100f
                val b4 = (config.bandLevels[4] ?: 0) / 100f
                val ten = floatArrayOf(
                    b0,
                    (b0 * 0.75f + b1 * 0.25f),
                    (b0 * 0.20f + b1 * 0.80f),
                    (b1 * 0.70f + b2 * 0.30f),
                    (b1 * 0.20f + b2 * 0.80f),
                    b2,
                    (b2 * 0.35f + b3 * 0.65f),
                    b3,
                    (b3 * 0.45f + b4 * 0.55f),
                    b4
                )
                for (i in 0 until 10) out[i] += ten[i]
            }

            // 2. Bass Boost (+sub-bass punch without mud)
            if (config.bassBoostStrength > 0) {
                val norm = config.bassBoostStrength.coerceIn(0, 1000) / 1000f
                val bassCurve = floatArrayOf(8.5f, 7.5f, 4.8f, 1.8f, 0f, 0f, 0f, 0.5f, 1.0f, 0.8f)
                for (i in 0 until 10) out[i] += bassCurve[i] * norm
            }

            // 3. 3D Surround / Stereo Widening subtle spatial V-lift
            if (config.surround3DEnabled || config.stereoWidening > 0.08f) {
                val depth = maxOf(
                    if (config.surround3DEnabled) config.surround3DStrength else 0f,
                    config.stereoWidening * 0.85f
                ).coerceIn(0f, 1f)
                val surroundCurve = floatArrayOf(2.2f, 1.8f, 0.6f, -0.8f, -1.2f, -0.5f, 1.0f, 2.2f, 2.8f, 3.0f)
                for (i in 0 until 10) out[i] += surroundCurve[i] * depth
            }

            // 4. Slow + Reverb warm dream shaping
            if (config.slowReverbEnabled) {
                val mix = config.reverbWetMix.coerceIn(0.1f, 0.9f)
                val slowCurve = floatArrayOf(2.5f, 2.8f, 1.8f, 0.5f, -0.4f, -0.8f, -1.2f, -1.8f, -2.4f, -3.0f)
                for (i in 0 until 10) out[i] += slowCurve[i] * (0.65f + mix * 0.35f)
            }

            // 5. Voice Changer spectral formant sculpting
            when (config.voiceChangerPreset) {
                VoiceChangerPreset.NORMAL -> Unit
                VoiceChangerPreset.CHIPMUNK, VoiceChangerPreset.HELIUM -> {
                    val bright = floatArrayOf(-3.5f, -2.5f, -1.0f, 0.5f, 1.5f, 2.5f, 3.8f, 4.2f, 3.0f, 2.0f)
                    for (i in 0 until 10) out[i] += bright[i]
                }
                VoiceChangerPreset.DEEP -> {
                    val deep = floatArrayOf(7.0f, 6.5f, 4.5f, 2.0f, 0f, -1.5f, -3.0f, -4.5f, -5.5f, -6.0f)
                    for (i in 0 until 10) out[i] += deep[i]
                }
                VoiceChangerPreset.NIGHTCORE -> {
                    val night = floatArrayOf(3.0f, 2.5f, 1.0f, 0f, 1.0f, 2.0f, 3.2f, 3.8f, 3.5f, 3.0f)
                    for (i in 0 until 10) out[i] += night[i]
                }
                VoiceChangerPreset.RADIO -> {
                    val radio = floatArrayOf(-16f, -14f, -10f, -4f, 4.5f, 7.5f, 6.0f, -2f, -12f, -15f)
                    for (i in 0 until 10) out[i] += radio[i]
                }
                VoiceChangerPreset.ROBOT -> {
                    val robot = floatArrayOf(-10f, 7f, -9f, 8f, -8f, 8f, -9f, 7f, -10f, 4f)
                    for (i in 0 until 10) out[i] += robot[i]
                }
            }

            // 6. Karaoke mode (suppresses center vocal core 500Hz-4kHz while keeping bass & percussion clear)
            if (config.karaokeEnabled) {
                val s = config.karaokeStrength.coerceIn(0.2f, 1.0f)
                val karaokeCurve = floatArrayOf(3.2f, 2.8f, 1.0f, -3.5f, -11.5f, -14.0f, -13.0f, -9.5f, -2.0f, 2.5f)
                for (i in 0 until 10) out[i] += karaokeCurve[i] * s
            }

            // 7. Gentle loudness tilt if Loudness Normalization is enabled without clipping
            if (config.loudnessNormalizationEnabled) {
                out[0] += 1.0f
                out[5] += 1.2f
                out[8] += 1.0f
            }

            for (i in 0 until 10) {
                out[i] = out[i].coerceIn(-20f, 20f)
            }
            return out
        }

        /**
         * Builds native LibVLC 3.x media options verified against libvlc.so:
         * - `:stereo-mode=...` (1=Stereo, 2=Swap L/R, 3=Left, 4=Right, 5=Dolby/Headphone, 7=Mono)
         * - `:audio-filter=...` (`normvol`, `spatializer`, `stereo_widen`, `headphone`, `chorus_flanger`)
         * - `:no-audio-time-stretch` for true pitch-shift on Voice Changer & Slow+Reverb.
         */
        fun buildVlcMediaAudioOptions(config: AudioDspConfig): List<String> {
            val opts = mutableListOf<String>()

            // Stereo routing / Mono / Balance extreme / Headphone L-R
            val stereoMode = when {
                config.downmixToMono -> 7
                config.headphoneChannelEffect == HeadphoneChannelEffect.SWAP_LR -> 2
                config.headphoneChannelEffect == HeadphoneChannelEffect.LEFT_ONLY -> 3
                config.headphoneChannelEffect == HeadphoneChannelEffect.RIGHT_ONLY -> 4
                config.headphoneChannelEffect == HeadphoneChannelEffect.CROSSFEED ||
                    config.headphoneChannelEffect == HeadphoneChannelEffect.AUTO_PAN_8D -> 5
                config.channelBalance <= -0.65f -> 3
                config.channelBalance >= 0.65f -> 4
                else -> 1
            }
            if (stereoMode != 1) {
                opts.add(":stereo-mode=$stereoMode")
            }

            // Native LibVLC audio filter chain
            val filters = mutableListOf<String>()
            if (config.loudnessNormalizationEnabled) {
                filters.add("normvol")
                opts.add(":norm-max-level=2.0")
            }
            if (config.slowReverbEnabled) {
                filters.add("spatializer")
                val room = (0.70f + config.reverbWetMix * 0.45f).coerceIn(0.5f, 1.15f)
                val wet = (0.45f + config.reverbWetMix * 0.55f).coerceIn(0.35f, 1.0f)
                opts.add(":spatializer-roomsize=$room")
                opts.add(":spatializer-width=8.5")
                opts.add(":spatializer-wet=$wet")
                opts.add(":spatializer-dry=0.65")
                opts.add(":spatializer-damp=0.45")
            } else if (config.surround3DEnabled) {
                filters.add("spatializer")
                val s = config.surround3DStrength.coerceIn(0.1f, 1.0f)
                val room = (0.55f + s * 0.50f).coerceIn(0.45f, 1.10f)
                val wet = (0.30f + s * 0.55f).coerceIn(0.25f, 0.90f)
                val width = (4.0f + s * 6.0f).coerceIn(3.0f, 10.0f)
                opts.add(":spatializer-roomsize=$room")
                opts.add(":spatializer-width=$width")
                opts.add(":spatializer-wet=$wet")
                opts.add(":spatializer-dry=0.80")
            }
            if (config.stereoWidening > 0.08f) {
                filters.add("stereo_widen")
            }
            if (config.headphoneChannelEffect == HeadphoneChannelEffect.CROSSFEED ||
                config.headphoneChannelEffect == HeadphoneChannelEffect.AUTO_PAN_8D
            ) {
                filters.add("headphone")
                opts.add(":headphone-compensate")
            }
            if (config.voiceChangerPreset == VoiceChangerPreset.ROBOT) {
                filters.add("chorus_flanger")
            }
            if (filters.isNotEmpty()) {
                opts.add(":audio-filter=${filters.distinct().joinToString(":")}")
            }

            // Enable genuine pitch-shifting (disable scaletempo pitch preservation) for Voice Changer & Slow+Reverb
            if (config.voiceChangerPreset != VoiceChangerPreset.NORMAL || config.slowReverbEnabled) {
                opts.add(":no-audio-time-stretch")
            } else {
                opts.add(":audio-time-stretch")
            }

            return opts
        }
    }
}
