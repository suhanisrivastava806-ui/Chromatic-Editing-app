package com.example.ui.photo

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.PhotoFilter
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.ColorAdjustments
import com.example.model.CropAspectRatio
import com.example.model.FilterPreset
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
import kotlin.math.roundToInt

@Composable
fun PhotoEditorScreen(
    sourceUri: String,
    title: String,
    projectId: Long,
    viewModel: PhotoEditorViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    BackHandler(onBack = onNavigateBack)

    LaunchedEffect(sourceUri, projectId) {
        viewModel.initialize(sourceUri, title, projectId)
    }

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        containerColor = ObsidianVoid,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            PhotoTopBar(
                canUndo = uiState.canUndo,
                canRedo = uiState.canRedo,
                showCompare = uiState.showBeforeAfterSplit,
                isExporting = uiState.isExporting,
                hasShareUri = uiState.exportedShareUri != null,
                onBack = onNavigateBack,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onToggleCompare = viewModel::toggleBeforeAfterSplit,
                onReset = viewModel::resetAllEdits,
                onSaveDraft = viewModel::saveDraft,
                onExport = viewModel::exportPhoto,
                onShare = {
                    uiState.exportedShareUri?.let { uri ->
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "image/jpeg"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share Edited Photo"))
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
            // Canvas Viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(ObsidianVoid)
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                if (uiState.isLoading) {
                    CircularProgressIndicator(color = CineCoral)
                } else {
                    val edited = uiState.previewBitmap
                    val original = uiState.originalTransformedBitmap
                    if (edited != null) {
                        PhotoPreviewStage(
                            editedBitmap = edited,
                            originalBitmap = original,
                            showSplit = uiState.showBeforeAfterSplit,
                            splitFraction = uiState.splitFraction,
                            onSplitDrag = viewModel::updateSplitFraction
                        )
                    } else {
                        Text(
                            text = "Unable to decode photo",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MutedSilver
                        )
                    }
                }

                // Active preset badge
                if (uiState.editState.adjustments.preset != FilterPreset.ORIGINAL) {
                    Surface(
                        color = Color(0xCC11141C),
                        shape = RoundedCornerShape(50),
                        border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSubtle),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "${uiState.editState.adjustments.preset.displayName} • ${(uiState.editState.adjustments.presetIntensity * 100).roundToInt()}%",
                            style = TimecodeTextStyle,
                            color = StudioCyan,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Studio Control Deck
            Surface(
                color = StudioSlate,
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(214.dp)
                    ) {
                        when (uiState.activeTab) {
                            PhotoEditorTab.FILTERS -> FiltersPanel(
                                uiState = uiState,
                                onSelectPreset = viewModel::applyPreset,
                                onIntensityChange = { value ->
                                    viewModel.updateAdjustments { it.copy(presetIntensity = value) }
                                }
                            )
                            PhotoEditorTab.ADJUST -> AdjustmentsPanel(
                                adjustments = uiState.editState.adjustments,
                                onUpdate = { updater ->
                                    viewModel.updateAdjustments(recordHistory = false, transform = updater)
                                }
                            )
                            PhotoEditorTab.CROP -> CropAndTransformPanel(
                                uiState = uiState,
                                onRotate90 = viewModel::rotate90,
                                onFlipH = viewModel::toggleFlipHorizontal,
                                onFlipV = viewModel::toggleFlipVertical,
                                onStraightenChange = { deg -> viewModel.updateStraighten(deg) },
                                onSelectRatio = viewModel::setAspectRatio
                            )
                            PhotoEditorTab.TEXT -> TextOverlayPanel(
                                uiState = uiState,
                                onUpdateOverlay = { spec -> viewModel.updateTextOverlay(spec, recordHistory = false) }
                            )
                        }
                    }

                    PhotoToolTabBar(
                        activeTab = uiState.activeTab,
                        onSelectTab = viewModel::selectTab
                    )
                }
            }
        }
    }
}

@Composable
private fun PhotoTopBar(
    canUndo: Boolean,
    canRedo: Boolean,
    showCompare: Boolean,
    isExporting: Boolean,
    hasShareUri: Boolean,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleCompare: () -> Unit,
    onReset: () -> Unit,
    onSaveDraft: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit
) {
    Surface(color = StudioSlate) {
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
                        .testTag("photo_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = CrispWhite
                    )
                }
                IconButton(
                    onClick = onUndo,
                    enabled = canUndo,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("photo_undo_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo",
                        tint = if (canUndo) CrispWhite else MutedSilver.copy(alpha = 0.35f)
                    )
                }
                IconButton(
                    onClick = onRedo,
                    enabled = canRedo,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("photo_redo_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo",
                        tint = if (canRedo) CrispWhite else MutedSilver.copy(alpha = 0.35f)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = onToggleCompare,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("photo_compare_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Compare,
                        contentDescription = "Split Before/After Compare",
                        tint = if (showCompare) StudioCyan else MutedSilver
                    )
                }
                IconButton(
                    onClick = onReset,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("photo_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = "Reset Edits",
                        tint = MutedSilver
                    )
                }
                IconButton(
                    onClick = onSaveDraft,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("photo_save_draft_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdd,
                        contentDescription = "Save Draft",
                        tint = MutedSilver
                    )
                }
                if (hasShareUri) {
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("photo_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share Exported Photo",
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
                        .testTag("photo_export_button")
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = ObsidianVoid,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Export",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoPreviewStage(
    editedBitmap: android.graphics.Bitmap,
    originalBitmap: android.graphics.Bitmap?,
    showSplit: Boolean,
    splitFraction: Float,
    onSplitDrag: (Float) -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .clipToBounds()
            .then(
                if (showSplit) {
                    Modifier.pointerInput(Unit) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val frac = (change.position.x / size.width.toFloat()).coerceIn(0.08f, 0.92f)
                            onSplitDrag(frac)
                        }
                    }
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        val editedImage = remember(editedBitmap) { editedBitmap.asImageBitmap() }
        val origImage = remember(originalBitmap) { originalBitmap?.asImageBitmap() }

        if (!showSplit || origImage == null) {
            Image(
                bitmap = editedImage,
                contentDescription = "Edited photo preview",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val imgW = editedImage.width.toFloat()
                val imgH = editedImage.height.toFloat()
                val scale = minOf(size.width / imgW, size.height / imgH)
                val drawW = (imgW * scale).roundToInt()
                val drawH = (imgH * scale).roundToInt()
                val offsetX = ((size.width - drawW) / 2f).roundToInt()
                val offsetY = ((size.height - drawH) / 2f).roundToInt()
                val dividerX = size.width * splitFraction

                // Left side: Before (Original)
                clipRect(right = dividerX) {
                    drawImage(
                        image = origImage,
                        dstOffset = IntOffset(offsetX, offsetY),
                        dstSize = IntSize(drawW, drawH)
                    )
                }

                // Right side: After (Edited)
                clipRect(left = dividerX) {
                    drawImage(
                        image = editedImage,
                        dstOffset = IntOffset(offsetX, offsetY),
                        dstSize = IntSize(drawW, drawH)
                    )
                }

                // Split line
                drawLine(
                    color = Color.White,
                    start = Offset(dividerX, 0f),
                    end = Offset(dividerX, size.height),
                    strokeWidth = 3f
                )
            }

            // Before / After badges
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(color = Color(0xBB0A0C10), shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = "BEFORE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSilver,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Surface(color = Color(0xBB0A0C10), shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = "AFTER",
                        style = MaterialTheme.typography.labelSmall,
                        color = CineCoral,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FiltersPanel(
    uiState: PhotoEditorUiState,
    onSelectPreset: (FilterPreset) -> Unit,
    onIntensityChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(uiState.presetThumbnails, key = { it.preset.name }) { item ->
                val isSelected = uiState.editState.adjustments.preset == item.preset
                val bmp = remember(item.bitmap) { item.bitmap.asImageBitmap() }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .width(74.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectPreset(item.preset) }
                        .testTag("photo_preset_${item.preset.name}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(70.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) CineCoral else OutlineSubtle,
                                shape = RoundedCornerShape(12.dp)
                            )
                    ) {
                        Image(
                            bitmap = bmp,
                            contentDescription = item.preset.displayName,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Text(
                        text = item.preset.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) CineCoral else MutedSilver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (uiState.editState.adjustments.preset != FilterPreset.ORIGINAL) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Intensity",
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedSilver
                )
                Slider(
                    value = uiState.editState.adjustments.presetIntensity,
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
                    text = "${(uiState.editState.adjustments.presetIntensity * 100).roundToInt()}%",
                    style = TimecodeTextStyle,
                    color = CrispWhite
                )
            }
        } else {
            Text(
                text = "Tap any cinema LUT preset above or open Adjust for manual grading",
                style = MaterialTheme.typography.bodySmall,
                color = MutedSilver,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }
}

@Composable
private fun AdjustmentsPanel(
    adjustments: ColorAdjustments,
    onUpdate: ((ColorAdjustments) -> ColorAdjustments) -> Unit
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
        StudioSliderRow("Matte Fade", adjustments.fade, 0f..0.4f, 0f) { v ->
            onUpdate { it.copy(fade = v) }
        }
        StudioSliderRow("Vignette", adjustments.vignette, 0f..1f, 0f) { v ->
            onUpdate { it.copy(vignette = v) }
        }
        StudioSliderRow("Clarity / Sharpen", adjustments.sharpen, 0f..1f, 0f) { v ->
            onUpdate { it.copy(sharpen = v) }
        }
        StudioSliderRow("Film Grain", adjustments.grain, 0f..1f, 0f) { v ->
            onUpdate { it.copy(grain = v) }
        }
    }
}

@Composable
fun StudioSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    defaultValue: Float,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MutedSilver,
            modifier = Modifier
                .width(108.dp)
                .clickable { onValueChange(defaultValue) }
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = CineCoral,
                activeTrackColor = CineCoral,
                inactiveTrackColor = ElevatedCard
            ),
            modifier = Modifier.weight(1f)
        )
        val formatted = if (defaultValue == 1f) {
            "${(value * 100).roundToInt()}%"
        } else {
            val pct = ((value - defaultValue) / (range.endInclusive - defaultValue) * 100).roundToInt()
            if (pct > 0) "+$pct" else "$pct"
        }
        Text(
            text = formatted,
            style = TimecodeTextStyle,
            color = CrispWhite,
            modifier = Modifier.width(46.dp)
        )
    }
}

@Composable
private fun CropAndTransformPanel(
    uiState: PhotoEditorUiState,
    onRotate90: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onStraightenChange: (Float) -> Unit,
    onSelectRatio: (CropAspectRatio) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TransformActionChip(
                label = "Rotate 90°",
                icon = Icons.Rounded.RotateRight,
                onClick = onRotate90,
                modifier = Modifier.weight(1f)
            )
            TransformActionChip(
                label = "Flip H",
                icon = Icons.Rounded.Flip,
                onClick = onFlipH,
                modifier = Modifier.weight(1f)
            )
            TransformActionChip(
                label = "Flip V",
                icon = Icons.Rounded.Flip,
                onClick = onFlipV,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Straighten",
                style = MaterialTheme.typography.labelMedium,
                color = MutedSilver
            )
            Slider(
                value = uiState.editState.straightenDegrees,
                onValueChange = onStraightenChange,
                valueRange = -30f..30f,
                colors = SliderDefaults.colors(
                    thumbColor = StudioCyan,
                    activeTrackColor = StudioCyan,
                    inactiveTrackColor = ElevatedCard
                ),
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${uiState.editState.straightenDegrees.roundToInt()}°",
                style = TimecodeTextStyle,
                color = CrispWhite
            )
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(CropAspectRatio.entries) { ratio ->
                val selected = uiState.editState.aspectRatio == ratio
                Surface(
                    onClick = { onSelectRatio(ratio) },
                    color = if (selected) CineCoral else DeckSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (selected) CineCoral else OutlineSubtle
                    ),
                    modifier = Modifier.height(38.dp)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = ratio.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) ObsidianVoid else CrispWhite
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransformActionChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = DeckSurface,
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSubtle),
        modifier = modifier.height(44.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = CrispWhite,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = CrispWhite
            )
        }
    }
}

@Composable
private fun TextOverlayPanel(
    uiState: PhotoEditorUiState,
    onUpdateOverlay: (com.example.model.TextOverlaySpec) -> Unit
) {
    val overlay = uiState.editState.textOverlay
    val swatches = listOf(0xFFFFFFFFL, 0xFFFF6B4AL, 0xFF38BDF8L, 0xFFF59E0BL, 0xFF0A0C10L)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = overlay.text,
            onValueChange = { txt -> onUpdateOverlay(overlay.copy(text = txt)) },
            placeholder = { Text("Add caption or watermark...", color = MutedSilver) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CineCoral,
                unfocusedBorderColor = OutlineSubtle,
                focusedTextColor = CrispWhite,
                unfocusedTextColor = CrispWhite
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("photo_caption_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                swatches.forEach { hex ->
                    val selected = overlay.colorHex == hex
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) CineCoral else OutlineSubtle,
                                shape = CircleShape
                            )
                            .clickable { onUpdateOverlay(overlay.copy(colorHex = hex)) }
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.width(170.dp)
            ) {
                Text(
                    text = "Pos",
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedSilver
                )
                Slider(
                    value = overlay.positionYFraction,
                    onValueChange = { y -> onUpdateOverlay(overlay.copy(positionYFraction = y)) },
                    valueRange = 0.14f..0.92f,
                    colors = SliderDefaults.colors(
                        thumbColor = CineCoral,
                        activeTrackColor = CineCoral,
                        inactiveTrackColor = ElevatedCard
                    )
                )
            }
        }
    }
}

@Composable
private fun PhotoToolTabBar(
    activeTab: PhotoEditorTab,
    onSelectTab: (PhotoEditorTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(DeckSurface)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        PhotoEditorTab.entries.forEach { tab ->
            val selected = tab == activeTab
            val icon = when (tab) {
                PhotoEditorTab.FILTERS -> Icons.Rounded.PhotoFilter
                PhotoEditorTab.ADJUST -> Icons.Rounded.Tune
                PhotoEditorTab.CROP -> Icons.Rounded.Crop
                PhotoEditorTab.TEXT -> Icons.Rounded.TextFields
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("photo_tab_${tab.name}")
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = tab.label,
                    tint = if (selected) CineCoral else MutedSilver,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) CineCoral else MutedSilver
                )
            }
        }
    }
}
