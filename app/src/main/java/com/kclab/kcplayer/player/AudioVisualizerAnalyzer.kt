package com.kclab.kcplayer.player

import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class VisualizerFrame(
    val magnitudes: FloatArray = FloatArray(32),
    val peakMagnitudes: FloatArray = FloatArray(32),
    val waveformPoints: FloatArray = FloatArray(64),
    val overallEnergy: Float = 0f,
    val isPlaying: Boolean = false,
    val frameTick: Long = System.nanoTime()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VisualizerFrame) return false
        return frameTick == other.frameTick &&
            overallEnergy == other.overallEnergy &&
            isPlaying == other.isPlaying
    }

    override fun hashCode(): Int {
        var result = magnitudes.contentHashCode()
        result = 31 * result + peakMagnitudes.contentHashCode()
        result = 31 * result + waveformPoints.contentHashCode()
        result = 31 * result + overallEnergy.hashCode()
        result = 31 * result + isPlaying.hashCode()
        result = 31 * result + frameTick.hashCode()
        return result
    }
}

class AudioVisualizerAnalyzer(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _visualizerState = MutableStateFlow(VisualizerFrame())
    val visualizerState: StateFlow<VisualizerFrame> = _visualizerState.asStateFlow()

    private var hardwareVisualizer: Visualizer? = null
    private var engineJob: Job? = null
    @Volatile private var isPlaying = false
    @Volatile private var currentPositionMs = 0L
    @Volatile private var lastHardwareSignalTimeMs = 0L
    @Volatile private var lastPcmSignalTimeMs = 0L

    // Physics constants for smooth studio meters
    private val binCount = 32
    private val currentMags = FloatArray(binCount)
    private val peakMags = FloatArray(binCount)
    private val peakHoldFrames = IntArray(binCount)
    private val pcmTargetMags = FloatArray(binCount)
    private val pcmWaveform = FloatArray(64)
    private val waveform = FloatArray(64)
    private val attackRate = 0.62f
    private val decayRate = 0.09f
    private val peakDecayRate = 0.032f
    private var decayJob: Job? = null

    private val pcmSnapshotLock = Any()
    private val pcmSnapshot = ShortArray(128)
    @Volatile private var pcmSnapshotCount = 0
    @Volatile private var pcmSnapshotRate = 44100
    @Volatile private var pcmSnapshotChannels = 2
    @Volatile private var hasUnreadPcmSnapshot = false

    fun onPcmSamples(samples: ShortArray, sampleCount: Int, sampleRate: Int, channelCount: Int) {
        if (!isPlaying || sampleCount < 8) return
        val copyLen = sampleCount.coerceAtMost(pcmSnapshot.size)
        synchronized(pcmSnapshotLock) {
            System.arraycopy(samples, 0, pcmSnapshot, 0, copyLen)
            pcmSnapshotCount = copyLen
            pcmSnapshotRate = sampleRate
            pcmSnapshotChannels = channelCount
            hasUnreadPcmSnapshot = true
        }
        lastPcmSignalTimeMs = System.currentTimeMillis()
    }

    private fun processPendingPcmSnapshot() {
        if (!hasUnreadPcmSnapshot) return
        val localSamples = ShortArray(128)
        val sampleCount: Int
        val sampleRate: Int
        val channelCount: Int
        synchronized(pcmSnapshotLock) {
            if (!hasUnreadPcmSnapshot) return
            sampleCount = pcmSnapshotCount
            sampleRate = pcmSnapshotRate
            channelCount = pcmSnapshotChannels
            System.arraycopy(pcmSnapshot, 0, localSamples, 0, sampleCount)
            hasUnreadPcmSnapshot = false
        }
        if (sampleCount < 8) return
        val ch = channelCount.coerceAtLeast(1)
        val monoCount = (sampleCount / ch).coerceAtLeast(8)

        // Downsample live PCM into 64 waveform points
        for (w in pcmWaveform.indices) {
            val frameIdx = (w * monoCount / pcmWaveform.size).coerceIn(0, monoCount - 1)
            val sIdx = (frameIdx * ch).coerceIn(0, sampleCount - 1)
            pcmWaveform[w] = (localSamples[sIdx] / 32768f).coerceIn(-1f, 1f)
        }

        // Compute 32-band spectral energy using lightweight multi-band Goertzel resonators on background thread
        val n = monoCount.coerceAtMost(64)
        val effectiveRate = sampleRate.toFloat().coerceAtLeast(8000f)
        var maxEnergy = 0f
        for (b in 0 until binCount) {
            val t = b.toFloat() / (binCount - 1)
            val freq = 55f * kotlin.math.exp(t * 5.15f)
            val normalizedFreq = (freq / effectiveRate).coerceIn(0.01f, 0.45f)
            val omega = (2.0 * PI * normalizedFreq).toFloat()
            val coeff = 2.0f * cos(omega.toDouble()).toFloat()

            var q1 = 0f
            var q2 = 0f
            var i = 0
            while (i < n) {
                val s = (localSamples[(i * ch).coerceIn(0, sampleCount - 1)] / 32768f)
                val q0 = coeff * q1 - q2 + s
                q2 = q1
                q1 = q0
                i++
            }
            val power = (q1 * q1 + q2 * q2 - q1 * q2 * coeff).coerceAtLeast(0f)
            val mag = (kotlin.math.sqrt(power.toDouble()).toFloat() / (n * 0.24f)).coerceIn(0f, 1f)
            pcmTargetMags[b] = mag
            if (mag > maxEnergy) maxEnergy = mag
        }

        if (maxEnergy > 0.005f) {
            for (k in 0 until binCount) {
                val target = pcmTargetMags[k].coerceIn(0.04f, 1f)
                if (target > currentMags[k]) {
                    currentMags[k] += (target - currentMags[k]) * attackRate
                } else {
                    currentMags[k] = (currentMags[k] - decayRate * 0.65f).coerceAtLeast(target)
                }
                if (currentMags[k] > peakMags[k]) {
                    peakMags[k] = currentMags[k]
                    peakHoldFrames[k] = 10
                } else if (peakHoldFrames[k] > 0) {
                    peakHoldFrames[k]--
                } else {
                    peakMags[k] = (peakMags[k] - peakDecayRate).coerceAtLeast(currentMags[k])
                }
            }
            for (w in waveform.indices) {
                waveform[w] = pcmWaveform[w]
            }
        }
    }

    @Volatile
    private var isUiVisible: Boolean = true

    fun setUiVisible(visible: Boolean) {
        if (isUiVisible == visible) return
        isUiVisible = visible
        if (!visible) {
            runCatching { hardwareVisualizer?.enabled = false }
            stopLoop()
        } else if (isPlaying) {
            if (_visualizerState.subscriptionCount.value > 0) {
                runCatching { hardwareVisualizer?.enabled = true }
            }
            startLoop()
        }
    }

    fun onPlaybackStateChanged(playing: Boolean, positionMs: Long) {
        this.isPlaying = playing
        this.currentPositionMs = positionMs

        decayJob?.cancel()
        decayJob = null

        if (playing) {
            if (isUiVisible) {
                startLoop()
            }
        } else {
            // Decay to zero when paused or track ends
            decayJob = scope.launch {
                for (step in 0..8) {
                    if (!isActive || this@AudioVisualizerAnalyzer.isPlaying) break
                    for (i in 0 until binCount) {
                        currentMags[i] *= 0.5f
                        peakMags[i] *= 0.6f
                    }
                    _visualizerState.value = VisualizerFrame(
                        magnitudes = currentMags.copyOf(),
                        peakMagnitudes = peakMags.copyOf(),
                        waveformPoints = FloatArray(64),
                        overallEnergy = 0f,
                        isPlaying = false
                    )
                    delay(25)
                }
                if (!this@AudioVisualizerAnalyzer.isPlaying) {
                    stopLoop()
                    for (i in 0 until binCount) {
                        currentMags[i] = 0f
                        peakMags[i] = 0f
                    }
                    _visualizerState.value = VisualizerFrame(
                        magnitudes = FloatArray(binCount),
                        peakMagnitudes = FloatArray(binCount),
                        waveformPoints = FloatArray(64),
                        overallEnergy = 0f,
                        isPlaying = false
                    )
                }
            }
        }
    }

    fun attachAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) return

        try {
            hardwareVisualizer?.release()
            hardwareVisualizer = Visualizer(audioSessionId).apply {
                captureSize = Visualizer.getCaptureSizeRange()[0]
                setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(v: Visualizer?, waveformBytes: ByteArray?, samplingRate: Int) {
                        waveformBytes?.let { bytes ->
                            var maxWave = 0f
                            for (i in waveform.indices) {
                                val byteIndex = (i * bytes.size / waveform.size).coerceIn(0, bytes.size - 1)
                                val sample = (bytes[byteIndex].toInt() and 0xFF) - 128
                                val normalized = sample / 128f
                                waveform[i] = normalized
                                val absVal = kotlin.math.abs(normalized)
                                if (absVal > maxWave) maxWave = absVal
                            }
                            if (maxWave > 0.03f) {
                                lastHardwareSignalTimeMs = System.currentTimeMillis()
                            }
                        }
                    }

                    override fun onFftDataCapture(v: Visualizer?, fftBytes: ByteArray?, samplingRate: Int) {
                        fftBytes?.let { bytes ->
                            processFftBytes(bytes)
                        }
                    }
                }, Visualizer.getMaxCaptureRate() / 2, true, true)
                enabled = true
            }
        } catch (_: Exception) {
            hardwareVisualizer = null
        }
    }

    private fun processFftBytes(bytes: ByteArray) {
        val n = bytes.size / 2
        var maxRaw = 0f
        for (k in 0 until binCount) {
            val idx = (k * (n - 1) / binCount).coerceIn(0, n - 1) * 2
            val r = bytes[idx].toFloat()
            val im = if (idx + 1 < bytes.size) bytes[idx + 1].toFloat() else 0f
            val rawMag = (kotlin.math.hypot(r.toDouble(), im.toDouble()) / 128.0).toFloat().coerceIn(0f, 1f)
            if (rawMag > maxRaw) maxRaw = rawMag

            // Dynamic attack/decay
            if (rawMag > currentMags[k]) {
                currentMags[k] = currentMags[k] + (rawMag - currentMags[k]) * attackRate
            } else {
                currentMags[k] = currentMags[k] - decayRate
                if (currentMags[k] < 0f) currentMags[k] = 0f
            }

            // Peaks
            if (currentMags[k] > peakMags[k]) {
                peakMags[k] = currentMags[k]
                peakHoldFrames[k] = 8
            } else if (peakHoldFrames[k] > 0) {
                peakHoldFrames[k]--
            } else {
                peakMags[k] = (peakMags[k] - peakDecayRate).coerceAtLeast(0f)
            }
        }
        if (maxRaw > 0.03f) {
            lastHardwareSignalTimeMs = System.currentTimeMillis()
        }
    }

    private fun startLoop() {
        if (!isUiVisible || engineJob?.isActive == true) return
        engineJob = scope.launch(Dispatchers.Default) {
            var phase = 0f
            while (isActive && isPlaying && isUiVisible) {
                if (_visualizerState.subscriptionCount.value == 0) {
                    runCatching {
                        if (hardwareVisualizer?.enabled == true) {
                            hardwareVisualizer?.enabled = false
                        }
                    }
                    delay(400)
                    continue
                }
                runCatching {
                    if (hardwareVisualizer?.enabled == false) {
                        hardwareVisualizer?.enabled = true
                    }
                }
                phase += 0.24f
                if (phase > 200 * PI) phase -= (200 * PI).toFloat()

                processPendingPcmSnapshot()
                val now = System.currentTimeMillis()
                val hasLivePcmSignal = (now - lastPcmSignalTimeMs) < 350L
                val hasActiveHardwareSignal = hardwareVisualizer != null &&
                    (now - lastHardwareSignalTimeMs) < 350L

                if (hasLivePcmSignal || hasActiveHardwareSignal) {
                    val avgEnergy = currentMags.average().toFloat().coerceIn(0.06f, 1f)
                    _visualizerState.value = VisualizerFrame(
                        magnitudes = currentMags.copyOf(),
                        peakMagnitudes = peakMags.copyOf(),
                        waveformPoints = waveform.copyOf(),
                        overallEnergy = avgEnergy,
                        isPlaying = true
                    )
                } else {
                    // Graceful fallback motion only when neither PCM tap nor hardware Visualizer delivers frames
                    val beatKick = ((sin(phase * 1.65) + cos(phase * 0.85)) * 0.5).toFloat().coerceIn(0f, 1f)
                    val bassPulse = (0.25f + beatKick * 0.72f).coerceIn(0.15f, 0.98f)
                    val midPulse = (sin(phase * 2.9 + 0.8) * 0.36 + 0.44).toFloat().coerceIn(0.12f, 0.92f)
                    val treblePulse = (cos(phase * 4.6 + 1.7) * 0.30 + 0.38).toFloat().coerceIn(0.08f, 0.88f)

                    var totalEnergy = 0f
                    for (i in 0 until binCount) {
                        val normalizedIdx = i.toFloat() / binCount
                        val harmonic = (sin(phase * (1.8 + i * 0.33) + i * 0.55) * 0.32 +
                            cos(phase * (2.7 - i * 0.12) + i * 0.9) * 0.22 + 0.46).toFloat()
                        val targetMag = when {
                            i < 7 -> (bassPulse * 0.68f + harmonic * 0.32f)
                            i < 20 -> (midPulse * 0.58f + harmonic * 0.42f) * (1.0f - normalizedIdx * 0.18f)
                            else -> (treblePulse * 0.52f + harmonic * 0.48f) * (0.95f - normalizedIdx * 0.25f)
                        }.coerceIn(0.08f, 0.98f)

                        if (targetMag > currentMags[i]) {
                            currentMags[i] += (targetMag - currentMags[i]) * attackRate
                        } else {
                            currentMags[i] = (currentMags[i] - decayRate).coerceAtLeast(0.06f)
                        }

                        if (currentMags[i] > peakMags[i]) {
                            peakMags[i] = currentMags[i]
                            peakHoldFrames[i] = 10
                        } else if (peakHoldFrames[i] > 0) {
                            peakHoldFrames[i]--
                        } else {
                            peakMags[i] = (peakMags[i] - peakDecayRate).coerceAtLeast(currentMags[i])
                        }

                        totalEnergy += currentMags[i]
                    }

                    for (w in waveform.indices) {
                        val t = w.toFloat() / waveform.size
                        val envelope = sin(t * PI).toFloat()
                        val sampleAngle = t * 4 * PI + phase * 2.1
                        waveform[w] = (
                            (sin(sampleAngle) * 0.58 * bassPulse +
                                cos(sampleAngle * 2.3 - phase) * 0.32 * midPulse +
                                sin(sampleAngle * 4.1 + phase * 1.5) * 0.18 * treblePulse) * envelope
                            ).toFloat().coerceIn(-1f, 1f)
                    }

                    val avgEnergy = totalEnergy / binCount

                    _visualizerState.value = VisualizerFrame(
                        magnitudes = currentMags.copyOf(),
                        peakMagnitudes = peakMags.copyOf(),
                        waveformPoints = waveform.copyOf(),
                        overallEnergy = avgEnergy,
                        isPlaying = true
                    )
                }

                delay(48) // ~20 FPS balanced update rate for smooth visuals with low battery usage
            }
        }
    }

    private fun stopLoop() {
        engineJob?.cancel()
        engineJob = null
    }

    fun release() {
        stopLoop()
        try {
            hardwareVisualizer?.release()
        } catch (_: Exception) {}
        hardwareVisualizer = null
    }
}
