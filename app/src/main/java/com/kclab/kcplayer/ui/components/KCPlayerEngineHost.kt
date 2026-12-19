package com.kclab.kcplayer.ui.components

import android.graphics.Bitmap
import android.os.Build
import android.view.Gravity
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.kclab.kcplayer.data.model.ActivePlaybackEngine
import com.kclab.kcplayer.data.model.AspectRatioMode
import com.kclab.kcplayer.data.model.VideoEnhancerConfig
import com.kclab.kcplayer.player.KCPlaybackManager
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.videolan.libvlc.util.VLCVideoLayout
import kotlin.math.roundToInt

/**
 * Unified LibVLC Surface Host for KC Player.
 *
 * Binds a single `VLCVideoLayout` (TextureView-backed) to `KCPlaybackManager` with support for
 * aspect ratios, zoom/pan/rotation/mirror, RenderEffect color enhancement, PiP, and VR SBS mode.
 */
@Composable
fun KCPlayerEngineHost(
    playbackManager: KCPlaybackManager,
    activeEngine: ActivePlaybackEngine,
    aspectRatioMode: AspectRatioMode,
    enhancer: VideoEnhancerConfig = VideoEnhancerConfig(),
    isPlaying: Boolean = true,
    keepScreenOnEnabled: Boolean = true,
    isPipMode: Boolean = false,
    isVrMode: Boolean = false,
    vrPanX: Float = 0f,
    vrPanY: Float = 0f,
    onVrPanDelta: (Float, Float) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val horizontalFlipSign = if (enhancer.isMirrored && !isPipMode) -1f else 1f
    val effectiveScaleX = if (isPipMode) 1f else enhancer.zoomScale * enhancer.scaleXFactor * horizontalFlipSign
    val effectiveScaleY = if (isPipMode) 1f else enhancer.zoomScale * enhancer.scaleYFactor
    val panX = if (isPipMode) 0f else enhancer.panOffsetX
    val panY = if (isPipMode) 0f else enhancer.panOffsetY
    val rotationDeg = if (isPipMode) 0f else enhancer.rotationDegrees.toFloat()
    val alphaFactor = if (isPipMode) 1f else (1f + enhancer.brightness * 0.2f).coerceIn(0.65f, 1f)
    // Keep a single unified TextureView consistently attached so Pinch-Zoom, Pan, Resize, Mirror, Rotate,
    // PiP, and VR transforms stay smoothly centered without tearing down surfaces mid-gesture.
    val needsTextureView = true
    var activeTextureView by remember { mutableStateOf<TextureView?>(null) }
    var vrFrameBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(isVrMode, activeTextureView) {
        if (!isVrMode || isPipMode) {
            vrFrameBitmap = null
            return@LaunchedEffect
        }
        while (true) {
            withFrameNanos { }
            val tv = activeTextureView ?: playbackManager.findAttachedTextureView()
            if (tv != null && tv.isAvailable && tv.width > 0 && tv.height > 0) {
                activeTextureView = tv
                val targetW = (tv.width / 2).coerceIn(320, 960)
                val targetH = (tv.height / 2).coerceIn(180, 540)
                val bmp = runCatching { tv.getBitmap(targetW, targetH) }.getOrNull()
                if (bmp != null) {
                    vrFrameBitmap = bmp
                }
            }
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .clipToBounds(),
        contentAlignment = Alignment.Center
    ) {
        key(isPipMode) {
            KCEngineSurfaceView(
                playbackManager = playbackManager,
                activeEngine = activeEngine,
                aspectRatioMode = aspectRatioMode,
                enhancer = enhancer,
                isPlaying = isPlaying,
                keepScreenOnEnabled = keepScreenOnEnabled,
                isPipMode = isPipMode,
                effectiveScaleX = effectiveScaleX,
                effectiveScaleY = effectiveScaleY,
                panX = panX,
                panY = panY,
                rotationDeg = rotationDeg,
                alphaFactor = alphaFactor,
                useTextureView = needsTextureView,
                onTextureViewReady = { tv -> activeTextureView = tv }
            )
        }

        if (isVrMode && !isPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onVrPanDelta(dragAmount.x, dragAmount.y)
                        }
                    }
                    .testTag("vr_sbs_viewport")
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(2) { eyeIdx ->
                        val eyeConvergencePx = if (eyeIdx == 0) -14 else 14
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(36.dp))
                                .border(2.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(36.dp))
                                .background(Color.Black)
                        ) {
                            val bmp = vrFrameBitmap
                            if (bmp != null && !bmp.isRecycled) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val img = bmp.asImageBitmap()
                                    val panOffsetX = (vrPanX * 0.45f).roundToInt() + eyeConvergencePx
                                    val panOffsetY = (vrPanY * 0.35f).coerceIn(-size.height * 0.3f, size.height * 0.3f).roundToInt()
                                    val drawW = (size.width * 1.18f).roundToInt()
                                    val drawH = (size.height * 1.18f).roundToInt()
                                    val baseX = ((size.width - drawW) / 2f).roundToInt() + panOffsetX
                                    val baseY = ((size.height - drawH) / 2f).roundToInt() + panOffsetY
                                    drawImage(
                                        image = img,
                                        dstOffset = IntOffset(baseX, baseY),
                                        dstSize = IntSize(drawW, drawH)
                                    )
                                }
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(2.dp)
                        .fillMaxHeight(0.86f)
                        .background(Color.White.copy(alpha = 0.38f))
                )
            }
        }
    }
}

@Composable
private fun KCEngineSurfaceView(
    playbackManager: KCPlaybackManager,
    activeEngine: ActivePlaybackEngine,
    aspectRatioMode: AspectRatioMode,
    enhancer: VideoEnhancerConfig,
    isPlaying: Boolean,
    keepScreenOnEnabled: Boolean,
    isPipMode: Boolean,
    effectiveScaleX: Float,
    effectiveScaleY: Float,
    panX: Float,
    panY: Float,
    rotationDeg: Float,
    alphaFactor: Float,
    useTextureView: Boolean,
    onTextureViewReady: (TextureView?) -> Unit = {}
) {
    val playbackRevision by remember(playbackManager) {
        playbackManager.playbackState.map { it.playerRevision }.distinctUntilChanged()
    }.collectAsState(initial = playbackManager.playerRevision)
    var lastAppliedAspect by remember { mutableStateOf<AspectRatioMode?>(null) }
    var lastAttachedRevision by remember { mutableStateOf(-1) }
    var lastAttachedEngine by remember { mutableStateOf<ActivePlaybackEngine?>(null) }
    var lastAttachedUseTexture by remember { mutableStateOf<Boolean?>(null) }
    var lastReportedTextureView by remember { mutableStateOf<TextureView?>(null) }

    val effectiveAspectMode = if (isPipMode) AspectRatioMode.FIT else aspectRatioMode
    val shouldKeepScreenOn = isPlaying && keepScreenOnEnabled

    AndroidView(
        factory = { ctx ->
            VLCVideoLayout(ctx).apply {
                keepScreenOn = shouldKeepScreenOn
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER
                )
                addOnLayoutChangeListener { v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                    val w = right - left
                    val h = bottom - top
                    val oldW = oldRight - oldLeft
                    val oldH = oldBottom - oldTop
                    if (w > 0 && h > 0) {
                        v.pivotX = w / 2f
                        v.pivotY = h / 2f
                        if (w != oldW || h != oldH) {
                            playbackManager.syncVideoViewportLayout()
                        }
                    }
                }
                scaleX = effectiveScaleX
                scaleY = effectiveScaleY
                translationX = panX
                translationY = panY
                rotation = rotationDeg
                alpha = alphaFactor
                playbackManager.attachVideoLayout(this, useTextureView = useTextureView)
                playbackManager.setAspectRatio(effectiveAspectMode)
                lastAppliedAspect = effectiveAspectMode
                lastAttachedRevision = playbackRevision
                lastAttachedEngine = activeEngine
                lastAttachedUseTexture = useTextureView
                val tv = playbackManager.findAttachedTextureView()
                lastReportedTextureView = tv
                onTextureViewReady(tv)
            }
        },
        update = { vlcLayout ->
            if (vlcLayout.keepScreenOn != shouldKeepScreenOn) {
                vlcLayout.keepScreenOn = shouldKeepScreenOn
            }
            if (lastAttachedRevision != playbackRevision ||
                lastAttachedEngine != activeEngine ||
                lastAttachedUseTexture != useTextureView
            ) {
                playbackManager.attachVideoLayout(vlcLayout, useTextureView = useTextureView)
                lastAttachedRevision = playbackRevision
                lastAttachedEngine = activeEngine
                lastAttachedUseTexture = useTextureView
            }
            if (lastAppliedAspect != effectiveAspectMode) {
                playbackManager.setAspectRatio(effectiveAspectMode)
                lastAppliedAspect = effectiveAspectMode
            }
            if (vlcLayout.width > 0 && vlcLayout.height > 0) {
                val cx = vlcLayout.width / 2f
                val cy = vlcLayout.height / 2f
                if (vlcLayout.pivotX != cx) vlcLayout.pivotX = cx
                if (vlcLayout.pivotY != cy) vlcLayout.pivotY = cy
            }
            if (vlcLayout.scaleX != effectiveScaleX) vlcLayout.scaleX = effectiveScaleX
            if (vlcLayout.scaleY != effectiveScaleY) vlcLayout.scaleY = effectiveScaleY
            if (vlcLayout.translationX != panX) vlcLayout.translationX = panX
            if (vlcLayout.translationY != panY) vlcLayout.translationY = panY
            if (vlcLayout.rotation != rotationDeg) vlcLayout.rotation = rotationDeg
            if (vlcLayout.alpha != alphaFactor) vlcLayout.alpha = alphaFactor
            val tv = playbackManager.findAttachedTextureView()
            if (tv !== lastReportedTextureView) {
                lastReportedTextureView = tv
                onTextureViewReady(tv)
            }
        },
        onRelease = { vlcLayout ->
            playbackManager.detachVideoLayout(vlcLayout)
        },
        modifier = Modifier.fillMaxSize()
    )
}
