package com.example.ui.video

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChromaCutDatabase
import com.example.data.ProjectRepository
import com.example.engine.Media3VideoEngine
import com.example.model.ColorAdjustments
import com.example.model.CropAspectRatio
import com.example.model.FilterPreset
import com.example.model.TransitionEffect
import com.example.model.VideoClipItem
import com.example.model.VideoProjectState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class VideoEditorTab(val label: String) {
    TIMELINE("Trim & Clips"),
    TRANSITIONS("Transitions"),
    FILTERS("Filters"),
    ADJUST("Color"),
    SPEED_RATIO("Speed & Crop")
}

data class ActiveTransitionOverlay(
    val transition: TransitionEffect = TransitionEffect.NONE,
    val progress: Float = 0f, // 0f -> 1f across the cut
    val isActive: Boolean = false
)

data class VideoEditorUiState(
    val projectId: Long = 0L,
    val project: VideoProjectState = VideoProjectState(),
    val clipThumbnails: Map<String, List<Bitmap>> = emptyMap(),
    val activeTab: VideoEditorTab = VideoEditorTab.TIMELINE,
    val isLoading: Boolean = true,
    val isPlaying: Boolean = false,
    val globalPositionMs: Long = 0L,
    val activeTransitionOverlay: ActiveTransitionOverlay = ActiveTransitionOverlay(),
    val isExporting: Boolean = false,
    val exportProgress: Float = 0f,
    val exportedShareUri: Uri? = null,
    val statusMessage: String? = null,
    val previewRestartToken: Int = 0
)

class VideoEditorViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ProjectRepository(
        ChromaCutDatabase.getInstance(application).projectDao()
    )

    private val _uiState = MutableStateFlow(VideoEditorUiState())
    val uiState: StateFlow<VideoEditorUiState> = _uiState.asStateFlow()

    private var initializedKey: String? = null

    fun initialize(initialUris: List<String>, projectId: Long, isDemoOrMulti: Boolean) {
        val key = "$projectId|${initialUris.joinToString(",")}"
        if (initializedKey == key) return
        initializedKey = key

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val ctx = getApplication<Application>()

            var loadedProject: VideoProjectState? = null
            if (projectId > 0L) {
                val entity = repository.getProjectById(projectId)
                if (entity != null) {
                    loadedProject = repository.decodeVideoState(entity.serializedState)
                }
            }

            val project = loadedProject ?: run {
                val clips = initialUris.map { uri ->
                    Media3VideoEngine.createClipFromUri(ctx, uri)
                }
                VideoProjectState(
                    title = if (clips.size > 1 || isDemoOrMulti) "Reel Studio" else clips.firstOrNull()?.displayName ?: "Video Cut",
                    clips = clips
                )
            }

            _uiState.update {
                it.copy(
                    projectId = projectId,
                    project = project,
                    isLoading = false,
                    previewRestartToken = it.previewRestartToken + 1
                )
            }

            loadThumbnailsForClips(project.clips)
        }
    }

    private fun loadThumbnailsForClips(clips: List<VideoClipItem>) {
        val ctx = getApplication<Application>()
        clips.forEach { clip ->
            if (_uiState.value.clipThumbnails.containsKey(clip.id)) return@forEach
            viewModelScope.launch {
                val strip = Media3VideoEngine.extractThumbnailStrip(ctx, clip, frameCount = 8)
                if (strip.isNotEmpty()) {
                    _uiState.update { state ->
                        state.copy(clipThumbnails = state.clipThumbnails + (clip.id to strip))
                    }
                }
            }
        }
    }

    fun selectTab(tab: VideoEditorTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectClip(index: Int) {
        _uiState.update { state ->
            val clamped = index.coerceIn(0, (state.project.clips.size - 1).coerceAtLeast(0))
            state.copy(project = state.project.copy(activeClipIndex = clamped))
        }
    }

    fun addClips(uris: List<String>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val newClips = uris.map { Media3VideoEngine.createClipFromUri(ctx, it) }
            _uiState.update { state ->
                val updated = state.project.clips + newClips
                state.copy(
                    project = state.project.copy(
                        clips = updated,
                        activeClipIndex = updated.lastIndex.coerceAtLeast(0)
                    ),
                    previewRestartToken = state.previewRestartToken + 1
                )
            }
            loadThumbnailsForClips(newClips)
        }
    }

    fun removeActiveClip() {
        _uiState.update { state ->
            val clips = state.project.clips
            if (clips.size <= 1) return@update state
            val idx = state.project.activeClipIndex.coerceIn(0, clips.lastIndex)
            val updated = clips.toMutableList().apply { removeAt(idx) }
            state.copy(
                project = state.project.copy(
                    clips = updated,
                    activeClipIndex = idx.coerceAtMost(updated.lastIndex)
                ),
                previewRestartToken = state.previewRestartToken + 1
            )
        }
    }

    fun moveActiveClip(delta: Int) {
        _uiState.update { state ->
            val clips = state.project.clips.toMutableList()
            val idx = state.project.activeClipIndex
            val target = idx + delta
            if (idx !in clips.indices || target !in clips.indices) return@update state
            val item = clips.removeAt(idx)
            clips.add(target, item)
            state.copy(
                project = state.project.copy(clips = clips, activeClipIndex = target),
                previewRestartToken = state.previewRestartToken + 1
            )
        }
    }

    fun updateActiveClipTrim(startMs: Long, endMs: Long) {
        _uiState.update { state ->
            val idx = state.project.activeClipIndex
            val clips = state.project.clips.toMutableList()
            val current = clips.getOrNull(idx) ?: return@update state
            val safeStart = startMs.coerceIn(0L, (current.sourceDurationMs - 300L).coerceAtLeast(0L))
            val safeEnd = endMs.coerceIn(safeStart + 300L, current.sourceDurationMs.coerceAtLeast(300L))
            clips[idx] = current.copy(trimStartMs = safeStart, trimEndMs = safeEnd)
            state.copy(project = state.project.copy(clips = clips))
        }
    }

    fun commitTrimChange() {
        _uiState.update { it.copy(previewRestartToken = it.previewRestartToken + 1) }
    }

    fun splitActiveClipAtPlayhead() {
        val state = _uiState.value
        val idx = state.project.activeClipIndex
        val clips = state.project.clips
        val active = clips.getOrNull(idx) ?: return

        // Calculate local position inside active clip
        var prefixMs = 0L
        for (i in 0 until idx) {
            prefixMs += clips[i].trimmedDurationMs
        }
        val localOffsetMs = ((state.globalPositionMs - prefixMs) * active.speed).toLong()
        val splitPoint = (active.trimStartMs + localOffsetMs)
            .coerceIn(active.trimStartMs + 400L, active.trimEndMs - 400L)

        if (active.trimEndMs - active.trimStartMs < 900L) {
            _uiState.update { it.copy(statusMessage = "Clip too short to split") }
            return
        }

        val firstHalf = active.copy(
            trimEndMs = splitPoint,
            transitionToNext = TransitionEffect.CROSSFADE,
            transitionDurationMs = 500L
        )
        val secondHalf = active.copy(
            id = UUID.randomUUID().toString(),
            displayName = "${active.displayName} (Part 2)",
            trimStartMs = splitPoint
        )

        val updated = clips.toMutableList().apply {
            this[idx] = firstHalf
            add(idx + 1, secondHalf)
        }
        val existingThumbs = state.clipThumbnails[active.id]
        _uiState.update {
            it.copy(
                project = it.project.copy(clips = updated, activeClipIndex = idx),
                clipThumbnails = if (existingThumbs != null) {
                    it.clipThumbnails + (secondHalf.id to existingThumbs)
                } else {
                    it.clipThumbnails
                },
                statusMessage = "Split into 2 clips with transition",
                previewRestartToken = it.previewRestartToken + 1
            )
        }
    }

    fun updateActiveClipSpeed(speed: Float) {
        updateActiveClip { it.copy(speed = speed.coerceIn(0.5f, 2.0f)) }
        _uiState.update { it.copy(previewRestartToken = it.previewRestartToken + 1) }
    }

    fun toggleActiveClipMute() {
        updateActiveClip { it.copy(isMuted = !it.isMuted) }
        _uiState.update { it.copy(previewRestartToken = it.previewRestartToken + 1) }
    }

    fun rotateActiveClip90() {
        updateActiveClip { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) }
        _uiState.update { it.copy(previewRestartToken = it.previewRestartToken + 1) }
    }

    fun setTransitionForActiveClip(transition: TransitionEffect) {
        updateActiveClip {
            it.copy(
                transitionToNext = transition,
                transitionDurationMs = if (transition == TransitionEffect.NONE) 0L else transition.defaultDurationMs
            )
        }
        _uiState.update { it.copy(previewRestartToken = it.previewRestartToken + 1) }
    }

    fun setTransitionDuration(durationMs: Long) {
        updateActiveClip {
            it.copy(transitionDurationMs = durationMs.coerceIn(200L, 1500L))
        }
    }

    fun applyPreset(preset: FilterPreset) {
        _uiState.update { state ->
            state.copy(
                project = state.project.copy(
                    adjustments = state.project.adjustments.copy(
                        preset = preset,
                        presetIntensity = 1.0f
                    )
                )
            )
        }
    }

    fun updateAdjustments(transform: (ColorAdjustments) -> ColorAdjustments) {
        _uiState.update { state ->
            state.copy(
                project = state.project.copy(
                    adjustments = transform(state.project.adjustments)
                )
            )
        }
    }

    fun setAspectRatio(ratio: CropAspectRatio) {
        _uiState.update { state ->
            state.copy(project = state.project.copy(aspectRatio = ratio))
        }
    }

    fun updatePlaybackState(isPlaying: Boolean, globalPosMs: Long) {
        val project = _uiState.value.project
        val overlay = computeTransitionAtPosition(project, globalPosMs)
        _uiState.update {
            it.copy(
                isPlaying = isPlaying,
                globalPositionMs = globalPosMs,
                activeTransitionOverlay = overlay
            )
        }
    }

    fun transitionPreviewSeekTargetMs(): Long {
        val project = _uiState.value.project
        val clips = project.clips
        if (clips.size < 2) return 0L
        val idx = project.activeClipIndex.coerceIn(0, clips.lastIndex - 1)
        var boundaryMs = 0L
        for (i in 0..idx) {
            boundaryMs += clips[i].trimmedDurationMs
        }
        return (boundaryMs - 850L).coerceAtLeast(0L)
    }

    private fun computeTransitionAtPosition(
        project: VideoProjectState,
        globalPosMs: Long
    ): ActiveTransitionOverlay {
        val clips = project.clips
        if (clips.size < 2) return ActiveTransitionOverlay()

        var boundaryMs = 0L
        for (i in 0 until clips.lastIndex) {
            val clip = clips[i]
            boundaryMs += clip.trimmedDurationMs
            val trans = clip.transitionToNext
            val dur = clip.transitionDurationMs
            if (trans != TransitionEffect.NONE && dur > 0L) {
                val half = dur / 2L
                val startWindow = boundaryMs - half
                val endWindow = boundaryMs + half
                if (globalPosMs in startWindow..endWindow) {
                    val progress = ((globalPosMs - startWindow).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    return ActiveTransitionOverlay(
                        transition = trans,
                        progress = progress,
                        isActive = true
                    )
                }
            }
        }
        return ActiveTransitionOverlay()
    }

    private fun updateActiveClip(transform: (VideoClipItem) -> VideoClipItem) {
        _uiState.update { state ->
            val idx = state.project.activeClipIndex
            val clips = state.project.clips.toMutableList()
            val cur = clips.getOrNull(idx) ?: return@update state
            clips[idx] = transform(cur)
            state.copy(project = state.project.copy(clips = clips))
        }
    }

    fun saveDraft() {
        viewModelScope.launch {
            val cur = _uiState.value
            val savedId = repository.saveVideoProject(cur.projectId, cur.project)
            _uiState.update {
                it.copy(
                    projectId = savedId,
                    statusMessage = "Video project saved to Projects"
                )
            }
        }
    }

    fun exportVideo() {
        val cur = _uiState.value
        if (cur.isExporting || cur.project.clips.isEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true, exportProgress = 0f, statusMessage = null) }
            val savedId = repository.saveVideoProject(cur.projectId, cur.project)

            val result = Media3VideoEngine.exportComposition(
                context = getApplication(),
                project = cur.project,
                onProgress = { progress ->
                    _uiState.update { it.copy(exportProgress = progress) }
                }
            )

            result.fold(
                onSuccess = { exported ->
                    _uiState.update {
                        it.copy(
                            projectId = savedId,
                            isExporting = false,
                            exportProgress = 1f,
                            exportedShareUri = exported.shareUri,
                            statusMessage = "Exported MP4 to Movies/ChromaCut"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            projectId = savedId,
                            isExporting = false,
                            exportProgress = 0f,
                            statusMessage = "Export failed: ${err.localizedMessage ?: "Unsupported codec"}"
                        )
                    }
                }
            )
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}
