package com.example.ui.photo

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChromaCutDatabase
import com.example.data.ProjectRepository
import com.example.engine.PhotoProcessingEngine
import com.example.model.ColorAdjustments
import com.example.model.CropAspectRatio
import com.example.model.FilterPreset
import com.example.model.PhotoEditState
import com.example.model.TextOverlaySpec
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PhotoEditorTab(val label: String) {
    FILTERS("Filters"),
    ADJUST("Adjust"),
    CROP("Crop"),
    TEXT("Text")
}

data class PhotoPresetThumbnail(
    val preset: FilterPreset,
    val bitmap: Bitmap
)

data class PhotoEditorUiState(
    val projectId: Long = 0L,
    val editState: PhotoEditState = PhotoEditState(sourceUri = ""),
    val sourceBitmap: Bitmap? = null,
    val previewBitmap: Bitmap? = null,
    val originalTransformedBitmap: Bitmap? = null,
    val presetThumbnails: List<PhotoPresetThumbnail> = emptyList(),
    val activeTab: PhotoEditorTab = PhotoEditorTab.FILTERS,
    val isLoading: Boolean = true,
    val isExporting: Boolean = false,
    val showBeforeAfterSplit: Boolean = false,
    val splitFraction: Float = 0.5f,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val statusMessage: String? = null,
    val exportedShareUri: Uri? = null
)

class PhotoEditorViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ProjectRepository(
        ChromaCutDatabase.getInstance(application).projectDao()
    )

    private val _uiState = MutableStateFlow(PhotoEditorUiState())
    val uiState: StateFlow<PhotoEditorUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<PhotoEditState>()
    private val redoStack = ArrayDeque<PhotoEditState>()
    private var renderJob: Job? = null
    private var loadedKey: String? = null

    fun initialize(sourceUri: String, title: String, projectId: Long) {
        val key = "$projectId|$sourceUri"
        if (loadedKey == key) return
        loadedKey = key

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            var initialState = PhotoEditState(sourceUri = sourceUri, title = title)
            if (projectId > 0L) {
                val entity = repository.getProjectById(projectId)
                if (entity != null) {
                    repository.decodePhotoState(entity.serializedState)?.let { decoded ->
                        initialState = decoded
                    }
                }
            }

            val ctx = getApplication<Application>()
            val source = PhotoProcessingEngine.loadBitmap(ctx, initialState.sourceUri, maxDimension = 1280)
            val thumbSource = PhotoProcessingEngine.loadBitmap(ctx, initialState.sourceUri, maxDimension = 160)

            val thumbs = if (thumbSource != null) {
                FilterPreset.entries.map { preset ->
                    val thumbState = PhotoEditState(
                        sourceUri = initialState.sourceUri,
                        adjustments = ColorAdjustments(preset = preset)
                    )
                    PhotoPresetThumbnail(
                        preset = preset,
                        bitmap = PhotoProcessingEngine.renderEditedBitmap(
                            thumbSource,
                            thumbState,
                            includeOverlays = false
                        )
                    )
                }.also { thumbSource.recycle() }
            } else {
                emptyList()
            }

            undoStack.clear()
            redoStack.clear()

            _uiState.update {
                it.copy(
                    projectId = projectId,
                    editState = initialState,
                    sourceBitmap = source,
                    presetThumbnails = thumbs,
                    isLoading = false,
                    canUndo = false,
                    canRedo = false
                )
            }
            scheduleRender(immediate = true)
        }
    }

    fun selectTab(tab: PhotoEditorTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleBeforeAfterSplit() {
        _uiState.update { it.copy(showBeforeAfterSplit = !it.showBeforeAfterSplit) }
    }

    fun updateSplitFraction(fraction: Float) {
        _uiState.update { it.copy(splitFraction = fraction.coerceIn(0.08f, 0.92f)) }
    }

    fun updateTitle(title: String) {
        mutateState(recordHistory = false) { it.copy(title = title) }
    }

    fun applyPreset(preset: FilterPreset) {
        mutateState { state ->
            state.copy(
                adjustments = state.adjustments.copy(
                    preset = preset,
                    presetIntensity = 1.0f
                )
            )
        }
    }

    fun updateAdjustments(recordHistory: Boolean = false, transform: (ColorAdjustments) -> ColorAdjustments) {
        mutateState(recordHistory = recordHistory) { state ->
            state.copy(adjustments = transform(state.adjustments))
        }
    }

    fun commitAdjustmentSnapshot(previousAdjustments: ColorAdjustments) {
        val current = _uiState.value.editState
        if (current.adjustments != previousAdjustments) {
            undoStack.addLast(current.copy(adjustments = previousAdjustments))
            if (undoStack.size > 25) undoStack.removeFirst()
            redoStack.clear()
            _uiState.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = false) }
        }
    }

    fun rotate90() {
        mutateState { state ->
            state.copy(rotationDegrees = (state.rotationDegrees + 90) % 360)
        }
    }

    fun toggleFlipHorizontal() {
        mutateState { state ->
            state.copy(flipHorizontal = !state.flipHorizontal)
        }
    }

    fun toggleFlipVertical() {
        mutateState { state ->
            state.copy(flipVertical = !state.flipVertical)
        }
    }

    fun updateStraighten(degrees: Float, recordHistory: Boolean = false) {
        mutateState(recordHistory = recordHistory) { state ->
            state.copy(straightenDegrees = degrees.coerceIn(-45f, 45f))
        }
    }

    fun setAspectRatio(ratio: CropAspectRatio) {
        mutateState { state -> state.copy(aspectRatio = ratio) }
    }

    fun updateTextOverlay(spec: TextOverlaySpec, recordHistory: Boolean = true) {
        mutateState(recordHistory = recordHistory) { state -> state.copy(textOverlay = spec) }
    }

    fun resetAllEdits() {
        mutateState { state ->
            PhotoEditState(sourceUri = state.sourceUri, title = state.title)
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val current = _uiState.value.editState
        val previous = undoStack.removeLast()
        redoStack.addLast(current)
        _uiState.update {
            it.copy(
                editState = previous,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        scheduleRender(immediate = true)
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val current = _uiState.value.editState
        val next = redoStack.removeLast()
        undoStack.addLast(current)
        _uiState.update {
            it.copy(
                editState = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        scheduleRender(immediate = true)
    }

    private fun mutateState(
        recordHistory: Boolean = true,
        transform: (PhotoEditState) -> PhotoEditState
    ) {
        val prev = _uiState.value.editState
        val next = transform(prev)
        if (prev == next) return
        if (recordHistory) {
            undoStack.addLast(prev)
            if (undoStack.size > 25) undoStack.removeFirst()
            redoStack.clear()
        }
        _uiState.update {
            it.copy(
                editState = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        scheduleRender(immediate = false)
    }

    private fun scheduleRender(immediate: Boolean) {
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            if (!immediate) delay(35)
            val snapshot = _uiState.value
            val src = snapshot.sourceBitmap ?: return@launch
            val edited = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                PhotoProcessingEngine.renderEditedBitmap(src, snapshot.editState, includeOverlays = true)
            }
            val origTransformed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                PhotoProcessingEngine.renderEditedBitmap(
                    src,
                    snapshot.editState.copy(
                        adjustments = ColorAdjustments(),
                        textOverlay = TextOverlaySpec()
                    ),
                    includeOverlays = false
                )
            }
            _uiState.update {
                it.copy(
                    previewBitmap = edited,
                    originalTransformedBitmap = origTransformed
                )
            }
        }
    }

    fun saveDraft() {
        viewModelScope.launch {
            val current = _uiState.value
            val savedId = repository.savePhotoProject(current.projectId, current.editState)
            _uiState.update {
                it.copy(
                    projectId = savedId,
                    statusMessage = "Draft saved to Projects"
                )
            }
        }
    }

    fun exportPhoto() {
        if (_uiState.value.isExporting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true, statusMessage = null) }
            val current = _uiState.value
            val savedId = repository.savePhotoProject(current.projectId, current.editState)
            val result = PhotoProcessingEngine.exportToGalleryAndShareCache(
                getApplication(),
                current.editState
            )
            result.fold(
                onSuccess = { exported ->
                    _uiState.update {
                        it.copy(
                            projectId = savedId,
                            isExporting = false,
                            exportedShareUri = exported.shareUri,
                            statusMessage = "Saved to Pictures/ChromaCut"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            projectId = savedId,
                            isExporting = false,
                            statusMessage = "Export failed: ${err.localizedMessage ?: "Unknown error"}"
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
