package com.kclab.kcplayer.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.kclab.kcplayer.ui.theme.AppIcons

/**
 * Unified Phosphor Icons (Regular + Fill) for player controls.
 */
object IosIcons {
    val Play: ImageVector @Composable get() = AppIcons.PlayFill
    val PlayRegular: ImageVector @Composable get() = AppIcons.PlayArrow
    val Pause: ImageVector @Composable get() = AppIcons.PauseFill
    val PauseRegular: ImageVector @Composable get() = AppIcons.Pause
    val BackwardSkip: ImageVector @Composable get() = AppIcons.SkipPrevious
    val ForwardSkip: ImageVector @Composable get() = AppIcons.SkipNext
    val Replay10: ImageVector @Composable get() = AppIcons.Replay10
    val Forward10: ImageVector @Composable get() = AppIcons.Forward10
    val Lock: ImageVector @Composable get() = AppIcons.Lock
    val LockFill: ImageVector @Composable get() = AppIcons.LockFill
    val Unlock: ImageVector @Composable get() = AppIcons.LockOpen
    val Queue: ImageVector @Composable get() = AppIcons.QueueVideo
    val MoreHoriz: ImageVector @Composable get() = AppIcons.MoreHoriz
    val AspectRatio: ImageVector @Composable get() = AppIcons.AspectRatio
    val AspectRatioFill: ImageVector @Composable get() = AppIcons.AspectRatioFill
    val Rotate: ImageVector @Composable get() = AppIcons.ScreenRotation
    val Subtitles: ImageVector @Composable get() = AppIcons.Subtitles
    val SubtitlesFill: ImageVector @Composable get() = AppIcons.SubtitlesFill
    val AudioTrack: ImageVector @Composable get() = AppIcons.Audiotrack
    val Speed: ImageVector @Composable get() = AppIcons.Speed
    val SpeedFill: ImageVector @Composable get() = AppIcons.SpeedFill
    val Pip: ImageVector @Composable get() = AppIcons.Pip
    val PipFill: ImageVector @Composable get() = AppIcons.PipFill
    val Enhancer: ImageVector @Composable get() = AppIcons.VideoEnhancer
    val Headphones: ImageVector @Composable get() = AppIcons.Headphones
    val FrameBack: ImageVector @Composable get() = AppIcons.FastRewind
    val FrameForward: ImageVector @Composable get() = AppIcons.FastForward
    val LoopAB: ImageVector @Composable get() = AppIcons.AllInclusive
    val Equalizer: ImageVector @Composable get() = AppIcons.Equalizer
}
