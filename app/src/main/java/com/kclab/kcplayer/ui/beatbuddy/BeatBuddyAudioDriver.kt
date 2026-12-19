package com.kclab.kcplayer.ui.beatbuddy

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.kclab.kcplayer.player.VisualizerFrame
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/**
 * Strictly-gated real-time audio driver + multi-layered spring dance choreography engine.
 *
 * - Attaches Android [Visualizer] to Media3's audioSessionId ONLY while BeatBuddy is ON,
 *   visible, and playing; releases immediately on pause, backgrounding, or screen exit.
 * - Uses 2nd-order damped spring physics ([SpringChannel]) and frame-delta (`dt`) timing
 *   for organic hip sway, torso/chest counter-groove, head counter-nod/tilt, and delayed
 *   secondary follow-through on ears, 3-stage tail, arms, and feet.
 * - Continuously blends 3 energy-adaptive dance tiers (relaxed groove -> steady rhythmic
 *   groove -> lively high-energy bounce/steps) across 6 dance styles with smooth transitions
 *   and zero sudden jumps.
 */
class BeatBuddyAudioDriver(private val context: Context) {

    private val lock = Any()
    private var visualizer: Visualizer? = null
    private var attachedSessionId: Int = -1
    private var active: Boolean = false

    // Raw energy targets written by Visualizer callback or PCM VisualizerFrame
    @Volatile private var rawHardwareBass: Float = 0f
    @Volatile private var rawHardwareMid: Float = 0f
    @Volatile private var rawHardwareTreble: Float = 0f
    @Volatile private var lastHardwareUpdateMs: Long = 0L

    @Volatile private var rawPcmBass: Float = 0f
    @Volatile private var rawPcmMid: Float = 0f
    @Volatile private var rawPcmTreble: Float = 0f
    @Volatile private var lastPcmUpdateMs: Long = 0L

    // Smoothed audio envelopes (render-thread owned)
    private var smoothBass: Float = 0f
    private var smoothMid: Float = 0f
    private var smoothTreble: Float = 0f
    private var energyEnvelope: Float = 0.50f
    private var bassBaseline: Float = 0.20f
    private var beatImpulse: Float = 0f
    private var tempoFactor: Float = 1.15f
    private var dancePhase: Float = 0f
    private var idlePhase: Float = 0f
    private var activeBlend: Float = 0f
    private var proceduralClock: Float = 0f

    // Automatic dance choreography sequencer (crossfades cleanly between distinct moves)
    private var currentStyle: BeatBuddyDanceStyle = BeatBuddyDanceStyle.BOUNCE_STEP
    private var previousStyle: BeatBuddyDanceStyle = BeatBuddyDanceStyle.BOUNCE_STEP
    private var styleBlend: Float = 1f
    private var styleElapsedSec: Float = 0f
    private var nextStyleDurationSec: Float = 3.2f
    private var styleCycleIndex: Int = 0

    // Reusable scratch pose structs (zero per-frame heap allocation)
    private val curPose = PoseTargets()
    private val prevPose = PoseTargets()
    private val relaxedPose = PoseTargets()

    // 2nd-order damped spring channels for lifelike organic weight & delayed follow-through
    private val sBodyHopY = SpringChannel(0f)
    private val sHipSway = SpringChannel(0f)
    private val sHipTwist = SpringChannel(0f)
    private val sChestTilt = SpringChannel(0f)
    private val sChestPitch = SpringChannel(0f)
    private val sHeadNod = SpringChannel(0f)
    private val sHeadTilt = SpringChannel(0f)
    private val sHeadYaw = SpringChannel(0f)
    private val sEarFlop = SpringChannel(10f)

    private val sLeftArmSwing = SpringChannel(0f)
    private val sRightArmSwing = SpringChannel(0f)
    private val sLeftArmLift = SpringChannel(10f)
    private val sRightArmLift = SpringChannel(10f)
    private val sLeftArmInward = SpringChannel(0f)
    private val sRightArmInward = SpringChannel(0f)
    private val sLeftElbowBend = SpringChannel(24f)
    private val sRightElbowBend = SpringChannel(24f)

    private val sLeftStepLift = SpringChannel(0f)
    private val sRightStepLift = SpringChannel(0f)
    private val sLeftStepOutX = SpringChannel(0f)
    private val sRightStepOutX = SpringChannel(0f)
    private val sLeftStepPitch = SpringChannel(0f)
    private val sRightStepPitch = SpringChannel(0f)
    private val sLeftKneeBend = SpringChannel(4f)
    private val sRightKneeBend = SpringChannel(4f)
    private val sLeftFootYaw = SpringChannel(-4f)
    private val sRightFootYaw = SpringChannel(4f)

    private val sTailBase = SpringChannel(0f)
    private val sTailMid = SpringChannel(0f)
    private val sTailTip = SpringChannel(0f)

    // Tap reaction state (thread-safe handoff)
    @Volatile private var pendingReaction: BeatBuddyReaction = BeatBuddyReaction.NONE
    private var currentReaction: BeatBuddyReaction = BeatBuddyReaction.NONE
    private var reactionElapsed: Float = 0f

    fun triggerReaction(reaction: BeatBuddyReaction) {
        pendingReaction = reaction
    }

    fun updateVisualizerFrame(frame: VisualizerFrame) {
        if (!frame.isPlaying || frame.overallEnergy <= 0.01f) return
        val mags = frame.magnitudes
        if (mags.size < 24) return

        var bassSum = 0f
        for (i in 0 until 7) bassSum += mags[i]
        var midSum = 0f
        for (i in 7 until 19) midSum += mags[i]
        var trebleSum = 0f
        for (i in 19 until mags.size) trebleSum += mags[i]

        rawPcmBass = (bassSum / 7f).coerceIn(0f, 1f)
        rawPcmMid = (midSum / 12f).coerceIn(0f, 1f)
        rawPcmTreble = (trebleSum / (mags.size - 19).coerceAtLeast(1)).coerceIn(0f, 1f)
        lastPcmUpdateMs = SystemClock.elapsedRealtime()
    }

    fun setSessionState(shouldCapture: Boolean, audioSessionId: Int) {
        synchronized(lock) {
            active = shouldCapture
            if (!shouldCapture || audioSessionId < 0) {
                releaseVisualizerLocked()
                return
            }
            if (visualizer != null && attachedSessionId == audioSessionId) {
                try {
                    if (visualizer?.enabled == false) {
                        visualizer?.enabled = true
                    }
                } catch (_: Exception) {
                    releaseVisualizerLocked()
                }
                return
            }
            attachVisualizerLocked(audioSessionId)
        }
    }

    fun release() {
        synchronized(lock) {
            active = false
            releaseVisualizerLocked()
        }
    }

    private fun attachVisualizerLocked(audioSessionId: Int) {
        releaseVisualizerLocked()
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return

        try {
            val captureSizes = Visualizer.getCaptureSizeRange()
            val desiredSize = 256.coerceIn(captureSizes[0], captureSizes[1])
            val vis = Visualizer(audioSessionId).apply {
                captureSize = desiredSize
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            v: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int
                        ) = Unit

                        override fun onFftDataCapture(
                            v: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int
                        ) {
                            if (fft != null && fft.size >= 32) {
                                parseFftBands(fft)
                            }
                        }
                    },
                    (Visualizer.getMaxCaptureRate() / 3).coerceIn(5000, 12000),
                    false,
                    true
                )
                enabled = true
            }
            visualizer = vis
            attachedSessionId = audioSessionId
        } catch (_: Exception) {
            releaseVisualizerLocked()
        }
    }

    private fun releaseVisualizerLocked() {
        val vis = visualizer
        visualizer = null
        attachedSessionId = -1
        if (vis != null) {
            try {
                vis.enabled = false
            } catch (_: Exception) {
            }
            try {
                vis.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun parseFftBands(fft: ByteArray) {
        val binCount = fft.size / 2
        if (binCount < 16) return

        val bassEnd = (binCount * 0.08f).toInt().coerceIn(3, 8)
        val midEnd = (binCount * 0.34f).toInt().coerceIn(bassEnd + 4, (binCount - 4).coerceAtLeast(bassEnd + 4))
        val trebleEnd = (binCount * 0.78f).toInt().coerceIn(midEnd + 2, binCount - 1)

        var bassAccum = 0f
        var midAccum = 0f
        var trebleAccum = 0f

        for (bin in 1 until trebleEnd) {
            val idx = bin * 2
            if (idx + 1 >= fft.size) break
            val re = fft[idx].toFloat()
            val im = fft[idx + 1].toFloat()
            val mag = (hypot(re.toDouble(), im.toDouble()) / 90.0).toFloat().coerceIn(0f, 1f)
            when {
                bin < bassEnd -> bassAccum += mag
                bin < midEnd -> midAccum += mag
                else -> trebleAccum += mag
            }
        }

        val b = (bassAccum / (bassEnd - 1).coerceAtLeast(1) * 1.35f).coerceIn(0f, 1f)
        val m = (midAccum / (midEnd - bassEnd).coerceAtLeast(1) * 1.55f).coerceIn(0f, 1f)
        val t = (trebleAccum / (trebleEnd - midEnd).coerceAtLeast(1) * 1.75f).coerceIn(0f, 1f)

        if (b > 0.015f || m > 0.015f || t > 0.015f) {
            rawHardwareBass = b
            rawHardwareMid = m
            rawHardwareTreble = t
            lastHardwareUpdateMs = SystemClock.elapsedRealtime()
        }
    }

    /**
     * Advances smoothed, multi-layered spring dance choreography on the GL render thread.
     * Returns true while actively dancing/reacting/settling, or false when calmly settled in idle.
     */
    fun stepChoreography(
        dtSeconds: Float,
        isPlaying: Boolean,
        out: BeatBuddyChoreographyState
    ): Boolean {
        val dt = dtSeconds.coerceIn(0.004f, 0.045f)
        val nowMs = SystemClock.elapsedRealtime()

        val requested = pendingReaction
        if (requested != BeatBuddyReaction.NONE) {
            pendingReaction = BeatBuddyReaction.NONE
            currentReaction = requested
            reactionElapsed = 0f
        }

        val reactionDuration = when (currentReaction) {
            BeatBuddyReaction.SPIN -> 0.88f
            BeatBuddyReaction.WAVE -> 1.05f
            BeatBuddyReaction.JUMP -> 0.74f
            BeatBuddyReaction.NONE -> 0f
        }
        if (currentReaction != BeatBuddyReaction.NONE) {
            reactionElapsed += dt
            if (reactionElapsed >= reactionDuration) {
                currentReaction = BeatBuddyReaction.NONE
                reactionElapsed = 0f
            }
        }

        val targetBass: Float
        val targetMid: Float
        val targetTreble: Float

        if (isPlaying) {
            val hasFreshHardware = (nowMs - lastHardwareUpdateMs) < 420L
            val hasFreshPcm = (nowMs - lastPcmUpdateMs) < 420L
            when {
                hasFreshHardware -> {
                    targetBass = rawHardwareBass
                    targetMid = rawHardwareMid
                    targetTreble = rawHardwareTreble
                }
                hasFreshPcm -> {
                    targetBass = rawPcmBass
                    targetMid = rawPcmMid
                    targetTreble = rawPcmTreble
                }
                else -> {
                    proceduralClock += dt
                    val beatFreq = (114.0 / 60.0) * 2.0 * PI
                    // Gently vary energy over musical phrases so procedural fallback breathes naturally
                    val phraseEnergy = (0.55f + 0.35f * sin(proceduralClock * 0.24)).toFloat()
                    val kickRaw = sin(proceduralClock * beatFreq).toFloat()
                    val kick = (kickRaw * 0.5f + 0.5f).let { it * it * it }
                    val subGroove = (0.5f + 0.5f * cos(proceduralClock * beatFreq * 0.5)).toFloat()
                    targetBass = ((0.18f + kick * 0.58f + subGroove * 0.08f) * phraseEnergy).coerceIn(0f, 1f)
                    targetMid = ((0.24f + 0.42f * (0.5f + 0.5f * sin(proceduralClock * beatFreq * 0.75 + 0.9)).toFloat()) * phraseEnergy)
                        .coerceIn(0f, 1f)
                    targetTreble = ((0.18f + 0.44f * (0.5f + 0.5f * sin(proceduralClock * beatFreq * 2.0 + 1.6)).toFloat()) * phraseEnergy)
                        .coerceIn(0f, 1f)
                }
            }
        } else {
            targetBass = 0f
            targetMid = 0f
            targetTreble = 0f
        }

        // Smooth audio band envelopes so dance reacts crisply and punchily
        smoothBass = smoothApproach(smoothBass, targetBass, attack = 18.0f, release = 7.5f, dt = dt)
        smoothMid = smoothApproach(smoothMid, targetMid, attack = 15.0f, release = 6.8f, dt = dt)
        smoothTreble = smoothApproach(smoothTreble, targetTreble, attack = 16.5f, release = 7.2f, dt = dt)

        // Adaptive bass onset detector for crisp beat bounces & phrase transitions
        bassBaseline += (smoothBass - bassBaseline) * (dt * 3.2f).coerceAtMost(1f)
        val bassDelta = (smoothBass - bassBaseline).coerceAtLeast(0f)
        val strongBeatNow = isPlaying && bassDelta > 0.055f
        if (strongBeatNow) {
            beatImpulse = max(beatImpulse, (bassDelta * 3.5f).coerceIn(0f, 1f))
        }
        beatImpulse = (beatImpulse - dt * 4.4f).coerceAtLeast(0f)

        val blendTarget = if (isPlaying) 1f else 0f
        activeBlend += (blendTarget - activeBlend) * (dt * (if (isPlaying) 5.5f else 3.2f)).coerceAtMost(1f)
        if (activeBlend < 0.002f && !isPlaying) activeBlend = 0f

        // Responsive musical energy envelope so even low-volume songs step rhythmically without slow drift
        val instantEnergy = (smoothBass * 0.48f + smoothMid * 0.30f + smoothTreble * 0.22f).coerceIn(0f, 1f)
        energyEnvelope = smoothApproach(energyEnvelope, instantEnergy, attack = 4.5f, release = 2.1f, dt = dt)

        val calmToSteady = smoothstep(0.06f, 0.22f, energyEnvelope)
        val steadyToLively = smoothstep(0.32f, 0.64f, energyEnvelope)
        val relaxedWeight = (1f - calmToSteady) * 0.65f
        val livelyScale = 0.90f + steadyToLively * 0.34f

        val targetTempo = if (isPlaying) {
            (1.06f + energyEnvelope * 0.56f).coerceIn(1.02f, 1.66f)
        } else {
            0.72f
        }
        tempoFactor += (targetTempo - tempoFactor) * (dt * 3.8f).coerceAtMost(1f)

        // Energetic beat-locked step cadence (~1.3 - 2.0 steps/sec, never sluggish yoga pacing)
        dancePhase += dt * (7.60f * tempoFactor) * (0.18f + 0.82f * activeBlend)
        if (dancePhase > 1000f) dancePhase -= 1000f
        idlePhase += dt * 1.95f
        if (idlePhase > 1000f) idlePhase -= 1000f

        // --- Automatic Multi-Style Dance Move Sequencer (snappy 0.4s choreographed transitions) ---
        if (isPlaying) {
            styleElapsedSec += dt
            val readyToSwitch = styleElapsedSec >= nextStyleDurationSec ||
                (styleElapsedSec >= nextStyleDurationSec * 0.72f && strongBeatNow)
            if (readyToSwitch) {
                previousStyle = currentStyle
                currentStyle = pickNextDanceStyle(currentStyle, energyEnvelope, smoothBass, smoothMid, smoothTreble)
                styleBlend = 0f
                styleElapsedSec = 0f
                nextStyleDurationSec = (3.1f + (styleCycleIndex % 3) * 0.55f)
            }
        }
        if (styleBlend < 1f) {
            styleBlend = (styleBlend + dt * 2.5f).coerceAtMost(1f)
        }
        val smoothCrossfade = styleBlend * styleBlend * (3f - 2f * styleBlend)

        // Evaluate Tier 1 (crisp 2-step groove) and Tier 2/3 (energetic choreographed dance routines)
        evaluateRelaxedGroovePose(dancePhase, smoothBass, smoothMid, smoothTreble, relaxedPose)
        evaluateStylePose(currentStyle, dancePhase, smoothBass, smoothMid, smoothTreble, beatImpulse, livelyScale, curPose)
        if (smoothCrossfade < 0.999f) {
            evaluateStylePose(previousStyle, dancePhase, smoothBass, smoothMid, smoothTreble, beatImpulse, livelyScale, prevPose)
        } else {
            prevPose.copyFrom(curPose)
        }

        val act = activeBlend
        val idle = idlePhase

        fun blendMove(relaxedVal: Float, prevVal: Float, curVal: Float, idleVal: Float): Float {
            val styleVal = prevVal + (curVal - prevVal) * smoothCrossfade
            val activeVal = styleVal * (1f - relaxedWeight) + relaxedVal * relaxedWeight
            return idleVal + (activeVal - idleVal) * act
        }

        // Calm breathing idle baseline when paused
        val idleHipSway = sin(idle * 0.55).toFloat() * 0.015f
        val idleHipTwist = sin(idle * 0.42).toFloat() * 3.8f
        val idleChestTilt = sin(idle * 0.55 + 0.55).toFloat() * 2.0f
        val idleHeadNod = sin(idle * 0.68).toFloat() * 2.4f
        val idleHeadTilt = sin(idle * 0.48 - 0.45).toFloat() * 3.2f
        val idleHeadYaw = sin(idle * 0.36).toFloat() * 7.2f
        val idleArmSwing = sin(idle * 0.72).toFloat() * 3.5f
        val idleArmLift = 9f + sin(idle * 0.88).toFloat() * 2.0f

        // --- Layer 1: Root / Hips (punchy bouncy spring) ---
        val bodyHopY = sBodyHopY.step(
            target = blendMove(relaxedPose.bodyHopY, prevPose.bodyHopY, curPose.bodyHopY, 0f),
            stiffness = 225f,
            damping = 17.5f,
            dt = dt
        )
        val hipSway = sHipSway.step(
            target = blendMove(relaxedPose.hipSway, prevPose.hipSway, curPose.hipSway, idleHipSway),
            stiffness = 180f,
            damping = 16.2f,
            dt = dt
        )
        val hipTwist = sHipTwist.step(
            target = blendMove(relaxedPose.hipTwist, prevPose.hipTwist, curPose.hipTwist, idleHipTwist),
            stiffness = 170f,
            damping = 15.6f,
            dt = dt
        )

        // --- Layer 2: Torso / Chest Counter-Groove (crisp counter-tilt & rhythmic snap) ---
        val counterChestTiltTarget = blendMove(relaxedPose.chestTilt, prevPose.chestTilt, curPose.chestTilt, idleChestTilt) -
            hipSway * 24f * act
        val chestTilt = sChestTilt.step(
            target = counterChestTiltTarget,
            stiffness = 150f,
            damping = 14.5f,
            dt = dt
        )
        val chestPitch = sChestPitch.step(
            target = blendMove(relaxedPose.chestPitch, prevPose.chestPitch, curPose.chestPitch, 0f) -
                sBodyHopY.velocity * 3.6f,
            stiffness = 160f,
            damping = 15.0f,
            dt = dt
        )

        // --- Layer 3: Head Counter-Nod / Tilt / Yaw ---
        val headNodTarget = blendMove(relaxedPose.headNod, prevPose.headNod, curPose.headNod, idleHeadNod) -
            chestPitch * 0.28f
        val headTiltTarget = blendMove(relaxedPose.headTilt, prevPose.headTilt, curPose.headTilt, idleHeadTilt) -
            chestTilt * 0.35f
        val headYawTarget = blendMove(relaxedPose.headYaw, prevPose.headYaw, curPose.headYaw, idleHeadYaw) -
            hipTwist * 0.22f

        val headNod = sHeadNod.step(target = headNodTarget, stiffness = 135f, damping = 13.0f, dt = dt)
        val headTilt = sHeadTilt.step(target = headTiltTarget, stiffness = 120f, damping = 12.2f, dt = dt)
        val headYaw = sHeadYaw.step(target = headYawTarget, stiffness = 115f, damping = 12.6f, dt = dt)

        // --- Layer 4: Energetic Ear Flop (reactive to bounce + head nod) ---
        val verticalBounceImpulse = (-sBodyHopY.velocity * 20f + sHeadNod.velocity * 0.14f).coerceIn(-12f, 24f)
        val targetEarFlop = (10f +
            (abs(sin(dancePhase - 0.72)).toFloat() * (16f + smoothBass * 22f) + beatImpulse * 15f) * act +
            verticalBounceImpulse * act).coerceIn(4f, 56f)
        val earFlop = sEarFlop.step(target = targetEarFlop, stiffness = 115f, damping = 10.2f, dt = dt)

        // --- Layer 5: Crisp Arms & Dynamic Elbow Follow-Through ---
        val leftArmSwing = sLeftArmSwing.step(
            target = blendMove(relaxedPose.leftArmSwing, prevPose.leftArmSwing, curPose.leftArmSwing, idleArmSwing),
            stiffness = 185f,
            damping = 15.2f,
            dt = dt
        )
        val rightArmSwing = sRightArmSwing.step(
            target = blendMove(relaxedPose.rightArmSwing, prevPose.rightArmSwing, curPose.rightArmSwing, -idleArmSwing),
            stiffness = 185f,
            damping = 15.2f,
            dt = dt
        )
        val leftArmLift = sLeftArmLift.step(
            target = blendMove(relaxedPose.leftArmLift, prevPose.leftArmLift, curPose.leftArmLift, idleArmLift),
            stiffness = 175f,
            damping = 14.6f,
            dt = dt
        )
        val rightArmLift = sRightArmLift.step(
            target = blendMove(relaxedPose.rightArmLift, prevPose.rightArmLift, curPose.rightArmLift, idleArmLift),
            stiffness = 175f,
            damping = 14.6f,
            dt = dt
        )
        val leftArmInward = sLeftArmInward.step(
            target = blendMove(relaxedPose.leftArmInward, prevPose.leftArmInward, curPose.leftArmInward, 0f),
            stiffness = 178f,
            damping = 15.0f,
            dt = dt
        )
        val rightArmInward = sRightArmInward.step(
            target = blendMove(relaxedPose.rightArmInward, prevPose.rightArmInward, curPose.rightArmInward, 0f),
            stiffness = 178f,
            damping = 15.0f,
            dt = dt
        )
        val leftElbowTarget = blendMove(relaxedPose.leftElbowBend, prevPose.leftElbowBend, curPose.leftElbowBend, 22f) +
            (sLeftArmLift.velocity * 0.045f).coerceIn(-12f, 12f)
        val rightElbowTarget = blendMove(relaxedPose.rightElbowBend, prevPose.rightElbowBend, curPose.rightElbowBend, 22f) +
            (sRightArmLift.velocity * 0.045f).coerceIn(-12f, 12f)
        val leftElbowBend = sLeftElbowBend.step(target = leftElbowTarget, stiffness = 155f, damping = 13.6f, dt = dt)
        val rightElbowBend = sRightElbowBend.step(target = rightElbowTarget, stiffness = 155f, damping = 13.6f, dt = dt)

        // --- Layer 6: Legs & Crisp Stepping Footwork ---
        val leftStepLift = sLeftStepLift.step(
            target = blendMove(relaxedPose.leftStepLift, prevPose.leftStepLift, curPose.leftStepLift, 0f),
            stiffness = 245f,
            damping = 18.8f,
            dt = dt
        )
        val rightStepLift = sRightStepLift.step(
            target = blendMove(relaxedPose.rightStepLift, prevPose.rightStepLift, curPose.rightStepLift, 0f),
            stiffness = 245f,
            damping = 18.8f,
            dt = dt
        )
        val leftStepOutX = sLeftStepOutX.step(
            target = blendMove(relaxedPose.leftStepOutX, prevPose.leftStepOutX, curPose.leftStepOutX, 0f),
            stiffness = 215f,
            damping = 17.6f,
            dt = dt
        )
        val rightStepOutX = sRightStepOutX.step(
            target = blendMove(relaxedPose.rightStepOutX, prevPose.rightStepOutX, curPose.rightStepOutX, 0f),
            stiffness = 215f,
            damping = 17.6f,
            dt = dt
        )
        val leftStepPitch = sLeftStepPitch.step(
            target = blendMove(relaxedPose.leftStepPitch, prevPose.leftStepPitch, curPose.leftStepPitch, 0f),
            stiffness = 220f,
            damping = 18.0f,
            dt = dt
        )
        val rightStepPitch = sRightStepPitch.step(
            target = blendMove(relaxedPose.rightStepPitch, prevPose.rightStepPitch, curPose.rightStepPitch, 0f),
            stiffness = 220f,
            damping = 18.0f,
            dt = dt
        )
        val leftKneeBend = sLeftKneeBend.step(
            target = blendMove(relaxedPose.leftKneeBend, prevPose.leftKneeBend, curPose.leftKneeBend, 4f),
            stiffness = 225f,
            damping = 18.5f,
            dt = dt
        )
        val rightKneeBend = sRightKneeBend.step(
            target = blendMove(relaxedPose.rightKneeBend, prevPose.rightKneeBend, curPose.rightKneeBend, 4f),
            stiffness = 225f,
            damping = 18.5f,
            dt = dt
        )
        val leftFootYaw = sLeftFootYaw.step(
            target = blendMove(relaxedPose.leftFootYaw, prevPose.leftFootYaw, curPose.leftFootYaw, -4f),
            stiffness = 185f,
            damping = 16.5f,
            dt = dt
        )
        val rightFootYaw = sRightFootYaw.step(
            target = blendMove(relaxedPose.rightFootYaw, prevPose.rightFootYaw, curPose.rightFootYaw, 4f),
            stiffness = 185f,
            damping = 16.5f,
            dt = dt
        )

        // --- Layer 7: Cascaded 3-Stage Spring Tail Follow-Through ---
        val tailEnergy = 18f + (smoothTreble * 26f + smoothMid * 20f + smoothBass * 14f) * act
        val tailFreq = 1.65f + energyEnvelope * 0.85f
        val targetTailBase = sin((dancePhase * tailFreq + idle * 1.15).toDouble()).toFloat() * tailEnergy -
            hipTwist * 0.45f
        val tailBase = sTailBase.step(target = targetTailBase, stiffness = 110f, damping = 12.2f, dt = dt)
        val tailMid = sTailMid.step(target = tailBase * 1.16f, stiffness = 75f, damping = 9.5f, dt = dt)
        val tailTip = sTailTip.step(target = tailMid * 1.20f, stiffness = 50f, damping = 7.4f, dt = dt)

        // Publish state
        out.bass = smoothBass
        out.mid = smoothMid
        out.treble = smoothTreble
        out.beatImpulse = beatImpulse
        out.tempoFactor = tempoFactor
        out.dancePhase = dancePhase
        out.idlePhase = idlePhase
        out.activeBlend = activeBlend
        out.reaction = currentReaction
        out.reactionProgress = if (reactionDuration > 0f) {
            (reactionElapsed / reactionDuration).coerceIn(0f, 1f)
        } else {
            0f
        }

        out.bodyHopY = bodyHopY
        out.hipSway = hipSway
        out.hipTwist = hipTwist
        out.chestTilt = chestTilt
        out.chestPitch = chestPitch
        out.headLagNod = headNod
        out.headLagTilt = headTilt
        out.headLagYaw = headYaw
        out.earLagFlop = earFlop

        out.leftArmSwing = leftArmSwing
        out.rightArmSwing = rightArmSwing
        out.leftArmLift = leftArmLift
        out.rightArmLift = rightArmLift
        out.leftArmInward = leftArmInward
        out.rightArmInward = rightArmInward
        out.leftElbowBend = leftElbowBend
        out.rightElbowBend = rightElbowBend

        out.leftStepLift = leftStepLift
        out.rightStepLift = rightStepLift
        out.leftStepOutX = leftStepOutX
        out.rightStepOutX = rightStepOutX
        out.leftStepPitch = leftStepPitch
        out.rightStepPitch = rightStepPitch
        out.leftKneeBend = leftKneeBend
        out.rightKneeBend = rightKneeBend
        out.leftFootYaw = leftFootYaw
        out.rightFootYaw = rightFootYaw

        out.tailLagBase = tailBase
        out.tailLagMid = tailMid
        out.tailLagTip = tailTip

        return isPlaying || activeBlend > 0.01f || currentReaction != BeatBuddyReaction.NONE
    }

    private fun pickNextDanceStyle(
        current: BeatBuddyDanceStyle,
        energy: Float,
        bass: Float,
        mid: Float,
        treble: Float
    ): BeatBuddyDanceStyle {
        styleCycleIndex++
        val preferredPool = when {
            bass > 0.56f || energy > 0.58f -> listOf(
                BeatBuddyDanceStyle.HAPPY_HOP_TWIST,
                BeatBuddyDanceStyle.SIDE_SHUFFLE,
                BeatBuddyDanceStyle.CLAP_AND_SWING,
                BeatBuddyDanceStyle.DISCO_POINT
            )
            treble > 0.45f && treble >= mid -> listOf(
                BeatBuddyDanceStyle.DISCO_POINT,
                BeatBuddyDanceStyle.ARM_WAVE_GROOVE,
                BeatBuddyDanceStyle.SIDE_SHUFFLE,
                BeatBuddyDanceStyle.BOUNCE_STEP
            )
            else -> listOf(
                BeatBuddyDanceStyle.BOUNCE_STEP,
                BeatBuddyDanceStyle.ARM_WAVE_GROOVE,
                BeatBuddyDanceStyle.CLAP_AND_SWING,
                BeatBuddyDanceStyle.SIDE_SHUFFLE,
                BeatBuddyDanceStyle.DISCO_POINT
            )
        }
        val filtered = preferredPool.filter { it != current }
        return filtered[styleCycleIndex % filtered.size]
    }

    private fun crispWave(rad: Double, sharpness: Float = 0.56f): Float {
        val s = sin(rad).toFloat()
        return sign(s) * abs(s).pow(sharpness)
    }

    private fun crispHalfLift(rad: Double, sharpness: Float = 0.48f): Float {
        return max(0f, sin(rad).toFloat()).pow(sharpness)
    }

    /**
     * Tier 1: Crisp rhythmic 2-step groove for quieter / ambient passages.
     */
    private fun evaluateRelaxedGroovePose(
        p: Float,
        bass: Float,
        mid: Float,
        treble: Float,
        out: PoseTargets
    ) {
        val half = p * 0.5
        val sHalf = crispWave(half, 0.62f)
        val cHalf = cos(half).toFloat()
        val sBeat = sin(p.toDouble()).toFloat()
        val softBounce = ((sBeat * 0.5f + 0.5f)).pow(0.70f)
        val leftTap = crispHalfLift(half, 0.54f)
        val rightTap = crispHalfLift(half + PI, 0.54f)

        out.bodyHopY = softBounce * (0.036f + bass * 0.035f)
        out.hipSway = sHalf * (0.095f + mid * 0.045f)
        out.hipTwist = sHalf * (13f + mid * 8f)
        out.chestTilt = -sHalf * (7.5f + mid * 5f)
        out.chestPitch = softBounce * 5.0f
        out.headNod = sin(p - 0.55).toFloat() * (9.5f + mid * 6.5f)
        out.headTilt = sHalf * (10.5f + treble * 5.5f)
        out.headYaw = -cHalf * 11f

        out.leftArmSwing = sHalf * 26f + 10f
        out.rightArmSwing = -sHalf * 26f + 10f
        out.leftArmLift = 20f + max(0f, cHalf) * (24f + treble * 14f)
        out.rightArmLift = 20f + max(0f, -cHalf) * (24f + treble * 14f)
        out.leftArmInward = -6f + rightTap * 14f
        out.rightArmInward = -6f + leftTap * 14f
        out.leftElbowBend = 38f + softBounce * 20f
        out.rightElbowBend = 38f + (1f - softBounce) * 20f

        out.leftStepLift = leftTap * 0.090f
        out.rightStepLift = rightTap * 0.090f
        out.leftStepOutX = -leftTap * 0.082f
        out.rightStepOutX = rightTap * 0.082f
        out.leftStepPitch = sHalf * 16f
        out.rightStepPitch = -sHalf * 16f
        out.leftKneeBend = 10f + softBounce * 10f + leftTap * 22f
        out.rightKneeBend = 10f + softBounce * 10f + rightTap * 22f
        out.leftFootYaw = -8f - leftTap * 10f
        out.rightFootYaw = 8f + rightTap * 10f
    }

    /**
     * Tiers 2 & 3: Energetic, clearly stepped full-body choreography for each [BeatBuddyDanceStyle].
     */
    private fun evaluateStylePose(
        style: BeatBuddyDanceStyle,
        p: Float,
        bass: Float,
        mid: Float,
        treble: Float,
        impulse: Float,
        livelyScale: Float,
        out: PoseTargets
    ) {
        val half = p * 0.5
        val sHalf = crispWave(half, 0.54f)
        val cHalf = crispWave(half + PI * 0.5, 0.58f)
        val sBeat = sin(p.toDouble()).toFloat()
        val cBeat = cos(p.toDouble()).toFloat()
        val beatBounce = ((sBeat * 0.5f + 0.5f)).pow(0.62f)
        val leftLiftWave = crispHalfLift(half, 0.46f)
        val rightLiftWave = crispHalfLift(half + PI, 0.46f)
        val stepScale = livelyScale.coerceIn(0.82f, 1.25f)
        val squatBase = ((11f + beatBounce * (13f + bass * 16f) + impulse * 11f) * stepScale).coerceIn(6f, 40f)

        when (style) {
            BeatBuddyDanceStyle.BOUNCE_STEP -> {
                out.bodyHopY = (beatBounce * (0.068f + bass * 0.064f) + impulse * 0.052f) * stepScale
                out.hipSway = sHalf * (0.145f + mid * 0.075f) * stepScale
                out.hipTwist = sHalf * (19f + mid * 12f) * stepScale
                out.chestTilt = -sHalf * (10.5f + mid * 8f)
                out.chestPitch = cBeat * (6.5f + bass * 6.5f)
                out.headNod = sin(p - 0.45).toFloat() * (13f + mid * 10.5f) + impulse * 7.0f
                out.headTilt = sHalf * (12.5f + mid * 8.5f)
                out.headYaw = -sHalf * 13f

                out.leftArmSwing = sHalf * (44f + mid * 24f) * stepScale + 14f
                out.rightArmSwing = -sHalf * (44f + mid * 24f) * stepScale + 14f
                out.leftArmLift = 28f + rightLiftWave * (44f + treble * 30f) * stepScale
                out.rightArmLift = 28f + leftLiftWave * (44f + treble * 30f) * stepScale
                out.leftArmInward = -10f + rightLiftWave * 22f
                out.rightArmInward = -10f + leftLiftWave * 22f
                out.leftElbowBend = 50f + beatBounce * (30f + bass * 22f)
                out.rightElbowBend = 50f + (1f - beatBounce) * (30f + bass * 22f)

                out.leftStepLift = leftLiftWave * (0.165f + bass * 0.055f) * stepScale
                out.rightStepLift = rightLiftWave * (0.165f + bass * 0.055f) * stepScale
                out.leftStepOutX = -leftLiftWave * 0.135f * stepScale
                out.rightStepOutX = rightLiftWave * 0.135f * stepScale
                out.leftStepPitch = sHalf * (28f + bass * 10f) * stepScale
                out.rightStepPitch = -sHalf * (28f + bass * 10f) * stepScale
                out.leftKneeBend = squatBase + leftLiftWave * 34f * stepScale
                out.rightKneeBend = squatBase + rightLiftWave * 34f * stepScale
                out.leftFootYaw = -10f - leftLiftWave * 16f
                out.rightFootYaw = 10f + rightLiftWave * 16f
            }

            BeatBuddyDanceStyle.ARM_WAVE_GROOVE -> {
                val waveRight = (sin(p * 0.25).toFloat() >= 0f)
                val highWave = 112f + crispWave(p * 1.35, 0.65f) * (24f + treble * 20f) * stepScale
                val grooveArmLift = 30f + beatBounce * (30f + mid * 22f) * stepScale

                out.bodyHopY = (beatBounce * (0.054f + bass * 0.052f) + impulse * 0.040f) * stepScale
                out.hipSway = sHalf * (0.155f + mid * 0.070f) * stepScale
                out.hipTwist = cHalf * (18f + mid * 12f)
                out.chestTilt = (if (waveRight) -11f else 11f) - sHalf * (10f + mid * 6.5f)
                out.chestPitch = sBeat * (5.5f + mid * 5.0f)
                out.headNod = sin(p - 0.5).toFloat() * (12f + mid * 9.5f)
                out.headTilt = (if (waveRight) 12.5f else -12.5f) + cHalf * 11f
                out.headYaw = (if (waveRight) -12.5f else 12.5f) + sHalf * 10f

                if (waveRight) {
                    out.rightArmLift = highWave
                    out.rightArmSwing = 18f + cos(p * 1.35).toFloat() * 22f
                    out.rightArmInward = -6f
                    out.rightElbowBend = 28f + abs(sin(p * 1.35)).toFloat() * (36f + treble * 22f)

                    out.leftArmLift = grooveArmLift
                    out.leftArmSwing = 30f + sBeat * 24f
                    out.leftArmInward = 26f + mid * 18f
                    out.leftElbowBend = 64f + beatBounce * 24f
                } else {
                    out.leftArmLift = highWave
                    out.leftArmSwing = 18f + cos(p * 1.35).toFloat() * 22f
                    out.leftArmInward = -6f
                    out.leftElbowBend = 28f + abs(sin(p * 1.35)).toFloat() * (36f + treble * 22f)

                    out.rightArmLift = grooveArmLift
                    out.rightArmSwing = 30f + sBeat * 24f
                    out.rightArmInward = 26f + mid * 18f
                    out.rightElbowBend = 64f + beatBounce * 24f
                }

                out.leftStepLift = leftLiftWave * 0.145f * stepScale
                out.rightStepLift = rightLiftWave * 0.145f * stepScale
                out.leftStepOutX = -leftLiftWave * 0.145f * stepScale
                out.rightStepOutX = rightLiftWave * 0.145f * stepScale
                out.leftStepPitch = (leftLiftWave * 24f - rightLiftWave * 10f) * stepScale
                out.rightStepPitch = (rightLiftWave * 24f - leftLiftWave * 10f) * stepScale
                out.leftKneeBend = squatBase * 0.9f + leftLiftWave * 32f * stepScale
                out.rightKneeBend = squatBase * 0.9f + rightLiftWave * 32f * stepScale
                out.leftFootYaw = -14f - leftLiftWave * 12f
                out.rightFootYaw = 14f + rightLiftWave * 12f
            }

            BeatBuddyDanceStyle.SIDE_SHUFFLE -> {
                out.bodyHopY = (abs(cHalf) * (0.076f + bass * 0.062f) + impulse * 0.052f) * stepScale
                out.hipSway = sHalf * (0.23f + bass * 0.075f) * stepScale
                out.hipTwist = -sHalf * (19f + mid * 12f)
                out.chestTilt = -sHalf * (12.5f + mid * 7f)
                out.chestPitch = 5.5f + beatBounce * (6.5f + bass * 5.5f)
                out.headNod = sin(p - 0.45).toFloat() * (12f + bass * 9f)
                out.headTilt = sHalf * 13.5f
                out.headYaw = sHalf * 18f

                out.leftArmSwing = -sHalf * (48f + mid * 24f) * stepScale + 20f
                out.rightArmSwing = sHalf * (48f + mid * 24f) * stepScale + 20f
                out.leftArmLift = 36f + rightLiftWave * (48f + treble * 26f) * stepScale
                out.rightArmLift = 36f + leftLiftWave * (48f + treble * 26f) * stepScale
                out.leftArmInward = leftLiftWave * 28f
                out.rightArmInward = rightLiftWave * 28f
                out.leftElbowBend = 56f + rightLiftWave * 28f
                out.rightElbowBend = 56f + leftLiftWave * 28f

                out.leftStepLift = leftLiftWave * (0.185f + bass * 0.055f) * stepScale
                out.rightStepLift = rightLiftWave * (0.185f + bass * 0.055f) * stepScale
                out.leftStepOutX = (-0.045f - leftLiftWave * (0.21f + bass * 0.060f)) * stepScale
                out.rightStepOutX = (0.045f + rightLiftWave * (0.21f + bass * 0.060f)) * stepScale
                out.leftStepPitch = (leftLiftWave * 24f - rightLiftWave * 11f) * stepScale
                out.rightStepPitch = (rightLiftWave * 24f - leftLiftWave * 11f) * stepScale
                out.leftKneeBend = squatBase * 0.85f + leftLiftWave * 38f * stepScale
                out.rightKneeBend = squatBase * 0.85f + rightLiftWave * 38f * stepScale
                out.leftFootYaw = -16f - leftLiftWave * 18f
                out.rightFootYaw = 16f + rightLiftWave * 18f
            }

            BeatBuddyDanceStyle.CLAP_AND_SWING -> {
                val clapClose = (sin(p.toDouble()) * 0.5 + 0.5).toFloat().pow(1.45f)
                val clapOpen = 1f - clapClose

                out.bodyHopY = (clapOpen * (0.066f + bass * 0.056f) + impulse * 0.054f) * stepScale
                out.hipSway = sHalf * (0.15f + mid * 0.065f) * stepScale
                out.hipTwist = sHalf * (21f + bass * 10f)
                out.chestTilt = -sHalf * 10f
                out.chestPitch = clapClose * (9.5f + bass * 6.5f) - 2.5f
                out.headNod = clapClose * (15f + bass * 8.5f) - 4.5f
                out.headTilt = sHalf * 11.5f
                out.headYaw = -sHalf * 14f

                out.leftArmSwing = 48f + clapClose * (28f + mid * 16f) * stepScale
                out.rightArmSwing = 48f + clapClose * (28f + mid * 16f) * stepScale
                out.leftArmLift = 26f + clapOpen * (58f + treble * 26f) * stepScale
                out.rightArmLift = 26f + clapOpen * (58f + treble * 26f) * stepScale
                out.leftArmInward = -16f + clapClose * 54f
                out.rightArmInward = -16f + clapClose * 54f
                out.leftElbowBend = 42f + clapClose * 42f
                out.rightElbowBend = 42f + clapClose * 42f

                out.leftStepLift = leftLiftWave * (0.165f + bass * 0.050f) * stepScale
                out.rightStepLift = rightLiftWave * (0.165f + bass * 0.050f) * stepScale
                out.leftStepOutX = -leftLiftWave * 0.160f * stepScale
                out.rightStepOutX = rightLiftWave * 0.160f * stepScale
                out.leftStepPitch = (leftLiftWave * 28f - 5f) * stepScale
                out.rightStepPitch = (rightLiftWave * 28f - 5f) * stepScale
                out.leftKneeBend = squatBase + leftLiftWave * 35f * stepScale
                out.rightKneeBend = squatBase + rightLiftWave * 35f * stepScale
                out.leftFootYaw = -12f - clapOpen * 14f
                out.rightFootYaw = 12f + clapOpen * 14f
            }

            BeatBuddyDanceStyle.DISCO_POINT -> {
                val leftUp = leftLiftWave
                val rightUp = rightLiftWave

                out.bodyHopY = (beatBounce * (0.062f + bass * 0.056f) + impulse * 0.044f) * stepScale
                out.hipSway = -sHalf * (0.175f + mid * 0.065f) * stepScale
                out.hipTwist = sHalf * (24f + mid * 12f)
                out.chestTilt = sHalf * (12.5f + treble * 7.5f)
                out.chestPitch = -3f + beatBounce * 6.5f
                out.headNod = sin(p - 0.4).toFloat() * (11f + treble * 9.5f)
                out.headTilt = -sHalf * (14f + treble * 8.5f)
                out.headYaw = sHalf * 18f

                out.leftArmLift = 22f + leftUp * (118f + treble * 18f) * stepScale
                out.rightArmLift = 22f + rightUp * (118f + treble * 18f) * stepScale
                out.leftArmSwing = 14f + leftUp * 26f - rightUp * 16f
                out.rightArmSwing = 14f + rightUp * 26f - leftUp * 16f
                out.leftArmInward = rightUp * 28f - leftUp * 12f
                out.rightArmInward = leftUp * 28f - rightUp * 12f
                out.leftElbowBend = 20f + rightUp * 58f + beatBounce * 16f
                out.rightElbowBend = 20f + leftUp * 58f + beatBounce * 16f

                out.leftStepLift = rightUp * (0.175f + bass * 0.052f) * stepScale
                out.rightStepLift = leftUp * (0.175f + bass * 0.052f) * stepScale
                out.leftStepOutX = -rightUp * 0.170f * stepScale
                out.rightStepOutX = leftUp * 0.170f * stepScale
                out.leftStepPitch = (rightUp * (30f + bass * 10f) - leftUp * 10f) * stepScale
                out.rightStepPitch = (leftUp * (30f + bass * 10f) - rightUp * 10f) * stepScale
                out.leftKneeBend = squatBase * 0.85f + rightUp * 32f * stepScale
                out.rightKneeBend = squatBase * 0.85f + leftUp * 32f * stepScale
                out.leftFootYaw = -15f - rightUp * 16f
                out.rightFootYaw = 15f + leftUp * 16f
            }

            BeatBuddyDanceStyle.HAPPY_HOP_TWIST -> {
                val hopWave = crispHalfLift(p.toDouble(), 0.55f)
                out.bodyHopY = (hopWave * (0.110f + bass * 0.095f) + impulse * 0.080f) * stepScale
                out.hipSway = sHalf * (0.165f + bass * 0.065f) * stepScale
                out.hipTwist = sHalf * (28f + bass * 14f) * stepScale
                out.chestTilt = -sHalf * (12f + mid * 8.5f)
                out.chestPitch = -4.5f + (1f - hopWave) * (8.5f + bass * 6.5f)
                out.headNod = sin(p - 0.45).toFloat() * (14f + bass * 10f)
                out.headTilt = sHalf * (13.5f + treble * 8.5f)
                out.headYaw = -sHalf * 16f

                out.leftArmLift = 78f + hopWave * (48f + treble * 24f) * stepScale
                out.rightArmLift = 78f + (1f - hopWave) * (48f + treble * 24f) * stepScale
                out.leftArmSwing = 18f + sHalf * 28f
                out.rightArmSwing = 18f - sHalf * 28f
                out.leftArmInward = -12f
                out.rightArmInward = -12f
                out.leftElbowBend = 36f + hopWave * 30f
                out.rightElbowBend = 36f + (1f - hopWave) * 30f

                out.leftStepLift = (leftLiftWave * (0.185f + bass * 0.060f) + hopWave * 0.036f) * stepScale
                out.rightStepLift = (rightLiftWave * (0.185f + bass * 0.060f) + hopWave * 0.036f) * stepScale
                out.leftStepOutX = (-0.055f - leftLiftWave * 0.175f) * stepScale
                out.rightStepOutX = (0.055f + rightLiftWave * 0.175f) * stepScale
                out.leftStepPitch = sHalf * 28f * stepScale
                out.rightStepPitch = -sHalf * 28f * stepScale
                out.leftKneeBend = squatBase * 0.95f + leftLiftWave * 38f * stepScale
                out.rightKneeBend = squatBase * 0.95f + rightLiftWave * 38f * stepScale
                out.leftFootYaw = sHalf * 28f - 12f
                out.rightFootYaw = sHalf * 28f + 12f
            }
        }
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun smoothApproach(
        current: Float,
        target: Float,
        attack: Float,
        release: Float,
        dt: Float
    ): Float {
        val rate = if (target > current) attack else release
        val alpha = (rate * dt).coerceIn(0f, 1f)
        return current + (target - current) * alpha
    }

    /**
     * Zero-allocation 2nd-order damped spring integrator with automatic sub-stepping for
     * frame-rate-independent natural inertia and smooth secondary follow-through.
     */
    private class SpringChannel(initial: Float) {
        var value: Float = initial
        var velocity: Float = 0f

        fun step(target: Float, stiffness: Float, damping: Float, dt: Float): Float {
            if (dt <= 0.022f) {
                val accel = (target - value) * stiffness - velocity * damping
                velocity += accel * dt
                value += velocity * dt
            } else {
                val halfDt = dt * 0.5f
                for (i in 0 until 2) {
                    val accel = (target - value) * stiffness - velocity * damping
                    velocity += accel * halfDt
                    value += velocity * halfDt
                }
            }
            return value
        }
    }

    private class PoseTargets {
        var bodyHopY: Float = 0f
        var hipSway: Float = 0f
        var hipTwist: Float = 0f
        var chestTilt: Float = 0f
        var chestPitch: Float = 0f
        var headNod: Float = 0f
        var headTilt: Float = 0f
        var headYaw: Float = 0f

        var leftArmSwing: Float = 0f
        var rightArmSwing: Float = 0f
        var leftArmLift: Float = 10f
        var rightArmLift: Float = 10f
        var leftArmInward: Float = 0f
        var rightArmInward: Float = 0f
        var leftElbowBend: Float = 24f
        var rightElbowBend: Float = 24f

        var leftStepLift: Float = 0f
        var rightStepLift: Float = 0f
        var leftStepOutX: Float = 0f
        var rightStepOutX: Float = 0f
        var leftStepPitch: Float = 0f
        var rightStepPitch: Float = 0f
        var leftKneeBend: Float = 0f
        var rightKneeBend: Float = 0f
        var leftFootYaw: Float = 0f
        var rightFootYaw: Float = 0f

        fun copyFrom(other: PoseTargets) {
            bodyHopY = other.bodyHopY
            hipSway = other.hipSway
            hipTwist = other.hipTwist
            chestTilt = other.chestTilt
            chestPitch = other.chestPitch
            headNod = other.headNod
            headTilt = other.headTilt
            headYaw = other.headYaw
            leftArmSwing = other.leftArmSwing
            rightArmSwing = other.rightArmSwing
            leftArmLift = other.leftArmLift
            rightArmLift = other.rightArmLift
            leftArmInward = other.leftArmInward
            rightArmInward = other.rightArmInward
            leftElbowBend = other.leftElbowBend
            rightElbowBend = other.rightElbowBend
            leftStepLift = other.leftStepLift
            rightStepLift = other.rightStepLift
            leftStepOutX = other.leftStepOutX
            rightStepOutX = other.rightStepOutX
            leftStepPitch = other.leftStepPitch
            rightStepPitch = other.rightStepPitch
            leftKneeBend = other.leftKneeBend
            rightKneeBend = other.rightKneeBend
            leftFootYaw = other.leftFootYaw
            rightFootYaw = other.rightFootYaw
        }
    }
}
