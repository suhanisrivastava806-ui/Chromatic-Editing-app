package com.example.ui.video

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoFilter
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.engine.Media3VideoEngine
import com.example.model.CropAspectRatio
import com.example.model.FilterPreset
import com.example.model.TransitionEffect
import com.example.model.VideoClipItem
import com.example.ui.home.formatDurationMs
import com.example.ui.photo.StudioSliderRow
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CineCoral
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.EmeraldConfirm
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioSlate
import com.example.ui.theme.TimecodeTextStyle
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(UnstableApi::class)
@Composable
fun VideoEditorScreen(
    initialUris: List<String>,
    projectId: Long,
    isDemoOrMulti: Boolean,
    viewModel: VideoEditorViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(onBack = onNavigateBack)

    LaunchedEffect(initialUris, projectId) {
        viewModel.initialize(initialUris, projectId, isDemoOrMulti)
    }

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val addClipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            viewModel.addClips(uris.map { it.toString() })
        }
    }

    // Real-time Media3 ExoPlayer instance
    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.release()
        }
    }

    // Rebuild playlist when clips, trims, or restart token change
    LaunchedEffect(uiState.previewRestartToken) {
        val clips = uiState.project.clips
        if (clips.isEmpty()) return@LaunchedEffect
        val mediaItems = clips.map { clip ->
            val builder = MediaItem.Builder().setUri(clip.uriString)
            if (clip.isImage) {
                builder
                    .setMimeType(androidx.media3.common.MimeTypes.IMAGE_JPEG)
                    .setImageDurationMs(clip.trimmedDurationMs.coerceAtLeast(500L))
            } else {
                builder.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                        .setEndPositionMs(clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 300L))
                        .build()
                )
            }
            builder.build()
        }
        exoPlayer.setMediaItems(mediaItems)
        exoPlayer.prepare()
    }

    // Apply real-time GPU Media3 video effects whenever filters/adjustments/aspect change
    LaunchedEffect(uiState.project.adjustments, uiState.project.aspectRatio) {
        val effects = Media3VideoEngine.buildGlobalVideoEffects(
            uiState.project.adjustments,
            uiState.project.aspectRatio
        )
        runCatching {
            exoPlayer.setVideoEffects(effects)
        }
    }

    // Sync clip-specific speed & mute when active clip changes
    LaunchedEffect(uiState.project.clips, uiState.project.activeClipIndex) {
        val activeClip = uiState.project.clips.getOrNull(uiState.project.activeClipIndex)
        if (activeClip != null) {
            exoPlayer.setPlaybackSpeed(activeClip.speed)
            exoPlayer.volume = if (activeClip.isMuted) 0f else 1f
        }
    }

    // Poll playhead position for timeline scrubbing & real-time transition rendering
    LaunchedEffect(exoPlayer, uiState.project.clips) {
        while (true) {
            val clips = uiState.project.clips
            if (clips.isNotEmpty()) {
                val curIdx = exoPlayer.currentMediaItemIndex.coerceIn(0, clips.lastIndex)
                var prefixMs = 0L
                for (i in 0 until curIdx) {
                    prefixMs += clips[i].trimmedDurationMs
                }
                val itemPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val speed = clips[curIdx].speed.coerceAtLeast(0.5f)
                val globalPos = prefixMs + (itemPos / speed).toLong()
                viewModel.updatePlaybackState(exoPlayer.isPlaying, globalPos)
            }
            delay(33L)
        }
    }

    val seekToGlobalMs: (Long) -> Unit = { targetMs ->
        val clips = uiState.project.clips
        var acc = 0L
        var targetIndex = 0
        var localPos = 0L
        for (i in clips.indices) {
            val dur = clips[i].trimmedDurationMs
            if (targetMs <= acc + dur || i == clips.lastIndex) {
                targetIndex = i
                localPos = ((targetMs - acc).coerceAtLeast(0L) * clips[i].speed).toLong()
                break
            }
            acc += dur
        }
        exoPlayer.seekTo(targetIndex, localPos)
        viewModel.updatePlaybackState(exoPlayer.isPlaying, targetMs)
    }

    Scaffold(
        containerColor = ObsidianVoid,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            VideoTopBar(
                isExporting = uiState.isExporting,
                exportProgress = uiState.exportProgress,
                hasShareUri = uiState.exportedShareUri != null,
                onBack = onNavigateBack,
                onSaveDraft = viewModel::saveDraft,
                onExport = {
                    exoPlayer.pause()
                    viewModel.exportVideo()
                },
                onShare = {
                    uiState.exportedShareUri?.let { uri ->
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "video/mp4"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share Exported Video"))
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            // Video Viewport + Real-Time Transition Layer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(ObsidianVoid)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                if (uiState.isLoading) {
                    CircularProgressIndicator(color = StudioCyan)
                } else {
                    val activeClip = uiState.project.clips.getOrNull(uiState.project.activeClipIndex)
                    val ratioModifier = uiState.project.aspectRatio.ratio?.let {
                        Modifier.aspectRatio(it)
                    } ?: Modifier.fillMaxSize()

                    val trans = uiState.activeTransitionOverlay
                    val motionScale = when {
                        !trans.isActive -> 1f
                        trans.transition == TransitionEffect.ZOOM_IN ->
                            1f + 0.35f * sin(trans.progress * Math.PI).toFloat()
                        trans.transition == TransitionEffect.WHIP_PAN ->
                            1f + 0.14f * sin(trans.progress * Math.PI).toFloat()
                        else -> 1f
                    }
                    val motionOffsetX = when {
                        !trans.isActive -> 0f
                        trans.transition == TransitionEffect.SLIDE_LEFT ->
                            if (trans.progress < 0.5f) -trans.progress * 420f else (1f - trans.progress) * 420f
                        trans.transition == TransitionEffect.WHIP_PAN ->
                            if (trans.progress < 0.5f) -trans.progress * 680f else (1f - trans.progress) * 680f
                        trans.transition == TransitionEffect.GLITCH_SLICE ->
                            sin(trans.progress * 38f) * 32f
                        else -> 0f
                    }
                    val motionOffsetY = when {
                        !trans.isActive -> 0f
                        trans.transition == TransitionEffect.SLIDE_UP ->
                            if (trans.progress < 0.5f) -trans.progress * 320f else (1f - trans.progress) * 320f
                        else -> 0f
                    }

                    Box(
                        modifier = Modifier
                            .then(ratioModifier)
                            .clip(RoundedCornerShape(16.dp))
                            .clipToBounds()
                            .background(Color.Black)
                            .graphicsLayer {
                                scaleX = motionScale
                                scaleY = motionScale
                                translationX = motionOffsetX
                                translationY = motionOffsetY
                                rotationZ = (activeClip?.rotationDegrees ?: 0).toFloat()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    player = exoPlayer
                                    useController = false
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                            },
                            update = { view ->
                                if (view.player !== exoPlayer) {
                                    view.player = exoPlayer
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        // Real-time Transition Overlay Shader/Canvas layer (Crossfade, Flash, Iris Wipe, Glitch)
                        if (trans.isActive) {
                            RealTimeTransitionOverlay(overlay = trans)
                        }
                    }

                    // Active filter / transition HUD badge
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (uiState.project.adjustments.preset != FilterPreset.ORIGINAL) {
                            Surface(
                                color = Color(0xCC11141C),
                                shape = RoundedCornerShape(50),
                                border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSubtle)
                            ) {
                                Text(
                                    text = uiState.project.adjustments.preset.displayName,
                                    style = TimecodeTextStyle,
                                    color = CineCoral,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (trans.isActive) {
                            Surface(
                                color = Color(0xCC132D3E),
                                shape = RoundedCornerShape(50),
                                border = androidx.compose.foundation.BorderStroke(1.dp, StudioCyan)
                            ) {
                                Text(
                                    text = "FX: ${trans.transition.displayName}",
                                    style = TimecodeTextStyle,
                                    color = StudioCyan,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Transport & Global Scrub Bar
            VideoTransportBar(
                isPlaying = uiState.isPlaying,
                positionMs = uiState.globalPositionMs,
                totalDurationMs = uiState.project.totalDurationMs,
                onTogglePlay = {
                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                },
                onSeek = seekToGlobalMs,
                onSplit = viewModel::splitActiveClipAtPlayhead
            )

            // Studio Editing Deck
            Surface(
                color = StudioSlate,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(228.dp)
                    ) {
                        when (uiState.activeTab) {
                            VideoEditorTab.TIMELINE -> TimelineAndTrimPanel(
                                uiState = uiState,
                                onSelectClip = { idx ->
                                    viewModel.selectClip(idx)
                                    exoPlayer.seekTo(idx, 0L)
                                },
                                onOpenTransitionsForClip = { idx ->
                                    viewModel.selectClip(idx)
                                    viewModel.selectTab(VideoEditorTab.TRANSITIONS)
                                },
                                onTrimChange = viewModel::updateActiveClipTrim,
                                onTrimCommit = viewModel::commitTrimChange,
                                onAddClips = {
                                    addClipLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                },
                                onMoveLeft = { viewModel.moveActiveClip(-1) },
                                onMoveRight = { viewModel.moveActiveClip(1) },
                                onDeleteClip = viewModel::removeActiveClip
                            )
                            VideoEditorTab.TRANSITIONS -> TransitionsPanel(
                                uiState = uiState,
                                onSelectTransition = viewModel::setTransitionForActiveClip,
                                onDurationChange = viewModel::setTransitionDuration,
                                onPreviewTransition = {
                                    val target = viewModel.transitionPreviewSeekTargetMs()
                                    seekToGlobalMs(target)
                                    exoPlayer.play()
                                }
                            )
                            VideoEditorTab.FILTERS -> VideoFiltersPanel(
                                adjustments = uiState.project.adjustments,
                                onSelectPreset = viewModel::applyPreset,
                                onIntensityChange = { v ->
                                    viewModel.updateAdjustments { it.copy(presetIntensity = v) }
                                }
                            )
                            VideoEditorTab.ADJUST -> VideoColorAdjustPanel(
                                adjustments = uiState.project.adjustments,
                                onUpdate = viewModel::updateAdjustments
                            )
                            VideoEditorTab.SPEED_RATIO -> SpeedAndRatioPanel(
                                uiState = uiState,
                                onSpeedSelected = viewModel::updateActiveClipSpeed,
                                onToggleMute = viewModel::toggleActiveClipMute,
                                onRotate90 = viewModel::rotateActiveClip90,
                                onAspectSelected = viewModel::setAspectRatio
                            )
                        }
                    }

                    VideoToolTabBar(
                        activeTab = uiState.activeTab,
                        onSelectTab = viewModel::selectTab
                    )
                }
            }
        }
    }
}

@Composable
private fun RealTimeTransitionOverlay(overlay: ActiveTransitionOverlay) {
    val p = overlay.progress.coerceIn(0f, 1f)
    val bell = sin(p * Math.PI).toFloat().coerceIn(0f, 1f)

    Canvas(modifier = Modifier.fillMaxSize()) {
        when (overlay.transition) {
            TransitionEffect.CROSSFADE -> {
                drawRect(color = Color.Black.copy(alpha = bell * 0.85f))
            }
            TransitionEffect.FLASH_WHITE -> {
                drawRect(color = Color.White.copy(alpha = bell * 0.92f))
            }
            TransitionEffect.IRIS_WIPE -> {
                val maxR = size.maxDimension * 0.78f
                val openR = maxR * (1f - bell * 0.88f)
                val path = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                    addOval(
                        androidx.compose.ui.geometry.Rect(
                            center.x - openR,
                            center.y - openR,
                            center.x + openR,
                            center.y + openR
                        )
                    )
                }
                drawPath(path = path, color = Color.Black.copy(alpha = 0.94f))
            }
            TransitionEffect.GLITCH_SLICE -> {
                val bands = 6
                val bandH = size.height / bands
                for (i in 0 until bands) {
                    if ((i + (p * 10).toInt()) % 2 == 0) {
                        val color = if (i % 3 == 0) StudioCyan else CineCoral
                        drawRect(
                            color = color.copy(alpha = bell * 0.34f),
                            topLeft = Offset(0f, i * bandH),
                            size = androidx.compose.ui.geometry.Size(size.width, bandH * 0.45f)
                        )
                    }
                }
            }
            else -> Unit
        }
    }
}

@Composable
private fun VideoTopBar(
    isExporting: Boolean,
    exportProgress: Float,
    hasShareUri: Boolean,
    onBack: () -> Unit,
    onSaveDraft: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit
) {
    Surface(color = StudioSlate) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("video_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = CrispWhite
                        )
                    }
                    Text(
                        text = "Reel Studio",
                        style = MaterialTheme.typography.titleLarge,
                        color = CrispWhite
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onSaveDraft,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("video_save_draft_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkAdd,
                            contentDescription = "Save Video Draft",
                            tint = MutedSilver
                        )
                    }
                    if (hasShareUri) {
                        IconButton(
                            onClick = onShare,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("video_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share Exported Video",
                                tint = EmeraldConfirm
                            )
                        }
                    }
                    Button(
                        onClick = onExport,
                        enabled = !isExporting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CineCoral,
                            contentColor = ObsidianVoid
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("video_export_button")
                    ) {
                        if (isExporting) {
                            Text(
                                text = "${(exportProgress * 100).roundToInt()}%",
                                style = TimecodeTextStyle,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Export MP4",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            if (isExporting) {
                LinearProgressIndicator(
                    progress = { exportProgress.coerceIn(0f, 1f) },
                    color = CineCoral,
                    trackColor = DeckSurface,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun VideoTransportBar(
    isPlaying: Boolean,
    positionMs: Long,
    totalDurationMs: Long,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onSplit: () -> Unit
) {
    val safeTotal = totalDurationMs.coerceAtLeast(1L)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianVoid)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconButton(
            onClick = onTogglePlay,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(DeckSurface)
                .testTag("video_play_pause_button")
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = CineCoral
            )
        }

        Text(
            text = formatDurationMs(positionMs),
            style = TimecodeTextStyle,
            color = CrispWhite
        )

        Slider(
            value = (positionMs.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f),
            onValueChange = { frac -> onSeek((frac * safeTotal).toLong()) },
            colors = SliderDefaults.colors(
                thumbColor = CineCoral,
                activeTrackColor = CineCoral,
                inactiveTrackColor = DeckSurface
            ),
            modifier = Modifier.weight(1f)
        )

        Text(
            text = formatDurationMs(totalDurationMs),
            style = TimecodeTextStyle,
            color = MutedSilver
        )

        IconButton(
            onClick = onSplit,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("video_split_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.ContentCut,
                contentDescription = "Split clip at playhead",
                tint = StudioCyan
            )
        }
    }
}

@Composable
private fun TimelineAndTrimPanel(
    uiState: VideoEditorUiState,
    onSelectClip: (Int) -> Unit,
    onOpenTransitionsForClip: (Int) -> Unit,
    onTrimChange: (Long, Long) -> Unit,
    onTrimCommit: () -> Unit,
    onAddClips: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onDeleteClip: () -> Unit
) {
    val clips = uiState.project.clips
    val activeIdx = uiState.project.activeClipIndex.coerceIn(0, (clips.size - 1).coerceAtLeast(0))
    val activeClip = clips.getOrNull(activeIdx)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Multi-Clip Strip with Transition Connectors
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(clips, key = { _, c -> c.id }) { index, clip ->
                val isSelected = index == activeIdx
                val thumbs = uiState.clipThumbnails[clip.id].orEmpty()

                ClipTimelineCard(
                    clip = clip,
                    thumbs = thumbs,
                    isSelected = isSelected,
                    onClick = { onSelectClip(index) }
                )

                if (index < clips.lastIndex) {
                    TransitionConnectorBadge(
                        transition = clip.transitionToNext,
                        onClick = { onOpenTransitionsForClip(index) }
                    )
                }
            }

            item {
                Surface(
                    onClick = onAddClips,
                    color = DeckSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioCyan.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .size(width = 62.dp, height = 58.dp)
                        .testTag("video_add_clip_button")
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add Clips",
                            tint = StudioCyan
                        )
                        Text(
                            text = "Add",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioCyan
                        )
                    }
                }
            }
        }

        // Precision Dual-Thumb Trimmer + Clip Actions for Active Clip
        if (activeClip != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (activeClip.isImage) "Photo Duration" else "Trim Clip",
                        style = MaterialTheme.typography.labelMedium,
                        color = MutedSilver
                    )
                    Text(
                        text = "${formatDurationMs(activeClip.trimStartMs)} — ${formatDurationMs(activeClip.trimEndMs)} (${formatDurationMs(activeClip.trimmedDurationMs)})",
                        style = TimecodeTextStyle,
                        color = StudioCyan
                    )
                }

                if (activeClip.isImage) {
                    Slider(
                        value = activeClip.trimEndMs.toFloat(),
                        onValueChange = { dur -> onTrimChange(0L, dur.toLong()) },
                        onValueChangeFinished = onTrimCommit,
                        valueRange = 1000f..12000f,
                        colors = SliderDefaults.colors(
                            thumbColor = StudioCyan,
                            activeTrackColor = StudioCyan,
                            inactiveTrackColor = ElevatedCard
                        )
                    )
                } else {
                    var dragRange by remember(activeClip.id, activeClip.trimStartMs, activeClip.trimEndMs) {
                        mutableStateOf(activeClip.trimStartMs.toFloat()..activeClip.trimEndMs.toFloat())
                    }
                    RangeSlider(
                        value = dragRange,
                        onValueChange = { range ->
                            dragRange = range
                            onTrimChange(range.start.toLong(), range.endInclusive.toLong())
                        },
                        onValueChangeFinished = onTrimCommit,
                        valueRange = 0f..activeClip.sourceDurationMs.coerceAtLeast(1000L).toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = CineCoral,
                            activeTrackColor = CineCoral,
                            inactiveTrackColor = ElevatedCard
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallStudioChip(
                            icon = Icons.Rounded.ChevronLeft,
                            label = "Move",
                            enabled = activeIdx > 0,
                            onClick = onMoveLeft
                        )
                        SmallStudioChip(
                            icon = Icons.Rounded.ChevronRight,
                            label = "Move",
                            enabled = activeIdx < clips.lastIndex,
                            onClick = onMoveRight
                        )
                    }
                    SmallStudioChip(
                        icon = Icons.Rounded.DeleteOutline,
                        label = "Remove",
                        enabled = clips.size > 1,
                        onClick = onDeleteClip
                    )
                }
            }
        }
    }
}

@Composable
private fun ClipTimelineCard(
    clip: VideoClipItem,
    thumbs: List<android.graphics.Bitmap>,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(134.dp)
            .height(58.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(
                width = if (isSelected) 2.5.dp else 1.dp,
                color = if (isSelected) CineCoral else OutlineSubtle,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            if (thumbs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ElevatedCard)
                )
            } else {
                thumbs.take(4).forEach { bmp ->
                    val img = remember(bmp) { bmp.asImageBitmap() }
                    Image(
                        bitmap = img,
                        contentDescription = null,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentScale = ContentScale.Crop
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x550A0C10))
        )
        Text(
            text = clip.displayName,
            style = MaterialTheme.typography.labelSmall,
            color = CrispWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 6.dp, vertical = 4.dp)
        )
        Surface(
            color = Color(0xCC0A0C10),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
        ) {
            Text(
                text = formatDurationMs(clip.trimmedDurationMs),
                style = TimecodeTextStyle,
                color = CrispWhite,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
private fun TransitionConnectorBadge(
    transition: TransitionEffect,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (transition == TransitionEffect.NONE) DeckSurface else StudioCyan.copy(alpha = 0.18f),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (transition == TransitionEffect.NONE) OutlineSubtle else StudioCyan
        ),
        modifier = Modifier.height(34.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SwapHoriz,
                contentDescription = "Edit Transition",
                tint = if (transition == TransitionEffect.NONE) MutedSilver else StudioCyan,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = transition.shortLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (transition == TransitionEffect.NONE) MutedSilver else CrispWhite
            )
        }
    }
}

@Composable
private fun SmallStudioChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = DeckSurface,
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSubtle),
        modifier = Modifier.height(32.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) CrispWhite else MutedSilver.copy(alpha = 0.35f),
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (enabled) CrispWhite else MutedSilver.copy(alpha = 0.35f)
            )
        }
    }
}

@Composable
private fun TransitionsPanel(
    uiState: VideoEditorUiState,
    onSelectTransition: (TransitionEffect) -> Unit,
    onDurationChange: (Long) -> Unit,
    onPreviewTransition: () -> Unit
) {
    val clips = uiState.project.clips
    val activeClip = clips.getOrNull(uiState.project.activeClipIndex)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        if (clips.size < 2) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Need 2+ Clips for Transitions",
                    style = MaterialTheme.typography.titleMedium,
                    color = CrispWhite
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Tap the Split icon (scissors) on the transport bar or Add another clip in the Timeline tab to insert a real-time transition between cuts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSilver
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Transition after Clip ${uiState.project.activeClipIndex + 1}",
                    style = MaterialTheme.typography.titleSmall,
                    color = CrispWhite
                )
                Surface(
                    onClick = onPreviewTransition,
                    color = StudioCyan.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(50),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioCyan),
                    modifier = Modifier.testTag("preview_transition_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Preview Transition",
                            tint = StudioCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Preview Cut",
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioCyan
                        )
                    }
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(TransitionEffect.entries) { effect ->
                    val selected = activeClip?.transitionToNext == effect
                    Surface(
                        onClick = { onSelectTransition(effect) },
                        color = if (selected) StudioCyan.copy(alpha = 0.22f) else DeckSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.5.dp,
                            if (selected) StudioCyan else OutlineSubtle
                        ),
                        modifier = Modifier
                            .width(96.dp)
                            .height(74.dp)
                            .testTag("transition_card_${effect.name}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesomeMotion,
                                contentDescription = effect.displayName,
                                tint = if (selected) StudioCyan else MutedSilver,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = effect.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) CrispWhite else MutedSilver,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            val durMs = activeClip?.transitionDurationMs ?: 500L
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Duration",
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedSilver
                )
                Slider(
                    value = durMs.toFloat(),
                    onValueChange = { onDurationChange(it.toLong()) },
                    valueRange = 200f..1500f,
                    enabled = activeClip?.transitionToNext != TransitionEffect.NONE,
                    colors = SliderDefaults.colors(
                        thumbColor = StudioCyan,
                        activeTrackColor = StudioCyan,
                        inactiveTrackColor = ElevatedCard
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = String.format("%.2fs", durMs / 1000f),
                    style = TimecodeTextStyle,
                    color = CrispWhite
                )
            }
        }
    }
}

@Composable
private fun VideoFiltersPanel(
    adjustments: com.example.model.ColorAdjustments,
    onSelectPreset: (FilterPreset) -> Unit,
    onIntensityChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(FilterPreset.entries) { preset ->
                val selected = adjustments.preset == preset
                Surface(
                    onClick = { onSelectPreset(preset) },
                    color = if (selected) Color(preset.accentHex).copy(alpha = 0.22f) else DeckSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        if (selected) 2.dp else 1.dp,
                        if (selected) Color(preset.accentHex) else OutlineSubtle
                    ),
                    modifier = Modifier
                        .size(width = 88.dp, height = 96.dp)
                        .testTag("video_preset_${preset.name}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(preset.accentHex))
                        )
                        Text(
                            text = preset.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) CrispWhite else MutedSilver,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (adjustments.preset != FilterPreset.ORIGINAL) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "LUT Intensity",
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedSilver
                )
                Slider(
                    value = adjustments.presetIntensity,
                    onValueChange = onIntensityChange,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = CineCoral,
                        activeTrackColor = CineCoral,
                        inactiveTrackColor = ElevatedCard
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${(adjustments.presetIntensity * 100).roundToInt()}%",
                    style = TimecodeTextStyle,
                    color = CrispWhite
                )
            }
        } else {
            Text(
                text = "Real-time GPU Media3 color LUTs applied during playback & MP4 export",
                style = MaterialTheme.typography.bodySmall,
                color = MutedSilver,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun VideoColorAdjustPanel(
    adjustments: com.example.model.ColorAdjustments,
    onUpdate: ((com.example.model.ColorAdjustments) -> com.example.model.ColorAdjustments) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StudioSliderRow("Brightness", adjustments.brightness, -0.45f..0.45f, 0f) { v ->
            onUpdate { it.copy(brightness = v) }
        }
        StudioSliderRow("Contrast", adjustments.contrast, 0.5f..1.8f, 1f) { v ->
            onUpdate { it.copy(contrast = v) }
        }
        StudioSliderRow("Saturation", adjustments.saturation, 0f..2f, 1f) { v ->
            onUpdate { it.copy(saturation = v) }
        }
        StudioSliderRow("Exposure", adjustments.exposure, -0.5f..0.5f, 0f) { v ->
            onUpdate { it.copy(exposure = v) }
        }
        StudioSliderRow("Warmth", adjustments.warmth, -0.5f..0.5f, 0f) { v ->
            onUpdate { it.copy(warmth = v) }
        }
        StudioSliderRow("Tint", adjustments.tint, -0.5f..0.5f, 0f) { v ->
            onUpdate { it.copy(tint = v) }
        }
    }
}

@Composable
private fun SpeedAndRatioPanel(
    uiState: VideoEditorUiState,
    onSpeedSelected: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onRotate90: () -> Unit,
    onAspectSelected: (CropAspectRatio) -> Unit
) {
    val activeClip = uiState.project.clips.getOrNull(uiState.project.activeClipIndex)
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Playback Speed",
                style = MaterialTheme.typography.labelMedium,
                color = MutedSilver
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(speeds) { speed ->
                    val selected = abs((activeClip?.speed ?: 1f) - speed) < 0.05f
                    Surface(
                        onClick = { onSpeedSelected(speed) },
                        color = if (selected) AmberGold else DeckSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (selected) AmberGold else OutlineSubtle
                        ),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${speed}x",
                                style = TimecodeTextStyle,
                                color = if (selected) ObsidianVoid else CrispWhite
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val isMuted = activeClip?.isMuted == true
            Surface(
                onClick = onToggleMute,
                color = if (isMuted) CineCoralContainerFallback else DeckSurface,
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (isMuted) CineCoral else OutlineSubtle
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Mute Clip Audio",
                        tint = if (isMuted) CineCoral else CrispWhite,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isMuted) "Audio Muted" else "Mute Audio",
                        style = MaterialTheme.typography.labelMedium,
                        color = CrispWhite
                    )
                }
            }

            Surface(
                onClick = onRotate90,
                color = DeckSurface,
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSubtle),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RotateRight,
                        contentDescription = "Rotate 90 degrees",
                        tint = CrispWhite,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Rotate ${activeClip?.rotationDegrees ?: 0}°",
                        style = MaterialTheme.typography.labelMedium,
                        color = CrispWhite
                    )
                }
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(CropAspectRatio.entries) { ratio ->
                val selected = uiState.project.aspectRatio == ratio
                Surface(
                    onClick = { onAspectSelected(ratio) },
                    color = if (selected) CineCoral else DeckSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (selected) CineCoral else OutlineSubtle
                    ),
                    modifier = Modifier.height(34.dp)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = ratio.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) ObsidianVoid else CrispWhite
                        )
                    }
                }
            }
        }
    }
}

private val CineCoralContainerFallback = Color(0xFF3D1D17)

@Composable
private fun VideoToolTabBar(
    activeTab: VideoEditorTab,
    onSelectTab: (VideoEditorTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(DeckSurface)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        VideoEditorTab.entries.forEach { tab ->
            val selected = tab == activeTab
            val icon = when (tab) {
                VideoEditorTab.TIMELINE -> Icons.Rounded.ContentCut
                VideoEditorTab.TRANSITIONS -> Icons.Rounded.AutoAwesomeMotion
                VideoEditorTab.FILTERS -> Icons.Rounded.PhotoFilter
                VideoEditorTab.ADJUST -> Icons.Rounded.Tune
                VideoEditorTab.SPEED_RATIO -> Icons.Rounded.Speed
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("video_tab_${tab.name}")
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = tab.label,
                    tint = if (selected) CineCoral else MutedSilver,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) CineCoral else MutedSilver,
                    maxLines = 1
                )
            }
        }
    }
}
