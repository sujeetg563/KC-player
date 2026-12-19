package com.kclab.kcplayer.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.HomeSection
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.ui.components.VideoThumbnail
import com.kclab.kcplayer.ui.components.formatTime
import com.kclab.kcplayer.ui.tabs.ToolsTabViewModel
import com.kclab.kcplayer.ui.tabs.rememberTabLazyGridState
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCStrings
import com.kclab.kcplayer.ui.theme.KCTheme

@Composable
internal fun ToolsTabSection(
    videos: List<MediaItem>,
    audios: List<MediaItem>,
    continueWatchingVideos: List<MediaItem>,
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    isRearranging: Boolean = false,
    onRearrangingChange: (Boolean) -> Unit = {},
    searchQuery: String = "",
    toolsTabViewModel: ToolsTabViewModel? = null,
    modifier: Modifier = Modifier
) {
    val toolsGridState = toolsTabViewModel?.let { vm ->
        rememberTabLazyGridState(
            key = "tools_grid",
            itemCount = 24,
            getSaved = { vm.getScrollPosition(it) },
            onSave = { k, i, o -> vm.saveScrollPosition(k, i, o) }
        )
    }
    com.kclab.kcplayer.ui.components.KCToolsGridSection(
        videos = videos,
        audios = audios,
        viewModel = viewModel,
        uiState = uiState,
        isRearranging = isRearranging,
        onRearrangingChange = onRearrangingChange,
        searchQueryOverride = searchQuery,
        gridState = toolsGridState,
        modifier = modifier
    )
}

@Composable
internal fun StoriesRow(
    stories: List<MediaItem>,
    seenStoryIds: Set<String>,
    onStoryClick: (MediaItem, Int) -> Unit,
    onHorizontalTouchActive: (Boolean) -> Unit = {}
) {
    val kcColors = KCTheme.colors
    val currentOnHorizontalTouchActive by androidx.compose.runtime.rememberUpdatedState(onHorizontalTouchActive)
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { currentOnHorizontalTouchActive(false) }
    }
    // Consume ALL leftover horizontal scroll/fling deltas on a parent wrapper Box around LazyRow
    // so swiping Shorts circles left/right never shifts the video list or tab pager even 1px.
    val isolateHorizontalScroll = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource
            ): androidx.compose.ui.geometry.Offset = androidx.compose.ui.geometry.Offset(available.x, 0f)

            override suspend fun onPostFling(
                consumed: androidx.compose.ui.unit.Velocity,
                available: androidx.compose.ui.unit.Velocity
            ): androidx.compose.ui.unit.Velocity = androidx.compose.ui.unit.Velocity(available.x, 0f)
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial
                    )
                    currentOnHorizontalTouchActive(true)
                    try {
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                        } while (event.changes.any { it.pressed })
                    } finally {
                        currentOnHorizontalTouchActive(false)
                    }
                }
            }
            .nestedScroll(isolateHorizontalScroll)
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
        items(stories.size, key = { idx -> stories[idx].uri.ifBlank { "story_${stories[idx].id}" } }) { index ->
            val story = stories[index]
            val isSeen = seenStoryIds.contains(story.id)

            Column(
                modifier = Modifier
                    .width(72.dp)
                    .clickable { onStoryClick(story, index) }
                    .testTag("story_avatar_${story.id}"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val ringBrush = if (!isSeen) {
                    Brush.linearGradient(
                        listOf(kcColors.accent, kcColors.accent.copy(alpha = 0.72f))
                    )
                } else {
                    Brush.linearGradient(
                        listOf(kcColors.border, kcColors.border)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .border(width = 1.5.dp, brush = ringBrush, shape = CircleShape)
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(kcColors.card),
                    contentAlignment = Alignment.Center
                ) {
                    val mediaIdLong = remember(story.id) { story.id.substringAfterLast("_").toLongOrNull() ?: 0L }
                    val parsedUri = remember(story.uri) { Uri.parse(story.uri) }
                    val formattedStoryDuration = remember(story.durationMs) { formatTime(story.durationMs) }
                    VideoThumbnail(
                        uri = parsedUri,
                        mediaId = mediaIdLong,
                        filePath = story.filePath,
                        lastModified = story.dateModified,
                        fileSize = story.sizeBytes,
                        modifier = Modifier.fillMaxSize()
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.76f))
                                )
                            )
                    )

                    Text(
                        text = formattedStoryDuration,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                val shortTitle = if (story.fileName.isNotBlank()) story.fileName else story.title
                Text(
                    text = shortTitle,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.15).sp,
                    color = if (isSeen) kcColors.muted else kcColors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    softWrap = false,
                    modifier = Modifier.width(72.dp)
                )
            }
        }
        }
    }
}

@Composable
internal fun KCLandscapeSideNavRail(
    currentSection: HomeSection,
    onSelectSection: (HomeSection) -> Unit,
    isRightSide: Boolean = false,
    isMusicPlaying: Boolean = false,
    isVideoFolderView: Boolean = false,
    modifier: Modifier = Modifier
) {
    val kcColors = KCTheme.colors
    val strings = KCStrings.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val railBgColor = kcColors.card

    val railShape = RoundedCornerShape(
        topStart = if (isRightSide) 20.dp else 0.dp,
        bottomStart = if (isRightSide) 20.dp else 0.dp,
        topEnd = if (!isRightSide) 20.dp else 0.dp,
        bottomEnd = if (!isRightSide) 20.dp else 0.dp
    )

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(66.dp)
            .clip(railShape)
            .background(railBgColor)
            .border(0.5.dp, kcColors.border, railShape)
            .padding(vertical = 10.dp, horizontal = 5.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val railIconSize = com.kclab.kcplayer.ui.theme.kcResponsiveIconSize()
        HomeSection.bottomTabs.forEach { section ->
            val selected = currentSection == section ||
                (section == HomeSection.VIDEOS && (currentSection == HomeSection.HOME || currentSection == HomeSection.FOLDERS)) ||
                (section == HomeSection.TOOLS && (currentSection == HomeSection.OTHERS || currentSection == HomeSection.MEDIA_TOOLS))
            val icon = when (section) {
                HomeSection.VIDEOS -> if (isVideoFolderView) AppIcons.Folder else AppIcons.VideoTab
                HomeSection.MUSIC -> AppIcons.MusicTab
                HomeSection.TOOLS -> AppIcons.ToolsTab
                HomeSection.SETTINGS -> AppIcons.SettingTab
                else -> AppIcons.VideoTab
            }
            val tabLabel = when (section) {
                HomeSection.VIDEOS -> if (isVideoFolderView) strings.foldersTab else strings.videoTab
                HomeSection.MUSIC -> strings.musicTab
                HomeSection.TOOLS -> strings.toolsTab
                HomeSection.SETTINGS -> strings.settingTab
                else -> section.title
            }
            val iconTint = if (selected) kcColors.kcBrandBlue else kcColors.muted
            val labelColor = if (selected) kcColors.kcBrandBlue else kcColors.muted

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = KCSpacing.MinTouchTarget)
                    .clickable {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        onSelectSection(section)
                    }
                    .padding(vertical = 6.dp, horizontal = 2.dp)
                    .testTag("rail_section_${section.name.lowercase()}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = tabLabel,
                    tint = iconTint,
                    modifier = Modifier.size(railIconSize)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = tabLabel,
                    color = labelColor,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun GestureHelpDialog(
    onDismiss: () -> Unit
) {
    val kcColors = KCTheme.colors
    val gestureList = remember {
        listOf(
            Triple("Swipe Down in Videos / Music", "Pull down from the top of the video or music list to rescan & refresh your device media library.", "↓ Refresh"),
            Triple("Swipe Sub-Tabs Smoothly", "Swipe left or right inside Videos or Music to switch smoothly between sub-tabs, and tap bottom tabs to jump sections.", "↔ Switch Tab"),
            Triple("MiniPlayer: Swipe Down", "Swipe down on the floating MiniPlayer bar to close it and stop audio playback.", "↓ Close"),
            Triple("MiniPlayer: Swipe Left / Right", "Swipe left or right on the MiniPlayer to skip to the Next or Previous song.", "↔ Skip Track"),
            Triple("Video Player: Vertical Swipes", "Swipe up/down on the Left side for Brightness, or on the Right side for Volume.", "↕ Bright / Vol"),
            Triple("Video Player: Horizontal Scrub", "Swipe left/right across the video to finely scrub forward or backward through the timeline.", "↔ Seek"),
            Triple("Video Player: Double-Tap & Hold", "Double-tap left/right to jump ±10s, double-tap center to Play/Pause, or long-press for 2x Speed Boost.", "2× / ±10s"),
            Triple("Video Player: Pinch to Zoom", "Pinch with two fingers on the video viewport to zoom from 50% up to 250%.", "⤢ Zoom")
        )
    }
    var stepIndex by remember { mutableIntStateOf(0) }
    val currentStep = gestureList[stepIndex.coerceIn(0, gestureList.lastIndex)]
    val isLastStep = stepIndex >= gestureList.lastIndex

    com.kclab.kcplayer.ui.components.IosAlertSheet(
        onDismissRequest = onDismiss,
        scrollable = false,
        icon = {
            Icon(
                imageVector = AppIcons.TouchApp,
                contentDescription = null,
                tint = kcColors.accent,
                modifier = Modifier.size(24.dp)
            )
        },
        title = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Step ${stepIndex + 1} of ${gestureList.size}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = kcColors.accent,
                    letterSpacing = 0.6.sp
                )
                Text(
                    text = currentStep.first,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    letterSpacing = (-0.3).sp,
                    color = kcColors.text,
                    textAlign = TextAlign.Center
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = KCShapes.Card,
                    color = kcColors.card2,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(KCShapes.Pill)
                                .background(kcColors.accent)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = currentStep.third,
                                color = kcColors.onAccent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = currentStep.second,
                            color = kcColors.text.copy(alpha = 0.88f),
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Step progress dots
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    gestureList.indices.forEach { idx ->
                        val isActive = idx == stepIndex
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (isActive) 18.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isActive) kcColors.accent
                                    else kcColors.muted.copy(alpha = 0.35f)
                                )
                                .clickable { stepIndex = idx }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isLastStep) {
                        onDismiss()
                    } else {
                        stepIndex += 1
                    }
                },
                shape = KCShapes.Pill,
                colors = ButtonDefaults.buttonColors(containerColor = kcColors.accent, contentColor = kcColors.onAccent),
                modifier = Modifier.testTag("next_gesture_step_button")
            ) {
                Text(
                    text = if (isLastStep) "Finish" else "Next",
                    color = kcColors.onAccent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (stepIndex > 0) {
                    TextButton(
                        onClick = { stepIndex -= 1 },
                        modifier = Modifier.testTag("prev_gesture_step_button")
                    ) {
                        Text("Back", color = kcColors.text, fontWeight = FontWeight.SemiBold)
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("skip_gesture_help_button")
                ) {
                    Text("Skip", color = kcColors.muted, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    )
}

@Composable
fun VideoLockAuthDialog(
    video: MediaItem,
    action: String,
    onDismiss: () -> Unit,
    onAuthenticated: (newPasswordIfConfigured: String?, expiryDurationMs: Long, maxPlays: Int) -> Unit
) {
    val context = LocalContext.current
    val kcColors = KCTheme.colors
    val hasConfiguredPassword = remember(video.id, action) {
        com.kclab.kcplayer.util.VideoLockManager.hasPasswordSet(context)
    }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val keyguardManager = remember(context) {
        context.getSystemService(android.content.Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
    }
    val canUseDeviceCredential = remember(keyguardManager) {
        keyguardManager?.isKeyguardSecure == true
    }

    val biometricLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            onAuthenticated(
                if (!hasConfiguredPassword) "BIOMETRIC_DEFAULT" else null,
                0L,
                0
            )
        } else {
            errorMessage = "Biometric / Screen Lock verification cancelled"
        }
    }

    val dialogTitle = when {
        !hasConfiguredPassword && (action == "LOCK" || action == "MAKE_PRIVATE") -> "Set Security Password"
        action == "LOCK" -> "Lock Video"
        action == "UNLOCK" -> "Unlock Video"
        action == "MAKE_PRIVATE" -> "Move to Private Vault"
        action == "REMOVE_PRIVATE" -> "Restore from Private Vault"
        else -> "Locked Video"
    }

    val dialogSubtitle = when {
        !hasConfiguredPassword && action == "LOCK" ->
            "Set a password (or use Biometric) to lock '${video.title}'. Locked videos stay in your normal video list without a thumbnail and display a password-protected notice in other apps."
        action == "LOCK" ->
            "Authenticate with your password or biometric to encrypt & lock '${video.title}'."
        action == "UNLOCK" ->
            "Enter your password or use biometric to permanently decrypt & unlock '${video.title}'."
        action == "MAKE_PRIVATE" ->
            "Enter your password to AES-256 encrypt '${video.title}' and move it to the Private Vault."
        action == "REMOVE_PRIVATE" ->
            "Enter your password to decrypt '${video.title}' and restore it from the Private Vault."
        else ->
            "Enter your password or use biometric to play '${video.title}'."
    }

    com.kclab.kcplayer.ui.components.IosAlertSheet(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = AppIcons.Lock,
                contentDescription = null,
                tint = kcColors.accent,
                modifier = Modifier.size(24.dp)
            )
        },
        title = {
            Text(
                text = dialogTitle,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                color = kcColors.text,
                letterSpacing = (-0.3).sp
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = dialogSubtitle,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    color = kcColors.muted
                )

                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = {
                        passwordInput = it
                        errorMessage = null
                    },
                    label = {
                        Text(if (!hasConfiguredPassword) "Create Password / PIN" else "Enter Password / PIN")
                    },
                    singleLine = true,
                    visualTransformation = if (showPassword) {
                        androidx.compose.ui.text.input.VisualTransformation.None
                    } else {
                        androidx.compose.ui.text.input.PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = { showPassword = !showPassword },
                            modifier = Modifier.testTag("toggle_password_visibility_button")
                        ) {
                            Icon(
                                imageVector = if (showPassword) AppIcons.VisibilityOff else AppIcons.Visibility,
                                contentDescription = if (showPassword) "Hide Password" else "Show Password",
                                tint = kcColors.muted
                            )
                        }
                    },
                    shape = KCShapes.TextField,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("video_lock_password_input")
                )

                errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        color = kcColors.iosRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (canUseDeviceCredential) {
                    OutlinedButton(
                        onClick = {
                            @Suppress("DEPRECATION")
                            val intent = keyguardManager?.createConfirmDeviceCredentialIntent(
                                "KC Player Security Lock",
                                "Verify Biometric or Device Lock for ${video.title}"
                            )
                            if (intent != null) {
                                runCatching { biometricLauncher.launch(intent) }
                                    .onFailure { errorMessage = "Unable to launch Biometric prompt; please use password." }
                            }
                        },
                        shape = KCShapes.Pill,
                        border = BorderStroke(1.dp, kcColors.accent.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_lock_biometric_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.Fingerprint,
                            contentDescription = null,
                            tint = kcColors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Use Biometric / Screen Lock",
                            color = kcColors.accent,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = passwordInput.trim()
                    if (!hasConfiguredPassword) {
                        if (trimmed.length < 2) {
                            errorMessage = "Please enter at least 2 characters"
                        } else {
                            onAuthenticated(trimmed, 0L, 0)
                        }
                    } else {
                        if (com.kclab.kcplayer.util.VideoLockManager.verifyPassword(context, trimmed)) {
                            onAuthenticated(null, 0L, 0)
                        } else {
                            errorMessage = "Wrong password! Action denied."
                        }
                    }
                },
                shape = KCShapes.Pill,
                colors = ButtonDefaults.buttonColors(containerColor = kcColors.accent, contentColor = kcColors.onAccent),
                modifier = Modifier.testTag("video_lock_confirm_button")
            ) {
                Text(
                    text = when (action) {
                        "LOCK" -> "Lock"
                        "UNLOCK" -> "Unlock"
                        "MAKE_PRIVATE" -> "Encrypt & Hide"
                        "REMOVE_PRIVATE" -> "Decrypt & Restore"
                        else -> "Play"
                    },
                    color = kcColors.onAccent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = kcColors.muted, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
