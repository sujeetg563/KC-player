package com.kclab.kcplayer.ui.beatbuddy

import android.content.Context
import android.graphics.SurfaceTexture
import android.os.SystemClock
import android.view.TextureView
import android.view.View
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.kclab.kcplayer.player.VisualizerFrame
import kotlinx.coroutines.flow.StateFlow
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.egl.EGLSurface

/**
 * Transparent hardware-accelerated OpenGL ES 2.0 TextureView for BeatBuddy.
 *
 * - `isOpaque = false` + RGBA8 EGL config lets the large, solid 3D character dance cleanly
 *   with ZERO card or box background.
 * - Immediately suspends the render thread on ON_PAUSE, window invisibility, or detachment
 *   so background audio playback consumes 0% GPU / 0% animation CPU.
 */
class BeatBuddyGLTextureView(
    context: Context,
    private val audioDriver: BeatBuddyAudioDriver
) : TextureView(context), TextureView.SurfaceTextureListener {

    private var renderThread: RenderThread? = null

    @Volatile var character: BeatBuddyCharacter = BeatBuddyCharacter.DOG
    @Volatile var isPlaying: Boolean = false
    @Volatile var accentR: Float = 0.96f
    @Volatile var accentG: Float = 0.62f
    @Volatile var accentB: Float = 0.04f
    @Volatile var secR: Float = 1.0f
    @Volatile var secG: Float = 0.80f
    @Volatile var secB: Float = 0.39f
    @Volatile private var lifecyclePaused: Boolean = false
    @Volatile private var windowVisible: Boolean = true

    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    private fun isEffectivelyPaused(): Boolean = lifecyclePaused || !windowVisible

    fun updatePalette(palette: BeatBuddyPalette) {
        accentR = palette.accentColor.red
        accentG = palette.accentColor.green
        accentB = palette.accentColor.blue
        secR = palette.secondaryGlow.red
        secG = palette.secondaryGlow.green
        secB = palette.secondaryGlow.blue
        renderThread?.wakeUp()
    }

    fun updatePlayback(playing: Boolean, selectedCharacter: BeatBuddyCharacter) {
        val changed = isPlaying != playing || character != selectedCharacter
        isPlaying = playing
        character = selectedCharacter
        if (changed) {
            renderThread?.wakeUp()
        }
    }

    fun wakeForReaction() {
        renderThread?.wakeUp()
    }

    fun setLifecyclePaused(paused: Boolean) {
        lifecyclePaused = paused
        renderThread?.setPaused(isEffectivelyPaused())
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        windowVisible = (visibility == View.VISIBLE)
        renderThread?.setPaused(isEffectivelyPaused())
        if (!windowVisible) {
            audioDriver.release()
        }
    }

    override fun onDetachedFromWindow() {
        stopAndRelease()
        super.onDetachedFromWindow()
    }

    fun stopAndRelease() {
        val thread = renderThread
        renderThread = null
        thread?.requestExitAndWait()
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        stopAndRelease()
        renderThread = RenderThread(surface, width, height).also {
            it.setPaused(isEffectivelyPaused())
            it.start()
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        renderThread?.onResize(width, height)
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        stopAndRelease()
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    private inner class RenderThread(
        private val surfaceTexture: SurfaceTexture,
        initialWidth: Int,
        initialHeight: Int
    ) : Thread("BeatBuddyGLThread") {

        private val lock = Object()
        private var running = true
        private var paused = false
        private var pendingWidth = initialWidth
        private var pendingHeight = initialHeight
        private var sizeChanged = true

        private val renderer = BeatBuddyGLRenderer()
        private val choreography = BeatBuddyChoreographyState()

        fun setPaused(isPaused: Boolean) {
            synchronized(lock) {
                paused = isPaused
                if (!isPaused) lock.notifyAll()
            }
        }

        fun wakeUp() {
            synchronized(lock) {
                lock.notifyAll()
            }
        }

        fun onResize(width: Int, height: Int) {
            synchronized(lock) {
                pendingWidth = width
                pendingHeight = height
                sizeChanged = true
                lock.notifyAll()
            }
        }

        fun requestExitAndWait() {
            synchronized(lock) {
                running = false
                lock.notifyAll()
            }
            try {
                join(400)
            } catch (_: InterruptedException) {
            }
        }

        override fun run() {
            val egl = EGLContext.getEGL() as? EGL10 ?: return
            val display = egl.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY)
            if (display == EGL10.EGL_NO_DISPLAY) return
            val version = IntArray(2)
            if (!egl.eglInitialize(display, version)) return

            val config = chooseEglConfig(egl, display) ?: run {
                egl.eglTerminate(display)
                return
            }

            val contextAttribs = intArrayOf(EGL_CONTEXT_CLIENT_VERSION, 2, EGL10.EGL_NONE)
            val eglContext = egl.eglCreateContext(display, config, EGL10.EGL_NO_CONTEXT, contextAttribs)
            if (eglContext == null || eglContext == EGL10.EGL_NO_CONTEXT) {
                egl.eglTerminate(display)
                return
            }

            val eglSurface = egl.eglCreateWindowSurface(display, config, surfaceTexture, null)
            if (eglSurface == null || eglSurface == EGL10.EGL_NO_SURFACE) {
                egl.eglDestroyContext(display, eglContext)
                egl.eglTerminate(display)
                return
            }

            if (!egl.eglMakeCurrent(display, eglSurface, eglSurface, eglContext)) {
                egl.eglDestroySurface(display, eglSurface)
                egl.eglDestroyContext(display, eglContext)
                egl.eglTerminate(display)
                return
            }

            try {
                renderer.onSurfaceCreated()
                var lastFrameNs = SystemClock.elapsedRealtimeNanos()

                while (true) {
                    var resizeW = 0
                    var resizeH = 0
                    var doResize = false

                    synchronized(lock) {
                        while (running && paused) {
                            try {
                                lock.wait()
                            } catch (_: InterruptedException) {
                            }
                            lastFrameNs = SystemClock.elapsedRealtimeNanos()
                        }
                        if (!running) return
                        if (sizeChanged) {
                            resizeW = pendingWidth
                            resizeH = pendingHeight
                            doResize = true
                            sizeChanged = false
                        }
                    }

                    if (doResize) {
                        renderer.onSurfaceChanged(resizeW, resizeH)
                    }

                    val nowNs = SystemClock.elapsedRealtimeNanos()
                    val dt = ((nowNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                    lastFrameNs = nowNs

                    val activelyDancing = audioDriver.stepChoreography(dt, isPlaying, choreography)
                    renderer.renderFrame(
                        character = character,
                        state = choreography,
                        accentR = accentR,
                        accentG = accentG,
                        accentB = accentB,
                        secR = secR,
                        secG = secG,
                        secB = secB
                    )
                    egl.eglSwapBuffers(display, eglSurface)

                    val targetFrameMs = if (activelyDancing) 16L else 55L
                    val elapsedMs = (SystemClock.elapsedRealtimeNanos() - nowNs) / 1_000_000L
                    val sleepMs = (targetFrameMs - elapsedMs).coerceAtLeast(2L)
                    synchronized(lock) {
                        if (running && !paused) {
                            try {
                                lock.wait(sleepMs)
                            } catch (_: InterruptedException) {
                            }
                        }
                    }
                }
            } finally {
                renderer.release()
                egl.eglMakeCurrent(display, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT)
                egl.eglDestroySurface(display, eglSurface)
                egl.eglDestroyContext(display, eglContext)
                egl.eglTerminate(display)
            }
        }

        private fun chooseEglConfig(egl: EGL10, display: EGLDisplay): EGLConfig? {
            val preferred = intArrayOf(
                EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_ALPHA_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 24,
                EGL10.EGL_NONE
            )
            val depth16 = intArrayOf(
                EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_ALPHA_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 16,
                EGL10.EGL_NONE
            )
            val fallback = intArrayOf(
                EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                EGL10.EGL_RED_SIZE, 5,
                EGL10.EGL_GREEN_SIZE, 6,
                EGL10.EGL_BLUE_SIZE, 5,
                EGL10.EGL_ALPHA_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 16,
                EGL10.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfig = IntArray(1)
            if (egl.eglChooseConfig(display, preferred, configs, 1, numConfig) && numConfig[0] > 0) {
                return configs[0]
            }
            if (egl.eglChooseConfig(display, depth16, configs, 1, numConfig) && numConfig[0] > 0) {
                return configs[0]
            }
            if (egl.eglChooseConfig(display, fallback, configs, 1, numConfig) && numConfig[0] > 0) {
                return configs[0]
            }
            return null
        }
    }

    companion object {
        private const val EGL_CONTEXT_CLIENT_VERSION = 0x3098
        private const val EGL_OPENGL_ES2_BIT = 4
    }
}

/**
 * Clean, full-bleed transparent BeatBuddy 3D dancing stage.
 *
 * - Renders ONLY the large, solid, smoothly dancing 3D character with zero card/box backdrop
 *   and zero game HUD clutter.
 * - Automatically performs varied full-body dance steps & audio-reactive arm moves while playing.
 * - Tap character for a playful spin/wave/jump reaction; swipe horizontally to switch Dog/Cat/Robot.
 * - Strict battery optimization: immediately halts GL rendering & audio capture when backgrounded.
 */
@Composable
fun BeatBuddyStageCard(
    character: BeatBuddyCharacter,
    isPlaying: Boolean,
    audioSessionId: Int,
    visualizerFrameFlow: StateFlow<VisualizerFrame>,
    artworkUri: String?,
    onSelectCharacter: (BeatBuddyCharacter) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val charTheme = remember(character) { character.theme() }

    val audioDriver = remember(context) { BeatBuddyAudioDriver(context.applicationContext) }
    var glViewRef by remember { mutableStateOf<BeatBuddyGLTextureView?>(null) }
    var screenResumed by remember { mutableStateOf(true) }
    var reactionIndex by remember { mutableIntStateOf(0) }

    var palette by remember(character) {
        mutableStateOf(
            BeatBuddyPalette(
                accentColor = charTheme.primaryAccent,
                secondaryGlow = charTheme.secondaryAccent
            )
        )
    }

    LaunchedEffect(character, artworkUri) {
        val artPalette = extractAlbumArtPalette(
            context = context,
            artworkUri = artworkUri,
            fallbackAccent = charTheme.primaryAccent
        )
        palette = BeatBuddyPalette(
            accentColor = charTheme.primaryAccent,
            secondaryGlow = Color(
                red = charTheme.secondaryAccent.red * 0.72f + artPalette.secondaryGlow.red * 0.28f,
                green = charTheme.secondaryAccent.green * 0.72f + artPalette.secondaryGlow.green * 0.28f,
                blue = charTheme.secondaryAccent.blue * 0.72f + artPalette.secondaryGlow.blue * 0.28f
            )
        )
    }

    // Collect live audio frame ONLY while foregrounded AND playing
    LaunchedEffect(visualizerFrameFlow, isPlaying, screenResumed) {
        if (isPlaying && screenResumed) {
            visualizerFrameFlow.collect { frame ->
                audioDriver.updateVisualizerFrame(frame)
            }
        }
    }

    // Strict hardware Visualizer gate: active ONLY while app is foregrounded AND playing
    LaunchedEffect(screenResumed, isPlaying, audioSessionId) {
        audioDriver.setSessionState(
            shouldCapture = screenResumed && isPlaying,
            audioSessionId = audioSessionId
        )
    }

    LaunchedEffect(palette, glViewRef) {
        glViewRef?.updatePalette(palette)
    }
    LaunchedEffect(isPlaying, character, glViewRef) {
        glViewRef?.updatePlayback(isPlaying, character)
    }

    DisposableEffect(lifecycleOwner, audioDriver) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    screenResumed = true
                    glViewRef?.setLifecyclePaused(false)
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    screenResumed = false
                    glViewRef?.setLifecyclePaused(true)
                    audioDriver.release()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glViewRef?.stopAndRelease()
            glViewRef = null
            audioDriver.release()
        }
    }

    var dragAccumX by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .pointerInput(character) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAccumX = 0f },
                    onDragCancel = { dragAccumX = 0f },
                    onDragEnd = {
                        if (dragAccumX < -72f) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectCharacter(character.next())
                        } else if (dragAccumX > 72f) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectCharacter(character.previous())
                        }
                        dragAccumX = 0f
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragAccumX += dragAmount
                    }
                )
            }
            .pointerInput(character) {
                detectTapGestures(
                    onTap = {
                        val reactions = listOf(
                            BeatBuddyReaction.SPIN,
                            BeatBuddyReaction.JUMP,
                            BeatBuddyReaction.WAVE
                        )
                        audioDriver.triggerReaction(reactions[reactionIndex % reactions.size])
                        reactionIndex++
                        glViewRef?.wakeForReaction()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                )
            }
            .testTag("beat_buddy_stage_card")
    ) {
        AndroidView(
            factory = { ctx ->
                BeatBuddyGLTextureView(ctx, audioDriver).apply {
                    updatePalette(palette)
                    updatePlayback(isPlaying, character)
                    setLifecyclePaused(!screenResumed)
                    glViewRef = this
                }
            },
            update = { view ->
                glViewRef = view
                view.updatePalette(palette)
                view.updatePlayback(isPlaying, character)
                view.setLifecyclePaused(!screenResumed)
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}
