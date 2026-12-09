package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "video_projects")
data class VideoProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val prompt: String,
    val styleName: String,
    val aspectRatioName: String,
    val sceneCount: Int,
    val durationSeconds: Int,
    val videoFilePath: String,
    val thumbnailFilePath: String,
    val hasAudio: Boolean,
    val isSampleAi: Boolean,
    val createdAt: Long = System.currentTimeMillis()
)
