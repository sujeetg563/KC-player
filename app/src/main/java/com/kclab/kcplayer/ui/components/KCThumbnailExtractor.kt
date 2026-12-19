package com.kclab.kcplayer.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.SurfaceTexture
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import java.io.Closeable
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer

/**
 * Production-grade offscreen LibVLC single-frame thumbnail extractor.
 *
 * Designed for heavy & non-MP4 media (4K 10-bit HEVC, AV1, MKV, AVI, FLV, WMV, TS, VOB, MPG)
 * and ZIP / nested-ZIP streams that Android's Stagefright rejects:
 *
 * 1. Renders via an offscreen EGL14 Pbuffer + `SurfaceTexture` (`GL_TEXTURE_EXTERNAL_OES`) so
 *    LibVLC's Android OpenGL ES2 `android_window` vout works reliably across API 23..36 for BOTH
 *    MediaCodec hardware decoding and FFmpeg software decoding (with an API 29+ GPU-usage
 *    `ImageReader` fallback if EGL initialization is unavailable on a headless device).
 * 2. Tries Hardware decode first (4K 10-bit HEVC/AV1 in ~250ms), then automatically falls back
 *    to multi-threaded FFmpeg software decode (`--avcodec-threads=4`) for exotic codecs.
 * 3. Uses coroutine-cancellable `CompletableDeferred` + `withTimeoutOrNull` so scrolling away
 *    immediately aborts `MediaPlayer` without starving the decode queue.
 * 4. Uses a transient cooldown instead of a permanent init kill-switch.
 */
internal object KCThumbnailExtractor {

    private const val TAG = "KCThumbExtractor"
    private const val FRAME_WIDTH = ThumbnailDecodePool.THUMB_WIDTH
    private const val FRAME_HEIGHT = ThumbnailDecodePool.THUMB_HEIGHT

    private const val LOCAL_HW_TIMEOUT_MS = 3_500L
    private const val LOCAL_SW_TIMEOUT_MS = 6_000L
    private const val HTTP_ZIP_TIMEOUT_MS = 8_000L
    private const val INIT_RETRY_COOLDOWN_MS = 15_000L

    private val vlcThumbSemaphore = Semaphore(1)
    private val initLock = Any()

    @Volatile
    private var sharedLibVlc: LibVLC? = null

    @Volatile
    private var lastInitFailureMs: Long = 0L

    private val glThread by lazy {
        HandlerThread("kc-gl-thumb").apply {
            isDaemon = true
            start()
        }
    }
    private val glHandler by lazy { Handler(glThread.looper) }

    // Reusable EGL14 + GLES2 OES renderer bound exclusively to [glThread]
    private var glRenderer: OffscreenEglRenderer? = null

    private fun ensureLibVlc(context: Context): LibVLC? {
        sharedLibVlc?.let { return it }
        val now = System.currentTimeMillis()
        if (lastInitFailureMs > 0L && now - lastInitFailureMs < INIT_RETRY_COOLDOWN_MS) {
            return null
        }
        synchronized(initLock) {
            sharedLibVlc?.let { return it }
            val currentNow = System.currentTimeMillis()
            if (lastInitFailureMs > 0L && currentNow - lastInitFailureMs < INIT_RETRY_COOLDOWN_MS) {
                return null
            }
            return try {
                val opts = arrayListOf(
                    "--quiet",
                    "--no-audio",
                    "--no-spu",
                    "--no-osd",
                    "--no-video-title-show",
                    "--no-stats",
                    "--no-snapshot-preview",
                    "--no-mkv-preload-local-dir",
                    "--avcodec-fast",
                    "--avcodec-threads=4",
                    "--avcodec-skiploopfilter=4",
                    "--file-caching=250",
                    "--network-caching=600"
                )
                LibVLC(context.applicationContext, opts).also {
                    sharedLibVlc = it
                    lastInitFailureMs = 0L
                }
            } catch (t: Throwable) {
                lastInitFailureMs = System.currentTimeMillis()
                Log.w(TAG, "LibVLC thumbnail engine init failed: ${t.message}")
                null
            }
        }
    }

    suspend fun extractFromFilePath(context: Context, filePath: String): Bitmap? {
        val file = File(filePath)
        if (!file.exists() || !file.isFile || !file.canRead()) return null
        return extractLocal(context) { vlc ->
            Media(vlc, filePath) to null
        }
    }

    suspend fun extractFromContentUri(context: Context, uri: Uri): Bitmap? {
        return extractLocal(context) { vlc ->
            val afd = runCatching { context.contentResolver.openAssetFileDescriptor(uri, "r") }.getOrNull()
            if (afd != null) {
                Media(vlc, afd) to afd
            } else {
                val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
                    ?: return@extractLocal null
                Media(vlc, pfd.fileDescriptor) to pfd
            }
        }
    }

    suspend fun extractFromHttpUrl(context: Context, httpUrl: String): Bitmap? {
        if (httpUrl.isBlank()) return null
        return withContext(Dispatchers.IO) {
            currentCoroutineContext().ensureActive()
            vlcThumbSemaphore.withPermit {
                currentCoroutineContext().ensureActive()
                val vlc = ensureLibVlc(context) ?: return@withPermit null
                // For loopback ZIP streams, start at 0s so DEFLATED & STORED streams decode immediately.
                // Prefer software FFmpeg directly for exotic containers/streams, or HW if fast.
                val swFrame = decodeSingleFrame(
                    vlc = vlc,
                    useHwDecoder = false,
                    startSeconds = 0,
                    timeoutMs = HTTP_ZIP_TIMEOUT_MS
                ) { v -> Media(v, Uri.parse(httpUrl)) to null }
                if (swFrame != null) return@withPermit swFrame

                currentCoroutineContext().ensureActive()
                decodeSingleFrame(
                    vlc = vlc,
                    useHwDecoder = true,
                    startSeconds = 0,
                    timeoutMs = LOCAL_HW_TIMEOUT_MS
                ) { v -> Media(v, Uri.parse(httpUrl)) to null }
            }
        }
    }

    private suspend fun extractLocal(
        context: Context,
        mediaFactory: (LibVLC) -> Pair<Media, Closeable?>?
    ): Bitmap? = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        vlcThumbSemaphore.withPermit {
            currentCoroutineContext().ensureActive()
            val vlc = ensureLibVlc(context) ?: return@withPermit null

            // Pass 1: Hardware decoder at 2s (decodes 4K 10-bit HEVC / AV1 in ~250ms)
            val hwFrame = decodeSingleFrame(
                vlc = vlc,
                useHwDecoder = true,
                startSeconds = 2,
                timeoutMs = LOCAL_HW_TIMEOUT_MS,
                mediaFactory = mediaFactory
            )
            if (hwFrame != null) return@withPermit hwFrame

            currentCoroutineContext().ensureActive()

            // Pass 2: Multi-threaded FFmpeg software decoder at 0s (handles AVI, FLV, WMV, TS, exotic MKV, unseekable files)
            decodeSingleFrame(
                vlc = vlc,
                useHwDecoder = false,
                startSeconds = 0,
                timeoutMs = LOCAL_SW_TIMEOUT_MS,
                mediaFactory = mediaFactory
            )
        }
    }

    private suspend fun decodeSingleFrame(
        vlc: LibVLC,
        useHwDecoder: Boolean,
        startSeconds: Int,
        timeoutMs: Long,
        mediaFactory: (LibVLC) -> Pair<Media, Closeable?>?
    ): Bitmap? {
        var mp: MediaPlayer? = null
        var media: Media? = null
        var descriptor: Closeable? = null
        var glTarget: GlCaptureTarget? = null
        var fallbackReader: ImageReader? = null

        val frameSignal = CompletableDeferred<Unit>()
        val winnerRef = AtomicReference<Bitmap?>(null)
        val fallbackBlackRef = AtomicReference<Bitmap?>(null)
        val finished = AtomicBoolean(false)
        var frameCount = 0

        fun acceptCandidateBitmap(bmp: Bitmap) {
            if (finished.get()) {
                runCatching { bmp.recycle() }
                return
            }
            frameCount++
            val isBlack = ThumbnailDecodePool.isMostlyBlackFrame(bmp)
            if (!isBlack || frameCount >= 5) {
                if (finished.compareAndSet(false, true)) {
                    winnerRef.set(bmp)
                    frameSignal.complete(Unit)
                } else {
                    runCatching { bmp.recycle() }
                }
            } else {
                val prev = fallbackBlackRef.getAndSet(bmp)
                runCatching { prev?.recycle() }
            }
        }

        try {
            currentCoroutineContext().ensureActive()
            val pair = mediaFactory(vlc) ?: return null
            media = pair.first
            descriptor = pair.second

            media.setHWDecoderEnabled(useHwDecoder, false)
            media.addOption(":no-audio")
            media.addOption(":no-spu")
            media.addOption(":no-osd")
            media.addOption(":no-video-title-show")
            media.addOption(":avcodec-fast")
            if (startSeconds > 0) {
                media.addOption(":start-time=$startSeconds")
            }

            // Primary capture surface: Offscreen EGL14 + SurfaceTexture (works with LibVLC android_window/gles2!)
            val surface: Surface = runOnGlThread {
                val renderer = ensureGlRenderer()
                renderer?.createCaptureTarget(FRAME_WIDTH, FRAME_HEIGHT) { captured ->
                    acceptCandidateBitmap(captured)
                }
            }?.also { glTarget = it }?.surface
                ?: createFallbackImageReader(
                    onFrame = { captured -> acceptCandidateBitmap(captured) }
                )?.also { fallbackReader = it }?.surface
                ?: return null

            mp = MediaPlayer(vlc)
            mp.setEventListener { event ->
                when (event.type) {
                    MediaPlayer.Event.EncounteredError,
                    MediaPlayer.Event.EndReached -> {
                        if (finished.compareAndSet(false, true)) {
                            frameSignal.complete(Unit)
                        }
                    }
                }
            }
            mp.vlcVout.setVideoSurface(surface, null)
            mp.vlcVout.setWindowSize(FRAME_WIDTH, FRAME_HEIGHT)
            mp.vlcVout.attachViews()

            mp.media = media
            media.release()
            media = null

            mp.play()

            withTimeoutOrNull(timeoutMs) {
                frameSignal.await()
            }
            finished.set(true)

            val best = winnerRef.getAndSet(null)
            val black = fallbackBlackRef.getAndSet(null)
            return when {
                best != null -> {
                    runCatching { black?.recycle() }
                    ThumbnailDecodePool.scaleDownToThumb(best, FRAME_WIDTH, FRAME_HEIGHT)
                }
                black != null -> {
                    ThumbnailDecodePool.scaleDownToThumb(black, FRAME_WIDTH, FRAME_HEIGHT)
                }
                else -> null
            }
        } catch (ce: CancellationException) {
            finished.set(true)
            runCatching { winnerRef.getAndSet(null)?.recycle() }
            runCatching { fallbackBlackRef.getAndSet(null)?.recycle() }
            throw ce
        } catch (t: Throwable) {
            finished.set(true)
            Log.w(TAG, "Frame decode error (hw=$useHwDecoder, start=${startSeconds}s): ${t.message}")
            runCatching { winnerRef.getAndSet(null)?.recycle() }
            runCatching { fallbackBlackRef.getAndSet(null)?.recycle() }
            return null
        } finally {
            // Always tear down MediaPlayer BEFORE destroying the EGL SurfaceTexture/Surface so
            // LibVLC's native ANativeWindow never renders into a freed surface.
            withContext(NonCancellable) {
                finished.set(true)
                runCatching { mp?.setEventListener(null) }
                runCatching { mp?.stop() }
                runCatching {
                    if (mp?.vlcVout?.areViewsAttached() == true) {
                        mp.vlcVout.detachViews()
                    }
                }
                runCatching { mp?.media = null }
                runCatching { mp?.release() }
                runCatching { media?.release() }
                val targetToRelease = glTarget
                if (targetToRelease != null) {
                    runOnGlThread {
                        runCatching { targetToRelease.release() }
                    }
                }
                runCatching { fallbackReader?.setOnImageAvailableListener(null, null) }
                runCatching { fallbackReader?.close() }
                runCatching { descriptor?.close() }
            }
        }
    }

    private fun <T> runOnGlThread(block: () -> T): T? {
        if (Thread.currentThread() === glThread) {
            return runCatching(block).getOrNull()
        }
        val resultRef = AtomicReference<T?>(null)
        val latch = CountDownLatch(1)
        val posted = glHandler.post {
            try {
                resultRef.set(runCatching(block).getOrNull())
            } finally {
                latch.countDown()
            }
        }
        if (!posted) return null
        latch.await(1_500L, TimeUnit.MILLISECONDS)
        return resultRef.get()
    }

    private fun ensureGlRenderer(): OffscreenEglRenderer? {
        glRenderer?.let { existing ->
            if (existing.makeCurrent()) return existing
            runCatching { existing.release() }
            glRenderer = null
        }
        return runCatching {
            OffscreenEglRenderer(FRAME_WIDTH, FRAME_HEIGHT, glHandler).also {
                glRenderer = it
            }
        }.onFailure { err ->
            Log.w(TAG, "Offscreen EGL14 init failed, using ImageReader fallback: ${err.message}")
        }.getOrNull()
    }

    private fun createFallbackImageReader(onFrame: (Bitmap) -> Unit): ImageReader? {
        return runCatching {
            val reader = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ImageReader.newInstance(
                    FRAME_WIDTH,
                    FRAME_HEIGHT,
                    PixelFormat.RGBA_8888,
                    2,
                    HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_CPU_READ_OFTEN
                )
            } else {
                ImageReader.newInstance(FRAME_WIDTH, FRAME_HEIGHT, PixelFormat.RGBA_8888, 2)
            }
            reader.setOnImageAvailableListener({ ir ->
                val image = runCatching { ir.acquireLatestImage() }.getOrNull()
                    ?: return@setOnImageAvailableListener
                try {
                    val bmp = imageToBitmap(image) ?: return@setOnImageAvailableListener
                    onFrame(bmp)
                } finally {
                    runCatching { image.close() }
                }
            }, glHandler)
            reader
        }.getOrNull()
    }

    private fun imageToBitmap(image: android.media.Image): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer ?: return null
        val width = image.width
        val height = image.height
        if (width <= 0 || height <= 0) return null

        val pixelStride = plane.pixelStride.coerceAtLeast(4)
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * width
        val paddedWidth = width + (rowPadding / pixelStride).coerceAtLeast(0)

        return try {
            buffer.rewind()
            val full = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
            full.copyPixelsFromBuffer(buffer)
            if (paddedWidth == width) {
                full
            } else {
                val cropped = Bitmap.createBitmap(full, 0, 0, width, height)
                if (cropped !== full) full.recycle()
                cropped
            }
        } catch (_: Throwable) {
            null
        }
    }

    private class GlCaptureTarget(
        val textureId: Int,
        val surfaceTexture: SurfaceTexture,
        val surface: Surface,
        val released: AtomicBoolean = AtomicBoolean(false)
    ) {
        fun release() {
            if (!released.compareAndSet(false, true)) return
            runCatching { surfaceTexture.setOnFrameAvailableListener(null) }
            runCatching { surface.release() }
            runCatching { surfaceTexture.release() }
            if (textureId != 0) {
                runCatching {
                    val ids = intArrayOf(textureId)
                    GLES20.glDeleteTextures(1, ids, 0)
                }
            }
        }
    }

    /**
     * Minimal offscreen EGL14 Pbuffer + GLES2 external OES texture renderer.
     * Draws each video frame from `SurfaceTexture` into a 320x180 RGBA Pbuffer (with Y pre-flipped
     * so `glReadPixels` copies directly into a right-side-up `Bitmap` with zero CPU row flips).
     */
    private class OffscreenEglRenderer(
        private val width: Int,
        private val height: Int,
        private val handler: Handler
    ) {
        private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        private var programId: Int = 0
        private var aPositionLoc: Int = -1
        private var aTexCoordLoc: Int = -1
        private var uStMatrixLoc: Int = -1

        private val stMatrix = FloatArray(16)
        private val pixelBuf: ByteBuffer =
            ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())

        // Vertex (x, y) + pre-Y-flipped OpenGL TexCoord (u, v) so glReadPixels starts from the video top
        private val vertexBuffer: FloatBuffer = ByteBuffer
            .allocateDirect(QUAD_VERTICES.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(QUAD_VERTICES)
                position(0)
            }

        init {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            check(eglDisplay != EGL14.EGL_NO_DISPLAY) { "Unable to get EGL14 display" }
            val version = IntArray(2)
            check(EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) { "Unable to init EGL14" }

            val configAttribs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            check(
                EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0) &&
                    numConfigs[0] > 0 && configs[0] != null
            ) { "Unable to choose EGL14 Pbuffer config" }

            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            check(eglContext != EGL14.EGL_NO_CONTEXT) { "Unable to create EGL14 context" }

            val pbufferAttribs = intArrayOf(
                EGL14.EGL_WIDTH, width,
                EGL14.EGL_HEIGHT, height,
                EGL14.EGL_NONE
            )
            eglSurface = EGL14.eglCreatePbufferSurface(eglDisplay, configs[0], pbufferAttribs, 0)
            check(eglSurface != EGL14.EGL_NO_SURFACE) { "Unable to create EGL14 Pbuffer surface" }
            check(makeCurrent()) { "Unable to make EGL14 context current" }

            programId = buildProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            check(programId != 0) { "Unable to link GLES2 OES shader program" }
            aPositionLoc = GLES20.glGetAttribLocation(programId, "aPosition")
            aTexCoordLoc = GLES20.glGetAttribLocation(programId, "aTexCoord")
            uStMatrixLoc = GLES20.glGetUniformLocation(programId, "uSTMatrix")
        }

        fun makeCurrent(): Boolean {
            if (eglDisplay == EGL14.EGL_NO_DISPLAY ||
                eglSurface == EGL14.EGL_NO_SURFACE ||
                eglContext == EGL14.EGL_NO_CONTEXT
            ) {
                return false
            }
            return EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
        }

        fun createCaptureTarget(
            reqWidth: Int,
            reqHeight: Int,
            onFrame: (Bitmap) -> Unit
        ): GlCaptureTarget? {
            if (!makeCurrent()) return null
            val texIds = IntArray(1)
            GLES20.glGenTextures(1, texIds, 0)
            val texId = texIds[0]
            if (texId == 0) return null

            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texId)
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_MIN_FILTER,
                GLES20.GL_LINEAR
            )
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_MAG_FILTER,
                GLES20.GL_LINEAR
            )
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_WRAP_S,
                GLES20.GL_CLAMP_TO_EDGE
            )
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_WRAP_T,
                GLES20.GL_CLAMP_TO_EDGE
            )

            val st = SurfaceTexture(texId).apply {
                setDefaultBufferSize(reqWidth, reqHeight)
            }
            val surface = Surface(st)
            val target = GlCaptureTarget(texId, st, surface)

            st.setOnFrameAvailableListener({
                if (target.released.get()) return@setOnFrameAvailableListener
                val bmp = renderAndReadFrame(target)
                if (bmp != null) {
                    onFrame(bmp)
                }
            }, handler)

            return target
        }

        private fun renderAndReadFrame(target: GlCaptureTarget): Bitmap? {
            if (target.released.get() || !makeCurrent()) return null
            return try {
                target.surfaceTexture.updateTexImage()
                target.surfaceTexture.getTransformMatrix(stMatrix)

                GLES20.glViewport(0, 0, width, height)
                GLES20.glClearColor(0f, 0f, 0f, 1f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

                GLES20.glUseProgram(programId)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, target.textureId)
                GLES20.glUniformMatrix4fv(uStMatrixLoc, 1, false, stMatrix, 0)

                vertexBuffer.position(0)
                GLES20.glEnableVertexAttribArray(aPositionLoc)
                GLES20.glVertexAttribPointer(aPositionLoc, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)

                vertexBuffer.position(2)
                GLES20.glEnableVertexAttribArray(aTexCoordLoc)
                GLES20.glVertexAttribPointer(aTexCoordLoc, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)

                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

                GLES20.glDisableVertexAttribArray(aPositionLoc)
                GLES20.glDisableVertexAttribArray(aTexCoordLoc)
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0)

                pixelBuf.rewind()
                GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixelBuf)
                pixelBuf.rewind()

                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                    copyPixelsFromBuffer(pixelBuf)
                }
            } catch (_: Throwable) {
                null
            }
        }

        fun release() {
            if (programId != 0) {
                runCatching { GLES20.glDeleteProgram(programId) }
                programId = 0
            }
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                runCatching {
                    EGL14.eglMakeCurrent(
                        eglDisplay,
                        EGL14.EGL_NO_SURFACE,
                        EGL14.EGL_NO_SURFACE,
                        EGL14.EGL_NO_CONTEXT
                    )
                }
                if (eglSurface != EGL14.EGL_NO_SURFACE) {
                    runCatching { EGL14.eglDestroySurface(eglDisplay, eglSurface) }
                }
                if (eglContext != EGL14.EGL_NO_CONTEXT) {
                    runCatching { EGL14.eglDestroyContext(eglDisplay, eglContext) }
                }
                runCatching { EGL14.eglTerminate(eglDisplay) }
            }
            eglSurface = EGL14.EGL_NO_SURFACE
            eglContext = EGL14.EGL_NO_CONTEXT
            eglDisplay = EGL14.EGL_NO_DISPLAY
        }

        private fun buildProgram(vertexSrc: String, fragmentSrc: String): Int {
            val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
            if (vs == 0) return 0
            val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
            if (fs == 0) {
                GLES20.glDeleteShader(vs)
                return 0
            }
            val prog = GLES20.glCreateProgram()
            GLES20.glAttachShader(prog, vs)
            GLES20.glAttachShader(prog, fs)
            GLES20.glLinkProgram(prog)
            GLES20.glDeleteShader(vs)
            GLES20.glDeleteShader(fs)

            val linkStatus = IntArray(1)
            GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
            if (linkStatus[0] != GLES20.GL_TRUE) {
                GLES20.glDeleteProgram(prog)
                return 0
            }
            return prog
        }

        private fun compileShader(type: Int, src: String): Int {
            val shader = GLES20.glCreateShader(type)
            if (shader == 0) return 0
            GLES20.glShaderSource(shader, src)
            GLES20.glCompileShader(shader)
            val compiled = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
            if (compiled[0] == 0) {
                GLES20.glDeleteShader(shader)
                return 0
            }
            return shader
        }

        companion object {
            // (x, y, u, v) — v is pre-flipped so FBO row 0 (bottom) holds video top, matching Bitmap top row on glReadPixels
            private val QUAD_VERTICES = floatArrayOf(
                -1f, -1f, 0f, 1f,
                 1f, -1f, 1f, 1f,
                -1f,  1f, 0f, 0f,
                 1f,  1f, 1f, 0f
            )

            private const val VERTEX_SHADER = """
                uniform mat4 uSTMatrix;
                attribute vec4 aPosition;
                attribute vec4 aTexCoord;
                varying vec2 vTexCoord;
                void main() {
                    gl_Position = aPosition;
                    vTexCoord = (uSTMatrix * aTexCoord).xy;
                }
            """

            private const val FRAGMENT_SHADER = """
                #extension GL_OES_EGL_image_external : require
                precision mediump float;
                varying vec2 vTexCoord;
                uniform samplerExternalOES sTexture;
                void main() {
                    gl_FragColor = texture2D(sTexture, vTexCoord);
                }
            """
        }
    }
}
