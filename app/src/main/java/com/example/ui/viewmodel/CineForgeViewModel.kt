package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ai.AiVideoRepository
import com.example.data.ai.SampleAiVideoRepository
import com.example.data.local.CineForgeDatabase
import com.example.data.local.VideoProjectEntity
import com.example.data.local.VideoVaultRepository
import com.example.model.AspectRatioOption
import com.example.model.CameraMotion
import com.example.model.StoryboardDraft
import com.example.model.StoryboardScene
import com.example.model.VideoStyle
import com.example.model.VoiceLanguage
import com.example.video.VideoEncoderEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface StudioUiState {
    data object Editing : StudioUiState
    data object GeneratingStoryboard : StudioUiState
    data class Error(val message: String) : StudioUiState
}

sealed interface RenderUiState {
    data object Idle : RenderUiState
    data class Rendering(val progress: Float, val stage: String) : RenderUiState
    data class Completed(val projectId: Long) : RenderUiState
    data class Error(val message: String) : RenderUiState
}

data class StudioFormState(
    val prompt: String = "3D cartoon brave little robot exploring a floating candy island at sunrise",
    val selectedStyle: VideoStyle = VideoStyle.CARTOON_3D,
    val selectedAspectRatio: AspectRatioOption = AspectRatioOption.PORTRAIT_9_16,
    val sceneCount: Int = 4,
    val selectedLanguage: VoiceLanguage = VoiceLanguage.ENGLISH,
    val includeVoiceover: Boolean = true,
    val includeCaptions: Boolean = true,
    val includeMotion: Boolean = true
)

sealed interface UiEvent {
    data class NavigateToStoryboard(val draftTitle: String) : UiEvent
    data class NavigateToPlayer(val projectId: Long) : UiEvent
    data class ShowMessage(val message: String) : UiEvent
    data class ShareVideoIntent(val intent: Intent) : UiEvent
}

class CineForgeViewModel(
    private val aiRepository: AiVideoRepository,
    private val vaultRepository: VideoVaultRepository,
    private val encoderEngine: VideoEncoderEngine
) : ViewModel() {

    val isLiveAiEnabled: Boolean = aiRepository.isLiveAiEnabled

    private val _formState = MutableStateFlow(StudioFormState())
    val formState: StateFlow<StudioFormState> = _formState.asStateFlow()

    private val _studioUiState = MutableStateFlow<StudioUiState>(StudioUiState.Editing)
    val studioUiState: StateFlow<StudioUiState> = _studioUiState.asStateFlow()

    private val _activeDraft = MutableStateFlow<StoryboardDraft?>(null)
    val activeDraft: StateFlow<StoryboardDraft?> = _activeDraft.asStateFlow()

    private val _regeneratingSceneId = MutableStateFlow<String?>(null)
    val regeneratingSceneId: StateFlow<String?> = _regeneratingSceneId.asStateFlow()

    private val _renderUiState = MutableStateFlow<RenderUiState>(RenderUiState.Idle)
    val renderUiState: StateFlow<RenderUiState> = _renderUiState.asStateFlow()

    val vaultProjects: StateFlow<List<VideoProjectEntity>> = vaultRepository.allProjects
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    private val _selectedProject = MutableStateFlow<VideoProjectEntity?>(null)
    val selectedProject: StateFlow<VideoProjectEntity?> = _selectedProject.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>()
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    fun updatePrompt(value: String) {
        _formState.update { it.copy(prompt = value) }
    }

    fun selectStyle(style: VideoStyle) {
        _formState.update { it.copy(selectedStyle = style) }
    }

    fun selectAspectRatio(ratio: AspectRatioOption) {
        _formState.update { it.copy(selectedAspectRatio = ratio) }
    }

    fun updateSceneCount(count: Int) {
        _formState.update { it.copy(sceneCount = count.coerceIn(2, 10)) }
    }

    fun selectLanguage(language: VoiceLanguage) {
        _formState.update { it.copy(selectedLanguage = language) }
    }

    fun toggleVoiceover(enabled: Boolean) {
        _formState.update { it.copy(includeVoiceover = enabled) }
    }

    fun toggleCaptions(enabled: Boolean) {
        _formState.update { it.copy(includeCaptions = enabled) }
    }

    fun toggleMotion(enabled: Boolean) {
        _formState.update { it.copy(includeMotion = enabled) }
    }

    fun clearStudioError() {
        _studioUiState.value = StudioUiState.Editing
    }

    fun resetRenderState() {
        _renderUiState.value = RenderUiState.Idle
    }

    fun generateStoryboard() {
        val form = _formState.value
        if (form.prompt.isBlank()) {
            viewModelScope.launch {
                _events.emit(UiEvent.ShowMessage("Please describe your video idea first."))
            }
            return
        }

        viewModelScope.launch {
            _studioUiState.value = StudioUiState.GeneratingStoryboard
            _renderUiState.value = RenderUiState.Idle
            try {
                val draft = aiRepository.generateStoryboard(
                    prompt = form.prompt,
                    style = form.selectedStyle,
                    aspectRatio = form.selectedAspectRatio,
                    sceneCount = form.sceneCount,
                    language = form.selectedLanguage,
                    includeVoiceover = form.includeVoiceover,
                    includeCaptions = form.includeCaptions,
                    includeMotion = form.includeMotion
                )
                _activeDraft.value = draft
                _studioUiState.value = StudioUiState.Editing
                _events.emit(UiEvent.NavigateToStoryboard(draft.title))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _studioUiState.value = StudioUiState.Error(
                    e.localizedMessage ?: "Storyboard generation failed."
                )
            }
        }
    }

    fun updateDraftTitle(title: String) {
        _activeDraft.update { it?.copy(title = title) }
    }

    fun updateSceneNarration(sceneId: String, narration: String) {
        _activeDraft.update { draft ->
            draft?.copy(
                scenes = draft.scenes.map { scene ->
                    if (scene.id == sceneId) scene.copy(narration = narration) else scene
                }
            )
        }
    }

    fun updateSceneCaption(sceneId: String, caption: String) {
        _activeDraft.update { draft ->
            draft?.copy(
                scenes = draft.scenes.map { scene ->
                    if (scene.id == sceneId) scene.copy(caption = caption) else scene
                }
            )
        }
    }

    fun updateSceneMotion(sceneId: String, motion: CameraMotion) {
        _activeDraft.update { draft ->
            draft?.copy(
                scenes = draft.scenes.map { scene ->
                    if (scene.id == sceneId) scene.copy(cameraMotion = motion) else scene
                }
            )
        }
    }

    fun updateSceneDuration(sceneId: String, durationSeconds: Int) {
        _activeDraft.update { draft ->
            draft?.copy(
                scenes = draft.scenes.map { scene ->
                    if (scene.id == sceneId) {
                        scene.copy(durationSeconds = durationSeconds.coerceIn(2, 8))
                    } else {
                        scene
                    }
                }
            )
        }
    }

    fun regenerateSceneVisual(sceneId: String) {
        val draft = _activeDraft.value ?: return
        val targetScene = draft.scenes.firstOrNull { it.id == sceneId } ?: return
        viewModelScope.launch {
            _regeneratingSceneId.value = sceneId
            try {
                val newPath = aiRepository.generateSceneVisual(
                    scenePrompt = targetScene.visualPrompt,
                    style = draft.style,
                    aspectRatio = draft.aspectRatio,
                    sceneIndex = targetScene.index
                )
                _activeDraft.update { current ->
                    current?.copy(
                        scenes = current.scenes.map { scene ->
                            if (scene.id == sceneId) scene.copy(frameImagePath = newPath) else scene
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Failed to regenerate scene."))
            } finally {
                _regeneratingSceneId.value = null
            }
        }
    }

    fun addExtraScene() {
        val draft = _activeDraft.value ?: return
        val nextIndex = draft.scenes.size
        viewModelScope.launch {
            val newId = UUID.randomUUID().toString()
            _regeneratingSceneId.value = newId
            try {
                val framePath = aiRepository.generateSceneVisual(
                    scenePrompt = "${draft.prompt}, bonus scene ${nextIndex + 1}",
                    style = draft.style,
                    aspectRatio = draft.aspectRatio,
                    sceneIndex = nextIndex
                )
                val newScene = StoryboardScene(
                    id = newId,
                    index = nextIndex,
                    visualPrompt = "[Sample AI] ${draft.style.displayName} bonus shot #${nextIndex + 1}",
                    narration = "Sample AI scene ${nextIndex + 1}: Continuing ${draft.prompt.take(36)}.",
                    caption = "SCENE ${nextIndex + 1}",
                    durationSeconds = 4,
                    cameraMotion = CameraMotion.entries[nextIndex % CameraMotion.entries.size],
                    frameImagePath = framePath,
                    isSampleVisual = true
                )
                _activeDraft.update { current ->
                    current?.copy(scenes = current.scenes + newScene)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Could not add scene."))
            } finally {
                _regeneratingSceneId.value = null
            }
        }
    }

    fun removeScene(sceneId: String) {
        _activeDraft.update { draft ->
            if (draft == null || draft.scenes.size <= 1) {
                draft
            } else {
                val filtered = draft.scenes.filterNot { it.id == sceneId }
                    .mapIndexed { idx, scene -> scene.copy(index = idx) }
                draft.copy(scenes = filtered)
            }
        }
    }

    fun renderDraftToMp4() {
        val draft = _activeDraft.value ?: return
        if (_renderUiState.value is RenderUiState.Rendering) return

        viewModelScope.launch {
            _renderUiState.value = RenderUiState.Rendering(0.02f, "Initializing MP4 encoder…")
            try {
                val result = encoderEngine.renderStoryboardToMp4(draft) { progress, stage ->
                    _renderUiState.value = RenderUiState.Rendering(progress, stage)
                }
                val entity = VideoProjectEntity(
                    title = draft.title.ifBlank { "Untitled CineForge Video" },
                    prompt = draft.prompt,
                    styleName = draft.style.displayName,
                    aspectRatioName = draft.aspectRatio.shortTag,
                    sceneCount = draft.scenes.size,
                    durationSeconds = result.durationSeconds,
                    videoFilePath = result.videoFilePath,
                    thumbnailFilePath = result.thumbnailFilePath,
                    hasAudio = result.hasAudio,
                    isSampleAi = draft.isSampleAi
                )
                val insertedId = vaultRepository.saveRenderedProject(entity)
                _renderUiState.value = RenderUiState.Completed(insertedId)
                _selectedProject.value = vaultRepository.getProject(insertedId)
                _events.emit(UiEvent.NavigateToPlayer(insertedId))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _renderUiState.value = RenderUiState.Error(
                    e.localizedMessage ?: "Video encoding failed on this device."
                )
            }
        }
    }

    fun openProjectInPlayer(projectId: Long) {
        viewModelScope.launch {
            val project = vaultRepository.getProject(projectId)
            _selectedProject.value = project
            if (project != null) {
                _events.emit(UiEvent.NavigateToPlayer(project.id))
            } else {
                _events.emit(UiEvent.ShowMessage("Video could not be found."))
            }
        }
    }

    fun exportProjectToGallery(project: VideoProjectEntity) {
        viewModelScope.launch {
            val res = vaultRepository.exportToDeviceGallery(project)
            res.onSuccess {
                _events.emit(UiEvent.ShowMessage("Saved MP4 to Movies/CineForge in Gallery!"))
            }.onFailure { err ->
                _events.emit(UiEvent.ShowMessage(err.localizedMessage ?: "Gallery export failed."))
            }
        }
    }

    fun shareProject(project: VideoProjectEntity) {
        viewModelScope.launch {
            val uri = vaultRepository.getShareableVideoUri(project.videoFilePath)
            if (uri == null) {
                _events.emit(UiEvent.ShowMessage("MP4 file is missing."))
                return@launch
            }
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, project.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Share CineForge MP4")
            _events.emit(UiEvent.ShareVideoIntent(chooser))
        }
    }

    fun remixProjectInStudio(project: VideoProjectEntity) {
        val matchedStyle = VideoStyle.entries.firstOrNull {
            it.displayName == project.styleName
        } ?: VideoStyle.CARTOON_3D
        val matchedRatio = AspectRatioOption.entries.firstOrNull {
            it.shortTag == project.aspectRatioName
        } ?: AspectRatioOption.PORTRAIT_9_16

        _formState.update {
            it.copy(
                prompt = project.prompt,
                selectedStyle = matchedStyle,
                selectedAspectRatio = matchedRatio,
                sceneCount = project.sceneCount.coerceIn(2, 10)
            )
        }
        viewModelScope.launch {
            _events.emit(UiEvent.ShowMessage("Loaded settings into Studio for remixing!"))
        }
    }

    fun deleteProject(project: VideoProjectEntity) {
        viewModelScope.launch {
            vaultRepository.deleteProject(project)
            if (_selectedProject.value?.id == project.id) {
                _selectedProject.value = null
            }
            _events.emit(UiEvent.ShowMessage("Deleted \"${project.title}\"."))
        }
    }

    companion object {
        fun provideFactory(context: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val appContext = context.applicationContext
                val db = CineForgeDatabase.getInstance(appContext)
                val vaultRepo = VideoVaultRepository(appContext, db.videoProjectDao())
                val aiRepo = SampleAiVideoRepository(appContext)
                val encoder = VideoEncoderEngine(appContext)
                CineForgeViewModel(
                    aiRepository = aiRepo,
                    vaultRepository = vaultRepo,
                    encoderEngine = encoder
                )
            }
        }
    }
}
