package com.example.data

import com.example.model.PhotoEditState
import com.example.model.VideoProjectState
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ProjectRepository(private val projectDao: ProjectDao) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val allProjects: Flow<List<ProjectEntity>> = projectDao.getAllProjects()

    suspend fun getProjectById(id: Long): ProjectEntity? = projectDao.getProjectById(id)

    suspend fun savePhotoProject(existingId: Long, state: PhotoEditState): Long {
        val entity = ProjectEntity(
            id = existingId,
            title = state.title,
            type = ProjectType.PHOTO.name,
            thumbnailUri = state.sourceUri,
            serializedState = json.encodeToString(state),
            durationMs = 0L,
            clipCount = 1,
            updatedAt = System.currentTimeMillis()
        )
        return projectDao.upsertProject(entity)
    }

    suspend fun saveVideoProject(existingId: Long, state: VideoProjectState): Long {
        val thumb = state.clips.firstOrNull()?.uriString.orEmpty()
        val entity = ProjectEntity(
            id = existingId,
            title = state.title,
            type = ProjectType.VIDEO.name,
            thumbnailUri = thumb,
            serializedState = json.encodeToString(state),
            durationMs = state.totalDurationMs,
            clipCount = state.clips.size,
            updatedAt = System.currentTimeMillis()
        )
        return projectDao.upsertProject(entity)
    }

    fun decodePhotoState(serialized: String): PhotoEditState? =
        runCatching { json.decodeFromString<PhotoEditState>(serialized) }.getOrNull()

    fun decodeVideoState(serialized: String): VideoProjectState? =
        runCatching { json.decodeFromString<VideoProjectState>(serialized) }.getOrNull()

    suspend fun deleteProject(id: Long) = projectDao.deleteProjectById(id)
}
