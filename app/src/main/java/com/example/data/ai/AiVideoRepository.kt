package com.example.data.ai

import com.example.model.AspectRatioOption
import com.example.model.StoryboardDraft
import com.example.model.VideoStyle
import com.example.model.VoiceLanguage

/**
 * Single abstraction for all generative AI video storyboard and scene visual calls.
 * Currently backed by [SampleAiVideoRepository] because Firebase AI Logic is not enabled.
 */
interface AiVideoRepository {
    val isLiveAiEnabled: Boolean

    suspend fun generateStoryboard(
        prompt: String,
        style: VideoStyle,
        aspectRatio: AspectRatioOption,
        sceneCount: Int,
        language: VoiceLanguage,
        includeVoiceover: Boolean,
        includeCaptions: Boolean,
        includeMotion: Boolean
    ): StoryboardDraft

    suspend fun generateSceneVisual(
        scenePrompt: String,
        style: VideoStyle,
        aspectRatio: AspectRatioOption,
        sceneIndex: Int
    ): String
}
