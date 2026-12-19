package com.kclab.kcplayer.ui.beatbuddy

import android.opengl.GLES20
import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.sin

/**
 * Pure OpenGL ES 2.0 transparent-backdrop 3D renderer for BeatBuddy (Dog, Cat, Robot).
 *
 * - Renders directly over a transparent GL surface (`glClearColor(0, 0, 0, 0)`) with NO card,
 *   NO podium, and NO dark box — just a large, solid, plush 3D companion + subtle floor shadow.
 * - Uses verified outward-facing solid meshes + opaque depth-tested materials (`alpha = 1f`) so
 *   the character interior is NEVER visible from any angle.
 * - Driven by independent damped arm gestures and clearly visible stepping footwork from
 *   [BeatBuddyAudioDriver]'s automatic 6-style dance choreography sequencer.
 */
class BeatBuddyGLRenderer {

    private var program = 0
    private var aPosition = 0
    private var aNormal = 0
    private var uMvpMatrix = 0
    private var uModelMatrix = 0
    private var uBaseColor = 0
    private var uAccentColor = 0
    private var uEmissive = 0
    private var uAlpha = 0
    private var uCameraPos = 0

    private var meshes: BeatBuddyMeshLibrary? = null

    private val projectionMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private var cameraZ = 4.15f

    private val matrixStack = Array(24) { FloatArray(16) }
    private var stackTop = 0

    private val accentRgb = floatArrayOf(0.96f, 0.62f, 0.04f)
    private val secondaryRgb = floatArrayOf(1.0f, 0.80f, 0.39f)

    fun onSurfaceCreated() {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFuncSeparate(
            GLES20.GL_SRC_ALPHA,
            GLES20.GL_ONE_MINUS_SRC_ALPHA,
            GLES20.GL_ONE,
            GLES20.GL_ONE_MINUS_SRC_ALPHA
        )
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glFrontFace(GLES20.GL_CCW)
        GLES20.glCullFace(GLES20.GL_BACK)

        val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        program = GLES20.glCreateProgram().also { p ->
            GLES20.glAttachShader(p, vs)
            GLES20.glAttachShader(p, fs)
            GLES20.glLinkProgram(p)
        }
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)

        aPosition = GLES20.glGetAttribLocation(program, "aPosition")
        aNormal = GLES20.glGetAttribLocation(program, "aNormal")
        uMvpMatrix = GLES20.glGetUniformLocation(program, "uMvpMatrix")
        uModelMatrix = GLES20.glGetUniformLocation(program, "uModelMatrix")
        uBaseColor = GLES20.glGetUniformLocation(program, "uBaseColor")
        uAccentColor = GLES20.glGetUniformLocation(program, "uAccentColor")
        uEmissive = GLES20.glGetUniformLocation(program, "uEmissive")
        uAlpha = GLES20.glGetUniformLocation(program, "uAlpha")
        uCameraPos = GLES20.glGetUniformLocation(program, "uCameraPos")

        meshes = BeatBuddyMeshLibrary()
        updateCameraMatrices(0.85f)
    }

    fun onSurfaceChanged(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        GLES20.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.toFloat()
        updateCameraMatrices(aspect)
    }

    private fun updateCameraMatrices(aspect: Float) {
        // Large hero full-body framing showing head/ears down to stepping feet on every aspect ratio
        val clampedAspect = aspect.coerceIn(0.45f, 2.2f)
        val distVertical = 4.10f
        val distHorizontal = 3.10f / clampedAspect
        cameraZ = maxOf(distVertical, distHorizontal).coerceIn(4.00f, 5.45f)
        Matrix.perspectiveM(projectionMatrix, 0, 31f, clampedAspect, 0.5f, 30f)
        Matrix.setLookAtM(
            viewMatrix, 0,
            0f, 1.04f, cameraZ,
            0f, 0.90f, 0f,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projectionMatrix, 0, viewMatrix, 0)
    }

    fun release() {
        if (program != 0) {
            GLES20.glDeleteProgram(program)
            program = 0
        }
        meshes = null
    }

    fun renderFrame(
        character: BeatBuddyCharacter,
        state: BeatBuddyChoreographyState,
        accentR: Float,
        accentG: Float,
        accentB: Float,
        secR: Float,
        secG: Float,
        secB: Float
    ) {
        val lib = meshes ?: return
        if (program == 0) return

        accentRgb[0] += (accentR - accentRgb[0]) * 0.12f
        accentRgb[1] += (accentG - accentRgb[1]) * 0.12f
        accentRgb[2] += (accentB - accentRgb[2]) * 0.12f
        secondaryRgb[0] += (secR - secondaryRgb[0]) * 0.12f
        secondaryRgb[1] += (secG - secondaryRgb[1]) * 0.12f
        secondaryRgb[2] += (secB - secondaryRgb[2]) * 0.12f

        // Fully transparent backdrop — only the solid 3D character dances on screen
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        GLES20.glUseProgram(program)
        GLES20.glUniform3f(uCameraPos, 0f, 1.04f, cameraZ)
        GLES20.glUniform3f(uAccentColor, accentRgb[0], accentRgb[1], accentRgb[2])

        resetStack()

        // Tap reaction envelopes (SPIN, WAVE, JUMP)
        val rProg = state.reactionProgress
        val reactionEnv = sin(rProg * PI).toFloat().coerceIn(0f, 1f)
        val spinAngleDeg = if (state.reaction == BeatBuddyReaction.SPIN) {
            val smooth = rProg * rProg * (3f - 2f * rProg)
            smooth * 360f
        } else 0f
        val jumpLift = if (state.reaction == BeatBuddyReaction.JUMP) reactionEnv * 0.36f else 0f
        val waveAmount = if (state.reaction == BeatBuddyReaction.WAVE) reactionEnv else 0f

        val act = state.activeBlend
        val p = state.dancePhase
        val idle = state.idlePhase

        // Natural eye blink ~every 3.5s
        val blinkCycle = (idle * 0.54f) % 3.5f
        val eyeOpenScale = if (blinkCycle > 3.33f) {
            val t = ((blinkCycle - 3.33f) / 0.17f).coerceIn(0f, 1f)
            (1f - sin(t * PI).toFloat() * 0.88f).coerceIn(0.14f, 1f)
        } else 1f

        val idleBreath = sin(idle.toDouble()).toFloat() * 0.014f
        val totalLift = state.bodyHopY + jumpLift
        val bodyY = 0.02f + totalLift + idleBreath * (1f - act * 0.45f)

        val hipSwayX = state.hipSway
        val hipTwistY = state.hipTwist + spinAngleDeg

        // Soft grounded contact shadow beneath stepping feet
        drawSoftFootShadow(lib, hipSwayX, totalLift)

        // All solid character meshes write depth cleanly with alpha = 1.0f
        GLES20.glDepthMask(true)
        pushMatrix()
        translate(hipSwayX, bodyY, 0f)
        rotateY(hipTwistY)

        when (character) {
            BeatBuddyCharacter.DOG -> drawNaturalDog(lib, state, act, idle, waveAmount, jumpLift, eyeOpenScale)
            BeatBuddyCharacter.CAT -> drawNaturalCat(lib, state, act, p, idle, waveAmount, jumpLift, eyeOpenScale)
            BeatBuddyCharacter.ROBOT -> drawNaturalRobot(lib, state, idle, waveAmount, jumpLift, eyeOpenScale)
        }

        popMatrix()
    }

    private fun drawSoftFootShadow(lib: BeatBuddyMeshLibrary, offsetX: Float, totalLift: Float) {
        val shadowScale = (0.54f - totalLift * 0.28f).coerceIn(0.30f, 0.58f)
        val shadowAlpha = (0.24f - totalLift * 0.22f).coerceIn(0.08f, 0.26f)
        GLES20.glDepthMask(false)
        pushMatrix()
        translate(offsetX * 0.85f, 0.008f, 0f)
        scale(shadowScale, 1f, shadowScale * 0.72f)
        drawMesh(lib.disc, 0.0f, 0.0f, 0.02f, 0f, shadowAlpha)
        popMatrix()
        GLES20.glDepthMask(true)
    }

    // -------------------------------------------------------------------------
    // NATURAL DOG — Plush golden puppy with visible dance steps & expressive arms
    // -------------------------------------------------------------------------
    private fun drawNaturalDog(
        lib: BeatBuddyMeshLibrary,
        state: BeatBuddyChoreographyState,
        act: Float,
        idle: Float,
        waveAmount: Float,
        jumpLift: Float,
        eyeOpenScale: Float
    ) {
        val furR = 0.88f; val furG = 0.63f; val furB = 0.35f
        val warmR = 0.82f; val warmG = 0.56f; val warmB = 0.29f
        val creamR = 0.97f; val creamG = 0.92f; val creamB = 0.83f
        val earR = 0.58f; val earG = 0.35f; val earB = 0.19f
        val noseR = 0.15f; val noseG = 0.10f; val noseB = 0.09f
        // Soft opaque warm-blushed cheek tone blended with fur (zero translucency artifacts)
        val cheekR = 0.93f; val cheekG = 0.60f; val cheekB = 0.50f

        drawDancingLeg(
            lib, x = -0.175f, hipY = 0.49f, upperLen = 0.21f, lowerLen = 0.20f,
            thighRadius = 0.102f, calfRadius = 0.088f,
            stepLift = state.leftStepLift, stepOutX = state.leftStepOutX,
            stepPitchDeg = state.leftStepPitch + jumpLift * 26f,
            kneeBendDeg = state.leftKneeBend, footYawDeg = state.leftFootYaw,
            splayDeg = -4f - jumpLift * 18f,
            legR = furR, legG = furG, legB = furB, footR = creamR, footG = creamG, footB = creamB
        )
        drawDancingLeg(
            lib, x = 0.175f, hipY = 0.49f, upperLen = 0.21f, lowerLen = 0.20f,
            thighRadius = 0.102f, calfRadius = 0.088f,
            stepLift = state.rightStepLift, stepOutX = state.rightStepOutX,
            stepPitchDeg = state.rightStepPitch + jumpLift * 26f,
            kneeBendDeg = state.rightKneeBend, footYawDeg = state.rightFootYaw,
            splayDeg = 4f + jumpLift * 18f,
            legR = furR, legG = furG, legB = furB, footR = creamR, footG = creamG, footB = creamB
        )

        // Solid plush pelvis overlapping seamlessly with both legs
        pushMatrix()
        translate(0f, 0.53f, -0.01f)
        scale(0.31f, 0.20f, 0.26f)
        drawMesh(lib.sphere, furR, furG, furB)
        popMatrix()

        // Counter-grooving torso
        val breathScale = 1f + sin(idle.toDouble()).toFloat() * 0.018f
        pushMatrix()
        translate(0f, 0.77f, 0f)
        rotateZ(state.chestTilt + waveAmount * 8f)
        rotateX(state.chestPitch)

        pushMatrix()
        translate(0f, -0.06f, 0f)
        scale(0.33f * breathScale, 0.34f, 0.28f * breathScale)
        drawMesh(lib.sphere, furR, furG, furB)
        popMatrix()
        pushMatrix()
        translate(0f, 0.14f, 0.01f)
        scale(0.285f * breathScale, 0.245f, 0.245f * breathScale)
        drawMesh(lib.sphere, furR, furG, furB)
        popMatrix()
        pushMatrix()
        translate(0f, 0.02f, 0.155f)
        scale(0.22f, 0.29f, 0.16f)
        drawMesh(lib.sphere, creamR, creamG, creamB)
        popMatrix()

        // Wide seamless neck + accent collar + gold tag
        pushMatrix()
        translate(0f, 0.35f, 0.01f)
        scale(0.185f, 0.165f, 0.175f)
        drawMesh(lib.sphere, furR, furG, furB)
        popMatrix()
        pushMatrix()
        translate(0f, 0.32f, 0.01f)
        scale(0.235f, 0.72f, 0.22f)
        drawMesh(lib.ring, accentRgb[0], accentRgb[1], accentRgb[2], 0.18f)
        popMatrix()
        pushMatrix()
        translate(0f, 0.245f, 0.235f)
        scale(0.052f, 0.052f, 0.028f)
        drawMesh(lib.sphere, 0.98f, 0.82f, 0.36f, 0.22f)
        popMatrix()

        // Flowing 4-segment tail
        drawFlowingDogTail(lib, state, furR, furG, furB, warmR, warmG, warmB, creamR, creamG, creamB)

        // Independent expressive dancing arms
        val leftLift = state.leftArmLift + jumpLift * 105f
        val rightLift = if (waveAmount > 0.01f) {
            132f * waveAmount + sin(state.reactionProgress * 22.0).toFloat() * 18f * waveAmount
        } else {
            state.rightArmLift + jumpLift * 105f
        }
        val rightElbow = if (waveAmount > 0.01f) {
            34f + sin(state.reactionProgress * 22.0).toFloat() * 24f * waveAmount
        } else {
            state.rightElbowBend
        }
        drawDancingArm(
            lib, x = -0.255f, y = 0.20f, side = -1, upperLen = 0.19f, lowerLen = 0.18f,
            upperRadius = 0.086f, lowerRadius = 0.076f,
            swingDeg = state.leftArmSwing, liftDeg = leftLift,
            inwardDeg = state.leftArmInward, elbowBendDeg = state.leftElbowBend,
            armR = furR, armG = furG, armB = furB, pawR = creamR, pawG = creamG, pawB = creamB
        )
        drawDancingArm(
            lib, x = 0.255f, y = 0.20f, side = 1, upperLen = 0.19f, lowerLen = 0.18f,
            upperRadius = 0.086f, lowerRadius = 0.076f,
            swingDeg = state.rightArmSwing, liftDeg = rightLift,
            inwardDeg = state.rightArmInward, elbowBendDeg = rightElbow,
            armR = furR, armG = furG, armB = furB, pawR = creamR, pawG = creamG, pawB = creamB
        )

        // Expressive head
        pushMatrix()
        translate(0f, 0.60f, 0.02f)
        rotateY(state.headLagYaw)
        rotateX(state.headLagNod)
        rotateZ(state.headLagTilt - waveAmount * 12f)

        pushMatrix()
        scale(0.36f, 0.34f, 0.34f)
        drawMesh(lib.sphere, furR, furG, furB)
        popMatrix()
        for (side in intArrayOf(-1, 1)) {
            pushMatrix()
            translate(side * 0.18f, -0.08f, 0.19f)
            scale(0.16f, 0.13f, 0.14f)
            drawMesh(lib.sphere, furR, furG, furB)
            popMatrix()
            // Solid soft peach cheek accents
            pushMatrix()
            translate(side * 0.21f, -0.045f, 0.265f)
            scale(0.055f, 0.032f, 0.026f)
            drawMesh(lib.sphere, cheekR, cheekG, cheekB)
            popMatrix()
        }
        // Soft cream snout + nose
        pushMatrix()
        translate(0f, -0.065f, 0.30f)
        scale(0.19f, 0.135f, 0.165f)
        drawMesh(lib.sphere, creamR, creamG, creamB)
        popMatrix()
        pushMatrix()
        translate(0f, -0.005f, 0.425f)
        scale(0.078f, 0.056f, 0.060f)
        drawMesh(lib.sphere, noseR, noseG, noseB)
        popMatrix()

        // Joyful pink tongue peeking out while dancing or waving
        if (act > 0.18f || waveAmount > 0.08f) {
            val tongueScale = 0.58f + 0.42f * maxOf(act, waveAmount)
            pushMatrix()
            translate(0f, -0.15f, 0.365f)
            rotateX(20f)
            scale(0.052f, 0.068f * tongueScale, 0.026f)
            drawMesh(lib.sphere, 0.94f, 0.48f, 0.54f)
            popMatrix()
        }

        drawNaturalEyes(lib, 0.135f, 0.058f, 0.305f, 0.056f, eyeOpenScale, noseR, noseG, noseB)
        for (side in intArrayOf(-1, 1)) {
            pushMatrix()
            translate(side * 0.135f, 0.145f + state.mid * 0.016f * act, 0.30f)
            rotateZ(-side * 10f)
            scale(0.058f, 0.022f, 0.024f)
            drawMesh(lib.sphere, creamR, creamG, creamB)
            popMatrix()
        }

        // Seamless floppy ears
        val earFlop = state.earLagFlop + jumpLift * 34f
        for (side in intArrayOf(-1, 1)) {
            pushMatrix()
            translate(side * 0.29f, 0.15f, -0.01f)
            pushMatrix()
            scale(0.115f, 0.115f, 0.11f)
            drawMesh(lib.sphere, earR, earG, earB)
            popMatrix()
            rotateZ(side * earFlop)
            rotateX(10f)
            translate(0f, -0.18f, 0f)
            scale(0.22f, 0.22f, 0.16f)
            drawMesh(lib.capsule, earR, earG, earB)
            popMatrix()
        }

        popMatrix() // head
        popMatrix() // torso
    }

    private fun drawFlowingDogTail(
        lib: BeatBuddyMeshLibrary,
        state: BeatBuddyChoreographyState,
        furR: Float, furG: Float, furB: Float,
        warmR: Float, warmG: Float, warmB: Float,
        creamR: Float, creamG: Float, creamB: Float
    ) {
        pushMatrix()
        translate(0f, -0.11f, -0.22f)
        pushMatrix()
        scale(0.10f, 0.10f, 0.10f)
        drawMesh(lib.sphere, furR, furG, furB)
        popMatrix()

        rotateY(state.tailLagBase)
        rotateX(-38f - state.bass * 12f * state.activeBlend)
        drawTailSegment(lib, len = 0.14f, radius = 0.080f, furR, furG, furB)

        translate(0f, 0.125f, 0f)
        rotateY(state.tailLagMid * 0.52f)
        rotateZ(state.tailLagBase * 0.16f)
        rotateX(14f)
        drawTailSegment(lib, len = 0.135f, radius = 0.074f, warmR, warmG, warmB)

        translate(0f, 0.12f, 0f)
        rotateY(state.tailLagTip * 0.48f)
        rotateX(16f)
        drawTailSegment(lib, len = 0.12f, radius = 0.066f, furR, furG, furB)

        translate(0f, 0.11f, 0f)
        rotateY(state.tailLagTip * 0.35f)
        rotateX(12f)
        drawTailSegment(lib, len = 0.10f, radius = 0.056f, creamR, creamG, creamB)
        popMatrix()
    }

    // -------------------------------------------------------------------------
    // NATURAL CAT — Plush velvet kitty with visible dance steps & flowing S-tail
    // -------------------------------------------------------------------------
    private fun drawNaturalCat(
        lib: BeatBuddyMeshLibrary,
        state: BeatBuddyChoreographyState,
        act: Float,
        p: Float,
        idle: Float,
        waveAmount: Float,
        jumpLift: Float,
        eyeOpenScale: Float
    ) {
        val coatR = 0.90f; val coatG = 0.87f; val coatB = 0.92f
        val creamR = 0.99f; val creamG = 0.97f; val creamB = 0.95f
        val stripeR = 0.70f; val stripeG = 0.66f; val stripeB = 0.76f
        val pinkR = 0.96f; val pinkG = 0.60f; val pinkB = 0.72f
        val cheekR = 0.94f; val cheekG = 0.73f; val cheekB = 0.82f
        val eyeR = 0.15f; val eyeG = 0.22f; val eyeB = 0.20f

        drawDancingLeg(
            lib, x = -0.155f, hipY = 0.48f, upperLen = 0.205f, lowerLen = 0.195f,
            thighRadius = 0.094f, calfRadius = 0.080f,
            stepLift = state.leftStepLift, stepOutX = state.leftStepOutX,
            stepPitchDeg = state.leftStepPitch + jumpLift * 26f,
            kneeBendDeg = state.leftKneeBend, footYawDeg = state.leftFootYaw,
            splayDeg = -3f - jumpLift * 16f,
            legR = coatR, legG = coatG, legB = coatB, footR = creamR, footG = creamG, footB = creamB
        )
        drawDancingLeg(
            lib, x = 0.155f, hipY = 0.48f, upperLen = 0.205f, lowerLen = 0.195f,
            thighRadius = 0.094f, calfRadius = 0.080f,
            stepLift = state.rightStepLift, stepOutX = state.rightStepOutX,
            stepPitchDeg = state.rightStepPitch + jumpLift * 26f,
            kneeBendDeg = state.rightKneeBend, footYawDeg = state.rightFootYaw,
            splayDeg = 3f + jumpLift * 16f,
            legR = coatR, legG = coatG, legB = coatB, footR = creamR, footG = creamG, footB = creamB
        )

        // Solid plush pelvis bridging thighs
        pushMatrix()
        translate(0f, 0.52f, -0.01f)
        scale(0.28f, 0.19f, 0.24f)
        drawMesh(lib.sphere, coatR, coatG, coatB)
        popMatrix()

        val breathScale = 1f + sin(idle.toDouble()).toFloat() * 0.016f
        pushMatrix()
        translate(0f, 0.76f, 0f)
        rotateZ(state.chestTilt * 1.08f + waveAmount * 8f)
        rotateX(state.chestPitch)

        pushMatrix()
        translate(0f, -0.05f, 0f)
        scale(0.29f * breathScale, 0.34f, 0.25f * breathScale)
        drawMesh(lib.sphere, coatR, coatG, coatB)
        popMatrix()
        pushMatrix()
        translate(0f, 0.14f, 0.01f)
        scale(0.255f * breathScale, 0.235f, 0.225f * breathScale)
        drawMesh(lib.sphere, coatR, coatG, coatB)
        popMatrix()
        pushMatrix()
        translate(0f, 0.02f, 0.14f)
        scale(0.20f, 0.28f, 0.145f)
        drawMesh(lib.sphere, creamR, creamG, creamB)
        popMatrix()

        // Seamless neck + collar + bell
        pushMatrix()
        translate(0f, 0.34f, 0.01f)
        scale(0.17f, 0.155f, 0.16f)
        drawMesh(lib.sphere, coatR, coatG, coatB)
        popMatrix()
        pushMatrix()
        translate(0f, 0.31f, 0.01f)
        scale(0.21f, 0.66f, 0.20f)
        drawMesh(lib.ring, accentRgb[0], accentRgb[1], accentRgb[2], 0.20f)
        popMatrix()
        pushMatrix()
        translate(0f, 0.245f, 0.21f)
        scale(0.048f, 0.048f, 0.048f)
        drawMesh(lib.sphere, 0.98f, 0.84f, 0.40f, 0.26f)
        popMatrix()

        drawFlowingCatTail(lib, state, coatR, coatG, coatB, stripeR, stripeG, stripeB, creamR, creamG, creamB)

        val leftLift = state.leftArmLift + jumpLift * 108f
        val rightLift = if (waveAmount > 0.01f) {
            134f * waveAmount + sin(state.reactionProgress * 22.0).toFloat() * 18f * waveAmount
        } else {
            state.rightArmLift + jumpLift * 108f
        }
        val rightElbow = if (waveAmount > 0.01f) {
            34f + sin(state.reactionProgress * 22.0).toFloat() * 24f * waveAmount
        } else {
            state.rightElbowBend
        }
        drawDancingArm(
            lib, x = -0.23f, y = 0.20f, side = -1, upperLen = 0.185f, lowerLen = 0.175f,
            upperRadius = 0.078f, lowerRadius = 0.070f,
            swingDeg = state.leftArmSwing, liftDeg = leftLift,
            inwardDeg = state.leftArmInward, elbowBendDeg = state.leftElbowBend,
            armR = coatR, armG = coatG, armB = coatB, pawR = creamR, pawG = creamG, pawB = creamB
        )
        drawDancingArm(
            lib, x = 0.23f, y = 0.20f, side = 1, upperLen = 0.185f, lowerLen = 0.175f,
            upperRadius = 0.078f, lowerRadius = 0.070f,
            swingDeg = state.rightArmSwing, liftDeg = rightLift,
            inwardDeg = state.rightArmInward, elbowBendDeg = rightElbow,
            armR = coatR, armG = coatG, armB = coatB, pawR = creamR, pawG = creamG, pawB = creamB
        )

        // Cat head
        pushMatrix()
        translate(0f, 0.59f, 0.01f)
        rotateY(state.headLagYaw)
        rotateX(state.headLagNod)
        rotateZ(state.headLagTilt * 1.06f - waveAmount * 14f)

        pushMatrix()
        scale(0.365f, 0.32f, 0.32f)
        drawMesh(lib.sphere, coatR, coatG, coatB)
        popMatrix()
        for (i in -1..1) {
            pushMatrix()
            translate(i * 0.065f, 0.21f, 0.22f)
            rotateZ(-i * 12f)
            scale(0.024f, 0.072f, 0.024f)
            drawMesh(lib.sphere, stripeR, stripeG, stripeB)
            popMatrix()
        }

        for (side in intArrayOf(-1, 1)) {
            pushMatrix()
            translate(side * 0.095f, -0.062f, 0.285f)
            scale(0.105f, 0.078f, 0.074f)
            drawMesh(lib.sphere, creamR, creamG, creamB)
            popMatrix()
            pushMatrix()
            translate(side * 0.205f, -0.045f, 0.25f)
            scale(0.054f, 0.030f, 0.024f)
            drawMesh(lib.sphere, cheekR, cheekG, cheekB)
            popMatrix()
            for (w in 0..1) {
                pushMatrix()
                translate(side * 0.25f, -0.045f - w * 0.036f, 0.22f)
                rotateZ(side * (82f + w * 12f))
                rotateX(10f)
                scale(0.016f, 0.085f, 0.016f)
                drawMesh(lib.capsule, stripeR, stripeG, stripeB)
                popMatrix()
            }
        }
        pushMatrix()
        translate(0f, -0.015f, 0.335f)
        scale(0.048f, 0.036f, 0.038f)
        drawMesh(lib.sphere, pinkR, pinkG, pinkB)
        popMatrix()

        drawNaturalEyes(lib, 0.13f, 0.056f, 0.282f, 0.058f, eyeOpenScale, eyeR, eyeG, eyeB)

        val earTwitch = sin((p * 1.55 - 0.6).toDouble()).toFloat() * (5.5f + state.treble * 12f) * act
        for (side in intArrayOf(-1, 1)) {
            pushMatrix()
            translate(side * 0.21f, 0.265f, 0.0f)
            rotateZ(-side * (16f + earTwitch * side))
            pushMatrix()
            translate(0f, -0.10f, 0f)
            scale(0.11f, 0.09f, 0.095f)
            drawMesh(lib.sphere, coatR, coatG, coatB)
            popMatrix()
            pushMatrix()
            scale(0.125f, 0.20f, 0.105f)
            drawMesh(lib.cone, coatR, coatG, coatB)
            popMatrix()
            pushMatrix()
            translate(0f, -0.015f, 0.052f)
            scale(0.072f, 0.125f, 0.048f)
            drawMesh(lib.cone, pinkR, pinkG, pinkB)
            popMatrix()
            popMatrix()
        }

        popMatrix() // head
        popMatrix() // torso
    }

    private fun drawFlowingCatTail(
        lib: BeatBuddyMeshLibrary,
        state: BeatBuddyChoreographyState,
        coatR: Float, coatG: Float, coatB: Float,
        stripeR: Float, stripeG: Float, stripeB: Float,
        creamR: Float, creamG: Float, creamB: Float
    ) {
        pushMatrix()
        translate(0f, -0.13f, -0.20f)
        pushMatrix()
        scale(0.088f, 0.088f, 0.088f)
        drawMesh(lib.sphere, coatR, coatG, coatB)
        popMatrix()

        rotateY(state.tailLagBase * 0.95f)
        rotateX(-34f)
        drawTailSegment(lib, len = 0.155f, radius = 0.068f, coatR, coatG, coatB)

        translate(0f, 0.145f, 0f)
        rotateZ(state.tailLagMid * 0.56f)
        rotateX(22f)
        drawTailSegment(lib, len = 0.15f, radius = 0.062f, stripeR, stripeG, stripeB)

        translate(0f, 0.14f, 0f)
        rotateZ(state.tailLagTip * 0.44f - state.tailLagBase * 0.22f)
        rotateX(18f)
        drawTailSegment(lib, len = 0.135f, radius = 0.056f, coatR, coatG, coatB)

        translate(0f, 0.125f, 0f)
        rotateZ(-state.tailLagTip * 0.32f)
        rotateX(14f)
        drawTailSegment(lib, len = 0.105f, radius = 0.048f, creamR, creamG, creamB)
        popMatrix()
    }

    // -------------------------------------------------------------------------
    // NATURAL ROBOT — Smooth ceramic companion bot with full-body dance moves
    // -------------------------------------------------------------------------
    private fun drawNaturalRobot(
        lib: BeatBuddyMeshLibrary,
        state: BeatBuddyChoreographyState,
        idle: Float,
        waveAmount: Float,
        jumpLift: Float,
        eyeOpenScale: Float
    ) {
        val shellR = 0.93f; val shellG = 0.95f; val shellB = 0.98f
        val jointR = 0.28f; val jointG = 0.33f; val jointB = 0.42f
        val visorR = 0.09f; val visorG = 0.12f; val visorB = 0.18f

        drawDancingLeg(
            lib, x = -0.175f, hipY = 0.49f, upperLen = 0.21f, lowerLen = 0.20f,
            thighRadius = 0.096f, calfRadius = 0.086f,
            stepLift = state.leftStepLift, stepOutX = state.leftStepOutX,
            stepPitchDeg = state.leftStepPitch + jumpLift * 26f,
            kneeBendDeg = state.leftKneeBend, footYawDeg = state.leftFootYaw,
            splayDeg = -3f - jumpLift * 16f,
            legR = jointR, legG = jointG, legB = jointB, footR = shellR, footG = shellG, footB = shellB
        )
        drawDancingLeg(
            lib, x = 0.175f, hipY = 0.49f, upperLen = 0.21f, lowerLen = 0.20f,
            thighRadius = 0.096f, calfRadius = 0.086f,
            stepLift = state.rightStepLift, stepOutX = state.rightStepOutX,
            stepPitchDeg = state.rightStepPitch + jumpLift * 26f,
            kneeBendDeg = state.rightKneeBend, footYawDeg = state.rightFootYaw,
            splayDeg = 3f + jumpLift * 16f,
            legR = jointR, legG = jointG, legB = jointB, footR = shellR, footG = shellG, footB = shellB
        )

        pushMatrix()
        translate(0f, 0.53f, 0f)
        scale(0.25f, 0.15f, 0.22f)
        drawMesh(lib.sphere, jointR, jointG, jointB)
        popMatrix()

        pushMatrix()
        translate(0f, 0.78f, 0f)
        rotateZ(state.chestTilt + waveAmount * 8f)
        rotateX(state.chestPitch)

        val breathScale = 1f + sin(idle.toDouble()).toFloat() * 0.012f
        pushMatrix()
        scale(0.32f * breathScale, 0.35f, 0.26f * breathScale)
        drawMesh(lib.sphere, shellR, shellG, shellB)
        popMatrix()

        // Glowing bass-reactive chest core
        val coreScale = 0.10f + state.bass * 0.032f + state.beatImpulse * 0.022f
        pushMatrix()
        translate(0f, 0.04f, 0.245f)
        scale(coreScale, coreScale, 0.036f)
        drawMesh(lib.sphere, accentRgb[0], accentRgb[1], accentRgb[2], 0.65f + state.bass * 0.25f)
        popMatrix()

        val leftLift = state.leftArmLift + jumpLift * 110f
        val rightLift = if (waveAmount > 0.01f) {
            136f * waveAmount + sin(state.reactionProgress * 22.0).toFloat() * 18f * waveAmount
        } else {
            state.rightArmLift + jumpLift * 110f
        }
        val rightElbow = if (waveAmount > 0.01f) {
            34f + sin(state.reactionProgress * 22.0).toFloat() * 24f * waveAmount
        } else {
            state.rightElbowBend
        }
        drawDancingArm(
            lib, x = -0.30f, y = 0.20f, side = -1, upperLen = 0.19f, lowerLen = 0.18f,
            upperRadius = 0.082f, lowerRadius = 0.074f,
            swingDeg = state.leftArmSwing, liftDeg = leftLift,
            inwardDeg = state.leftArmInward, elbowBendDeg = state.leftElbowBend,
            armR = shellR, armG = shellG, armB = shellB, pawR = jointR, pawG = jointG, pawB = jointB
        )
        drawDancingArm(
            lib, x = 0.30f, y = 0.20f, side = 1, upperLen = 0.19f, lowerLen = 0.18f,
            upperRadius = 0.082f, lowerRadius = 0.074f,
            swingDeg = state.rightArmSwing, liftDeg = rightLift,
            inwardDeg = state.rightArmInward, elbowBendDeg = rightElbow,
            armR = shellR, armG = shellG, armB = shellB, pawR = jointR, pawG = jointG, pawB = jointB
        )

        pushMatrix()
        translate(0f, 0.34f, 0f)
        scale(0.145f, 0.125f, 0.14f)
        drawMesh(lib.sphere, jointR, jointG, jointB)
        popMatrix()

        pushMatrix()
        translate(0f, 0.59f, 0f)
        rotateY(state.headLagYaw)
        rotateX(state.headLagNod)
        rotateZ(state.headLagTilt - waveAmount * 13f)

        pushMatrix()
        scale(0.375f, 0.305f, 0.305f)
        drawMesh(lib.sphere, shellR, shellG, shellB)
        popMatrix()
        pushMatrix()
        translate(0f, 0.01f, 0.125f)
        scale(0.295f, 0.20f, 0.21f)
        drawMesh(lib.sphere, visorR, visorG, visorB)
        popMatrix()

        val eyeH = (0.060f + state.mid * 0.018f) * eyeOpenScale
        for (side in intArrayOf(-1, 1)) {
            pushMatrix()
            translate(side * 0.12f, 0.025f, 0.32f)
            scale(0.056f, eyeH, 0.024f)
            drawMesh(lib.sphere, accentRgb[0], accentRgb[1], accentRgb[2], 0.88f)
            popMatrix()
            pushMatrix()
            translate(side * 0.37f, 0.0f, 0f)
            scale(0.062f, 0.12f, 0.12f)
            drawMesh(lib.sphere, jointR, jointG, jointB)
            popMatrix()
        }

        // Springy lagged antenna
        val antennaSway = state.tailLagMid * 0.42f
        pushMatrix()
        translate(0f, 0.28f, 0f)
        rotateZ(antennaSway)
        pushMatrix()
        translate(0f, 0.10f, 0f)
        scale(0.046f, 0.115f, 0.046f)
        drawMesh(lib.capsule, jointR, jointG, jointB)
        popMatrix()
        pushMatrix()
        translate(0f, 0.23f, 0f)
        scale(0.064f, 0.064f, 0.064f)
        drawMesh(lib.sphere, secondaryRgb[0], secondaryRgb[1], secondaryRgb[2], 0.80f + state.beatImpulse * 0.2f)
        popMatrix()
        popMatrix()

        popMatrix() // head
        popMatrix() // torso
    }

    // -------------------------------------------------------------------------
    // SEAMLESS OVERLAPPING ANATOMICAL LIMBS & FOOTWORK HELPERS
    // -------------------------------------------------------------------------
    private fun drawTailSegment(
        lib: BeatBuddyMeshLibrary,
        len: Float,
        radius: Float,
        r: Float,
        g: Float,
        b: Float
    ) {
        pushMatrix()
        scale(radius * 1.02f, radius * 1.02f, radius * 1.02f)
        drawMesh(lib.sphere, r, g, b)
        popMatrix()
        pushMatrix()
        translate(0f, len * 0.5f, 0f)
        scale(radius * 2.0f, len * 0.58f, radius * 2.0f)
        drawMesh(lib.capsule, r, g, b)
        popMatrix()
    }

    private fun drawDancingLeg(
        lib: BeatBuddyMeshLibrary,
        x: Float,
        hipY: Float,
        upperLen: Float,
        lowerLen: Float,
        thighRadius: Float,
        calfRadius: Float,
        stepLift: Float,
        stepOutX: Float,
        stepPitchDeg: Float,
        kneeBendDeg: Float,
        footYawDeg: Float,
        splayDeg: Float,
        legR: Float,
        legG: Float,
        legB: Float,
        footR: Float,
        footG: Float,
        footB: Float
    ) {
        // Lateral step-out angle smoothly abducts leg from hip so pelvis stays connected while foot steps wide!
        val sideStepDeg = stepOutX * 150f
        pushMatrix()
        translate(x + stepOutX * 0.25f, hipY + stepLift * 0.35f, 0f)
        rotateY(footYawDeg * 0.45f)
        rotateZ(splayDeg + sideStepDeg)

        // Hip haunch dome nested deeply into pelvis
        pushMatrix()
        scale(thighRadius * 1.18f, thighRadius * 1.18f, thighRadius * 1.18f)
        drawMesh(lib.sphere, legR, legG, legB)
        popMatrix()

        // Thigh lifts forward/upward during dance steps
        val totalThighPitch = -kneeBendDeg * 0.72f - stepLift * 145f - stepPitchDeg
        rotateX(totalThighPitch)
        pushMatrix()
        translate(0f, -upperLen * 0.5f, 0f)
        scale(thighRadius * 2.0f, upperLen * 0.62f, thighRadius * 2.0f)
        drawMesh(lib.capsule, legR, legG, legB)
        popMatrix()

        // Knee joint sphere
        translate(0f, -upperLen, 0f)
        pushMatrix()
        scale(calfRadius * 1.10f, calfRadius * 1.10f, calfRadius * 1.10f)
        drawMesh(lib.sphere, legR, legG, legB)
        popMatrix()

        // Shin bends cleanly at knee
        val shinBend = (kneeBendDeg * 1.38f + stepLift * 175f).coerceIn(0f, 88f)
        rotateX(shinBend)
        pushMatrix()
        translate(0f, -lowerLen * 0.5f, 0f)
        scale(calfRadius * 2.0f, lowerLen * 0.62f, calfRadius * 2.0f)
        drawMesh(lib.capsule, legR, legG, legB)
        popMatrix()

        // Ankle overlap + sculpted plush paw counter-rotated gracefully
        translate(0f, -lowerLen, 0.022f)
        pushMatrix()
        scale(calfRadius * 0.98f, calfRadius * 0.88f, calfRadius * 0.98f)
        drawMesh(lib.sphere, footR, footG, footB)
        popMatrix()
        rotateX(-(totalThighPitch + shinBend) * 0.65f)
        rotateY(footYawDeg * 0.55f)
        translate(0f, -0.025f, 0.030f)
        scale(calfRadius * 1.42f, calfRadius * 0.84f, calfRadius * 1.92f)
        drawMesh(lib.sphere, footR, footG, footB)
        popMatrix()
    }

    /**
     * Articulated 2-segment dancing arm supporting outward lift, forward/back swing,
     * inward cross-chest reach (for claps & groove moves), and dynamic elbow bends.
     *
     * @param side `-1` for left arm, `+1` for right arm.
     * @param liftDeg Positive lifts arm outward & upward (0 = resting down, 90 = T-pose, 135 = high cheer/point).
     * @param inwardDeg Positive rotates arm forward/inward across chest (e.g. clap).
     */
    private fun drawDancingArm(
        lib: BeatBuddyMeshLibrary,
        x: Float,
        y: Float,
        side: Int,
        upperLen: Float,
        lowerLen: Float,
        upperRadius: Float,
        lowerRadius: Float,
        swingDeg: Float,
        liftDeg: Float,
        inwardDeg: Float,
        elbowBendDeg: Float,
        armR: Float,
        armG: Float,
        armB: Float,
        pawR: Float,
        pawG: Float,
        pawB: Float
    ) {
        pushMatrix()
        translate(x, y, 0f)

        // Rounded shoulder socket nested smoothly into torso
        pushMatrix()
        scale(upperRadius * 1.20f, upperRadius * 1.20f, upperRadius * 1.20f)
        drawMesh(lib.sphere, armR, armG, armB)
        popMatrix()

        rotateY(-side * inwardDeg)
        rotateX(-swingDeg)
        rotateZ(side * liftDeg)

        // Upper arm
        pushMatrix()
        translate(0f, -upperLen * 0.5f, 0f)
        scale(upperRadius * 2.0f, upperLen * 0.62f, upperRadius * 2.0f)
        drawMesh(lib.capsule, armR, armG, armB)
        popMatrix()

        // Elbow sphere
        translate(0f, -upperLen, 0f)
        pushMatrix()
        scale(lowerRadius * 1.10f, lowerRadius * 1.10f, lowerRadius * 1.10f)
        drawMesh(lib.sphere, armR, armG, armB)
        popMatrix()

        // Forearm bends forward/upward naturally
        rotateX(-elbowBendDeg)
        pushMatrix()
        translate(0f, -lowerLen * 0.5f, 0f)
        scale(lowerRadius * 2.0f, lowerLen * 0.62f, lowerRadius * 2.0f)
        drawMesh(lib.capsule, armR, armG, armB)
        popMatrix()

        // Plush rounded paw
        translate(0f, -lowerLen, 0f)
        scale(lowerRadius * 1.26f, lowerRadius * 1.16f, lowerRadius * 1.34f)
        drawMesh(lib.sphere, pawR, pawG, pawB)
        popMatrix()
    }

    private fun drawNaturalEyes(
        lib: BeatBuddyMeshLibrary,
        eyeX: Float,
        eyeY: Float,
        eyeZ: Float,
        radius: Float,
        openScale: Float,
        r: Float,
        g: Float,
        b: Float
    ) {
        for (side in intArrayOf(-1, 1)) {
            pushMatrix()
            translate(side * eyeX, eyeY, eyeZ)
            scale(radius, radius * 1.08f * openScale, radius * 0.72f)
            drawMesh(lib.sphere, r, g, b)
            popMatrix()
            if (openScale > 0.42f) {
                pushMatrix()
                translate(side * eyeX + 0.016f, eyeY + 0.020f, eyeZ + radius * 0.62f)
                scale(radius * 0.32f, radius * 0.32f, radius * 0.22f)
                drawMesh(lib.sphere, 1f, 1f, 1f, 0.92f)
                popMatrix()
            }
        }
    }

    // -------------------------------------------------------------------------
    // MATRIX STACK & DRAW HELPERS
    // -------------------------------------------------------------------------
    private fun resetStack() {
        stackTop = 0
        Matrix.setIdentityM(matrixStack[0], 0)
    }

    private fun pushMatrix() {
        if (stackTop + 1 >= matrixStack.size) return
        System.arraycopy(matrixStack[stackTop], 0, matrixStack[stackTop + 1], 0, 16)
        stackTop++
    }

    private fun popMatrix() {
        if (stackTop > 0) stackTop--
    }

    private fun translate(x: Float, y: Float, z: Float) {
        Matrix.translateM(matrixStack[stackTop], 0, x, y, z)
    }

    private fun scale(x: Float, y: Float, z: Float) {
        Matrix.scaleM(matrixStack[stackTop], 0, x, y, z)
    }

    private fun rotateX(deg: Float) {
        Matrix.rotateM(matrixStack[stackTop], 0, deg, 1f, 0f, 0f)
    }

    private fun rotateY(deg: Float) {
        Matrix.rotateM(matrixStack[stackTop], 0, deg, 0f, 1f, 0f)
    }

    private fun rotateZ(deg: Float) {
        Matrix.rotateM(matrixStack[stackTop], 0, deg, 0f, 0f, 1f)
    }

    private fun drawMesh(
        mesh: BeatBuddyMesh,
        r: Float,
        g: Float,
        b: Float,
        emissive: Float = 0f,
        alpha: Float = 1f
    ) {
        val model = matrixStack[stackTop]
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
        GLES20.glUniformMatrix4fv(uMvpMatrix, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModelMatrix, 1, false, model, 0)
        GLES20.glUniform3f(uBaseColor, r, g, b)
        GLES20.glUniform1f(uEmissive, emissive)
        GLES20.glUniform1f(uAlpha, alpha)
        mesh.draw(aPosition, aNormal)
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        return shader
    }

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 uMvpMatrix;
            uniform mat4 uModelMatrix;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            void main() {
                vec4 worldPos = uModelMatrix * vec4(aPosition, 1.0);
                vWorldPos = worldPos.xyz;
                vWorldNormal = normalize(mat3(uModelMatrix) * aNormal);
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
            }
        """

        // Studio 3-point velvety plush lighting with soft wrap-diffuse warmth
        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec3 uBaseColor;
            uniform vec3 uAccentColor;
            uniform float uEmissive;
            uniform float uAlpha;
            uniform vec3 uCameraPos;
            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            void main() {
                vec3 N = normalize(vWorldNormal);
                vec3 V = normalize(uCameraPos - vWorldPos);
                vec3 keyDir = normalize(vec3(0.42, 0.82, 0.80));
                vec3 fillDir = normalize(vec3(-0.68, 0.34, 0.48));

                // Soft wrap diffuse gives solid plush 3D volume without harsh dark creases
                float keyDiff = max((dot(N, keyDir) + 0.22) / 1.22, 0.0);
                float fillDiff = max(dot(N, fillDir), 0.0);
                float hemi = N.y * 0.5 + 0.5;
                vec3 ambient = mix(vec3(0.36, 0.34, 0.38), vec3(0.58, 0.58, 0.61), hemi);

                vec3 H = normalize(keyDir + V);
                float spec = pow(max(dot(N, H), 0.0), 26.0) * 0.16;
                float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * 0.20;

                vec3 lit = uBaseColor * (ambient + vec3(1.0, 0.97, 0.93) * keyDiff * 0.58 + vec3(0.88, 0.93, 1.0) * fillDiff * 0.22);
                lit += vec3(1.0, 0.98, 0.96) * spec;
                lit += mix(vec3(1.0), uAccentColor, 0.38) * rim;
                vec3 finalColor = mix(lit, uBaseColor * 1.08, clamp(uEmissive, 0.0, 1.0));
                gl_FragColor = vec4(finalColor, uAlpha);
            }
        """
    }
}
