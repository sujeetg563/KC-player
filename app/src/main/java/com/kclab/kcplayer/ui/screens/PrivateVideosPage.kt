package com.kclab.kcplayer.ui.screens

import android.app.KeyguardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.VideoViewMode
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.ui.components.FolderBrandIcon
import com.kclab.kcplayer.ui.components.formatTime
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.ui.theme.kcTopWashBackground

@Composable
fun PrivateVideosPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    hiddenVideos: List<MediaItem>,
    allVideos: List<MediaItem>,
    onBack: () -> Unit
) {
    val themeColors = KCTheme.colors
    val context = LocalContext.current
    var viewMode by remember { mutableStateOf(uiState.videoViewMode) }
    var gridColumns by remember { mutableIntStateOf(uiState.videoGridColumns) }
    var sortOption by remember { mutableStateOf(uiState.videoSortOption) }
    var isAddMode by remember { mutableStateOf(false) }
    var selectedToHideIds by remember { mutableStateOf(setOf<String>()) }
    var showPinSetupDialog by remember { mutableStateOf(false) }

    BackHandler {
        if (uiState.isPrivateVaultUnlocked && isAddMode) {
            selectedToHideIds = emptySet()
            isAddMode = false
        } else {
            viewModel.lockPrivateVault()
            onBack()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            viewModel.lockPrivateVault()
        }
    }

    var pinInput by remember { mutableStateOf("") }
    var confirmPinInput by remember { mutableStateOf("") }
    var showPinPassword by remember { mutableStateOf(false) }
    var pinError by remember { mutableStateOf<String?>(null) }

    val deviceCredentialLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            viewModel.unlockPrivateVault()
        }
    }

    fun triggerBiometricOrDeviceAuth() {
        try {
            val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            if (keyguardManager != null && keyguardManager.isKeyguardSecure) {
                @Suppress("DEPRECATION")
                val intent = keyguardManager.createConfirmDeviceCredentialIntent(
                    "Unlock Private Videos Vault",
                    "Verify your fingerprint, face, or device PIN to access Private Videos"
                )
                if (intent != null) {
                    deviceCredentialLauncher.launch(intent)
                    return
                }
            }
            pinError = if (uiState.privateVaultPin.isNotBlank()) {
                "Device screen lock is not configured. Enter your Vault PIN to unlock."
            } else {
                "Please set a Vault PIN first"
            }
        } catch (_: Exception) {
            pinError = if (uiState.privateVaultPin.isNotBlank()) {
                "Device authentication unavailable. Enter your Vault PIN to unlock."
            } else {
                "Please set a Vault PIN first"
            }
        }
    }

    val sortedPrivateVideos = remember(hiddenVideos, sortOption) {
        sortMediaItemsList(hiddenVideos, sortOption)
    }
    val sortedAllVideos = remember(allVideos, sortOption) {
        sortMediaItemsList(allVideos, sortOption)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (themeColors.isLight) Color.Transparent else themeColors.bg)
    ) {
        SubPageTopBar(
            title = "Private Vault",
            onBack = {
                viewModel.lockPrivateVault()
                onBack()
            },
            actions = if (uiState.isPrivateVaultUnlocked && uiState.privateVaultPin.isNotBlank()) {
                {
                    IconButton(onClick = { showPinSetupDialog = true }) {
                        Icon(AppIcons.Key, contentDescription = "Change PIN", tint = themeColors.text)
                    }
                    IconButton(
                        onClick = {
                            selectedToHideIds = emptySet()
                            isAddMode = false
                            viewModel.lockPrivateVault()
                        }
                    ) {
                        Icon(AppIcons.Lock, contentDescription = "Lock Vault", tint = themeColors.text)
                    }
                }
            } else {
                null
            }
        )

        // PIN / Password + Biometric Lock Screen Gate
        if (!uiState.isPrivateVaultUnlocked) {
            val isSettingUpPin = uiState.privateVaultPin.isBlank()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = themeColors.card),
                    shape = KCShapes.Card,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(themeColors.card2),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.Lock,
                                contentDescription = null,
                                tint = themeColors.text,
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        Text(
                            text = if (isSettingUpPin) "Set Private Vault PIN / Password" else "Unlock Private Videos Vault",
                            color = themeColors.text,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )

                        Text(
                            text = if (isSettingUpPin) {
                                "Protect your hidden videos with a PIN/Password and AES-256 encryption. Hidden videos are encrypted on disk and hidden from your phone Gallery until decrypted."
                            } else {
                                "Enter your PIN/Password or use Biometric authentication to view private videos."
                            },
                            color = themeColors.muted,
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp
                        )

                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = {
                                pinInput = it
                                pinError = null
                            },
                            label = { Text(if (isSettingUpPin) "Create PIN or Password (min 4 chars)" else "Enter PIN or Password") },
                            visualTransformation = if (showPinPassword) {
                                androidx.compose.ui.text.input.VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { showPinPassword = !showPinPassword }) {
                                    Icon(
                                        imageVector = if (showPinPassword) AppIcons.VisibilityOff else AppIcons.Visibility,
                                        contentDescription = if (showPinPassword) "Hide Password" else "Show Password",
                                        tint = themeColors.muted
                                    )
                                }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("private_vault_pin_input"),
                            shape = KCShapes.TextField
                        )

                        if (isSettingUpPin) {
                            OutlinedTextField(
                                value = confirmPinInput,
                                onValueChange = {
                                    confirmPinInput = it
                                    pinError = null
                                },
                                label = { Text("Confirm PIN or Password") },
                                visualTransformation = if (showPinPassword) {
                                    androidx.compose.ui.text.input.VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    IconButton(onClick = { showPinPassword = !showPinPassword }) {
                                        Icon(
                                            imageVector = if (showPinPassword) AppIcons.VisibilityOff else AppIcons.Visibility,
                                            contentDescription = if (showPinPassword) "Hide Password" else "Show Password",
                                            tint = themeColors.muted
                                        )
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("private_vault_confirm_pin_input"),
                                shape = KCShapes.TextField
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Enable Biometric Unlock", color = themeColors.text, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold)
                                com.kclab.kcplayer.ui.components.IosSwitch(
                                    checked = uiState.privateVaultBiometricEnabled,
                                    onCheckedChange = { viewModel.setPrivateVaultBiometricEnabled(it) }
                                )
                            }
                        }

                        pinError?.let { err ->
                            Text(err, color = Color(0xFFFF5252), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    if (isSettingUpPin) {
                                        if (pinInput.trim().length < 4) {
                                            pinError = "PIN/Password must be at least 4 characters"
                                        } else if (pinInput.trim() != confirmPinInput.trim()) {
                                            pinError = "PIN/Password confirmation does not match"
                                        } else {
                                            viewModel.setPrivateVaultPin(pinInput.trim())
                                            pinInput = ""
                                            confirmPinInput = ""
                                        }
                                    } else {
                                        if (viewModel.verifyPrivateVaultPin(pinInput.trim())) {
                                            pinInput = ""
                                            pinError = null
                                        } else {
                                            pinError = "Incorrect PIN or Password"
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = themeColors.accent,
                                    contentColor = themeColors.onAccent
                                ),
                                shape = KCShapes.Pill,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("private_vault_unlock_button")
                            ) {
                                Icon(AppIcons.LockOpen, contentDescription = null, tint = themeColors.onAccent, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isSettingUpPin) "Save PIN & Open Vault" else "Unlock Vault",
                                    color = themeColors.onAccent,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (!isSettingUpPin && uiState.privateVaultBiometricEnabled) {
                                Surface(
                                    shape = KCShapes.Circle,
                                    color = themeColors.card2,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(KCShapes.Circle)
                                        .clickable { triggerBiometricOrDeviceAuth() }
                                        .testTag("private_vault_biometric_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = AppIcons.Fingerprint,
                                            contentDescription = "Unlock with Fingerprint",
                                            tint = themeColors.text,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            return@Column
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                MediaGridSortToolbar(
                    title = if (isAddMode) {
                        "Select Videos to Lock (${sortedAllVideos.size})"
                    } else {
                        "Private Videos (${sortedPrivateVideos.size})"
                    },
                    viewMode = viewMode,
                    gridColumns = gridColumns,
                    sortOption = sortOption,
                    onToggleViewMode = {
                        viewMode = if (viewMode == VideoViewMode.GRID) VideoViewMode.LIST else VideoViewMode.GRID
                    },
                    onCycleGridColumns = {
                        gridColumns = when (gridColumns) {
                            1 -> 2
                            2 -> 3
                            3 -> 4
                            else -> 1
                        }
                    },
                    onSelectSortOption = { sortOption = it }
                )

                if (isAddMode) {
                    if (sortedAllVideos.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "No public videos available to lock.",
                                color = themeColors.muted,
                                fontSize = 14.sp
                            )
                        }
                    } else if (viewMode == VideoViewMode.GRID) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(gridColumns.coerceIn(1, 4)),
                            state = rememberLazyGridState(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 110.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(sortedAllVideos, key = { it.uri }) { video ->
                                val isSelected = video.id in selectedToHideIds
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isSelected) themeColors.accent.copy(alpha = 0.14f) else themeColors.card
                                    ),
                                    border = if (isSelected) androidx.compose.foundation.BorderStroke(2.dp, themeColors.accent) else null,
                                    shape = KCShapes.Card,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(KCShapes.Card)
                                        .clickable {
                                            selectedToHideIds = if (isSelected) {
                                                selectedToHideIds - video.id
                                            } else {
                                                selectedToHideIds + video.id
                                            }
                                        }
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(16f / 9f)
                                                .clip(KCShapes.Thumbnail)
                                                .background(themeColors.card2)
                                        ) {
                                            val parsedUri = remember(video.uri) { Uri.parse(video.uri) }
                                            val parsedMediaId = remember(video.id) { video.id.substringAfterLast("_").toLongOrNull() ?: 0L }
                                            com.kclab.kcplayer.ui.components.VideoThumbnail(
                                                uri = parsedUri,
                                                mediaId = parsedMediaId,
                                                filePath = video.filePath,
                                                customThumbnailUri = video.artworkUri,
                                                lastModified = video.dateModified,
                                                fileSize = video.sizeBytes
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(6.dp)
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) themeColors.accent else Color.Black.copy(alpha = 0.55f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isSelected) {
                                                    Icon(AppIcons.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(14.dp))
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = video.title,
                                            color = themeColors.text,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = formatTime(video.durationMs),
                                                color = themeColors.muted,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Icon(
                                                imageVector = if (isSelected) AppIcons.CheckCircle else AppIcons.Lock,
                                                contentDescription = "Select to lock",
                                                tint = if (isSelected) themeColors.accent else themeColors.text,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            state = rememberLazyListState(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 110.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(sortedAllVideos, key = { it.uri }) { video ->
                                val isSelected = video.id in selectedToHideIds
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isSelected) themeColors.accent.copy(alpha = 0.14f) else themeColors.card
                                    ),
                                    border = if (isSelected) androidx.compose.foundation.BorderStroke(2.dp, themeColors.accent) else null,
                                    shape = KCShapes.Card,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(KCShapes.Card)
                                        .clickable {
                                            selectedToHideIds = if (isSelected) {
                                                selectedToHideIds - video.id
                                            } else {
                                                selectedToHideIds + video.id
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = video.title,
                                                color = themeColors.text,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                FolderBrandIcon(folderName = video.folderName, size = 14.dp)
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = "${formatTime(video.durationMs)} • ${video.folderName}",
                                                    color = themeColors.muted,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Icon(
                                            imageVector = if (isSelected) AppIcons.CheckCircle else AppIcons.Lock,
                                            contentDescription = "Select to lock",
                                            tint = if (isSelected) themeColors.accent else themeColors.text,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (sortedPrivateVideos.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                            Icon(AppIcons.Lock, contentDescription = null, tint = themeColors.text.copy(alpha = 0.85f), modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("No video found in Private Videos folder.", color = themeColors.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Tap the + button below or 'Make Private' on any video menu to hide videos from KC Player and your device Gallery.",
                                color = themeColors.muted,
                                fontSize = 13.sp
                            )
                        }
                    }
                } else if (viewMode == VideoViewMode.GRID) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(gridColumns.coerceIn(1, 4)),
                        state = rememberLazyGridState(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 110.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(sortedPrivateVideos, key = { it.uri }) { video ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = themeColors.card),
                                shape = KCShapes.Card,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KCShapes.Card)
                                    .clickable { viewModel.playVideoInList(video, sortedPrivateVideos) }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(16f / 9f)
                                            .clip(KCShapes.Thumbnail)
                                            .background(themeColors.card2)
                                    ) {
                                        val parsedUri = remember(video.uri) { Uri.parse(video.uri) }
                                        val parsedMediaId = remember(video.id) { video.id.substringAfterLast("_").toLongOrNull() ?: 0L }
                                        com.kclab.kcplayer.ui.components.VideoThumbnail(
                                            uri = parsedUri,
                                            mediaId = parsedMediaId,
                                            filePath = video.filePath,
                                            customThumbnailUri = video.artworkUri,
                                            lastModified = video.dateModified,
                                            fileSize = video.sizeBytes
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(video.title, color = themeColors.text, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            FolderBrandIcon(folderName = video.folderName, size = 14.dp)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(formatTime(video.durationMs), color = themeColors.muted, fontSize = 11.sp)
                                        }
                                        Icon(
                                            imageVector = AppIcons.LockOpen,
                                            contentDescription = "Restore to Gallery",
                                            tint = themeColors.text,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clickable {
                                                    viewModel.unhideVideo(video)
                                                }
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = rememberLazyListState(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 110.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(sortedPrivateVideos, key = { it.uri }) { video ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = themeColors.card),
                                shape = KCShapes.Card,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KCShapes.Card)
                                    .clickable { viewModel.playVideoInList(video, sortedPrivateVideos) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(video.title, color = themeColors.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            FolderBrandIcon(folderName = video.folderName, size = 14.dp)
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("${formatTime(video.durationMs)} • ${video.folderName}", color = themeColors.muted, fontSize = 12.sp)
                                        }
                                    }
                                    TextButton(
                                        onClick = {
                                            viewModel.unhideVideo(video)
                                        }
                                    ) {
                                        Text("Restore to Gallery", color = themeColors.accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 20.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isAddMode && selectedToHideIds.isNotEmpty()) {
                    Button(
                        onClick = {
                            val chosen = sortedAllVideos.filter { it.id in selectedToHideIds }
                            viewModel.hideVideosBatchWithPassword(chosen)
                            selectedToHideIds = emptySet()
                            isAddMode = false
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = themeColors.accent,
                            contentColor = Color.White
                        ),
                        shape = KCShapes.Pill,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("private_vault_lock_selected_button")
                    ) {
                        Icon(AppIcons.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Lock (${selectedToHideIds.size})", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp)
                    }
                }
                Surface(
                    shape = KCShapes.Pill,
                    color = if (isAddMode) themeColors.card2 else themeColors.accent,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .height(48.dp)
                        .clip(KCShapes.Pill)
                        .clickable {
                            if (isAddMode) selectedToHideIds = emptySet()
                            isAddMode = !isAddMode
                        }
                        .testTag("private_bottom_toggle_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isAddMode) AppIcons.Close else AppIcons.Add,
                            contentDescription = if (isAddMode) "Cancel" else "Add New Private Video",
                            tint = if (isAddMode) themeColors.text else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isAddMode) "Cancel" else "New",
                            color = if (isAddMode) themeColors.text else Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }

    if (showPinSetupDialog) {
        var newPin by remember { mutableStateOf("") }
        var showNewPin by remember { mutableStateOf(false) }
        var pinDialogError by remember { mutableStateOf<String?>(null) }
        com.kclab.kcplayer.ui.components.IosAlertSheet(
            onDismissRequest = { showPinSetupDialog = false },
            title = { Text("Update Private Vault PIN", color = themeColors.text, fontWeight = FontWeight.Bold, fontSize = 18.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = {
                            newPin = it
                            pinDialogError = null
                        },
                        label = { Text("New PIN / Password (min 4 chars)") },
                        visualTransformation = if (showNewPin) {
                            androidx.compose.ui.text.input.VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { showNewPin = !showNewPin }) {
                                Icon(
                                    imageVector = if (showNewPin) AppIcons.VisibilityOff else AppIcons.Visibility,
                                    contentDescription = if (showNewPin) "Hide Password" else "Show Password",
                                    tint = themeColors.muted
                                )
                            }
                        },
                        singleLine = true,
                        shape = KCShapes.TextField,
                        modifier = Modifier.fillMaxWidth()
                    )
                    pinDialogError?.let {
                        Text(it, color = Color(0xFFFF453A), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Biometric Unlock", color = themeColors.text, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                        com.kclab.kcplayer.ui.components.IosSwitch(
                            checked = uiState.privateVaultBiometricEnabled,
                            onCheckedChange = { viewModel.setPrivateVaultBiometricEnabled(it) }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPin.trim().length >= 4) {
                            viewModel.setPrivateVaultPin(newPin.trim())
                            showPinSetupDialog = false
                        } else {
                            pinDialogError = "Enter at least 4 characters"
                        }
                    },
                    shape = KCShapes.Pill,
                    colors = ButtonDefaults.buttonColors(containerColor = themeColors.accent, contentColor = themeColors.onAccent)
                ) {
                    Text("Save", color = themeColors.onAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinSetupDialog = false }) {
                    Text("Cancel", color = themeColors.muted)
                }
            }
        )
    }
}
