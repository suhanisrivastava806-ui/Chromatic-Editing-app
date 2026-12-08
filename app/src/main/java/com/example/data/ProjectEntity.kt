package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ProjectType {
    PHOTO,
    VIDEO
}

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val type: String, // "PHOTO" or "VIDEO"
    val thumbnailUri: String,
    val serializedState: String,
    val durationMs: Long = 0L,
    val clipCount: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
)
