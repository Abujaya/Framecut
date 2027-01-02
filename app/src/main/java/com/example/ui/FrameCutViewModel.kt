package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.StoryboardBlueprint
import com.example.ai.StyleDirectorResult
import com.example.ai.VideoAiService
import com.example.ai.computeLocalScene3DAudit
import com.example.ai.computeLocalStoryboardAudit
import com.example.ai.deduplicateErrorMessages
import com.example.ai.isJsonTruncationOrStreamError
import com.example.data.AppDatabase
import com.example.data.CloudProject
import com.example.data.CloudProjectRepository
import com.example.data.ProjectRepository
import com.example.media.ExportOutcome
import com.example.media.Media3BurnInExporter
import com.example.media.ProceduralCartoonRenderer
import com.example.media.RenderedVideoEntry
import com.example.media.RenderedVideoRegistry
import com.example.media.Scene3DMp4Exporter
import com.example.media.StoryboardAudioMixer
import com.example.media.StoryboardMp4Exporter
import com.example.media.VideoMediaHelper
import com.example.ui.auth.CloudSyncUiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.example.model.AiCutSuggestion
import com.example.model.AiLanguage
import com.example.model.AiVoice
import com.example.model.AppTab
import com.example.model.AspectRatioPreset
import com.example.model.AutoProduceMode
import com.example.model.AutoProduceStep
import com.example.model.AutoProduceStepStatus
import com.example.model.CaptionCue
import com.example.model.CaptionPosition
import com.example.model.CaptionStyle
import com.example.model.ClipTransition
import com.example.model.DirectorChatMessage
import com.example.model.EditorTool
import com.example.model.ExportQuality
import com.example.model.FilterPreset
import com.example.model.DirectorVisualStyle
import com.example.model.QualityScorecard
import com.example.model.QuickTemplate
import com.example.model.RobotEngineMode
import com.example.model.RobotMaterial
import com.example.model.RobotMaterialType
import com.example.model.RobotWorkState
import com.example.model.Scene3DPresets
import com.example.model.Scene3DSpec
import com.example.model.VideoClip
import com.example.model.VideoProject
import com.example.model.WatermarkPosition
import com.example.model.buildAutoProduceInitialSteps
import com.example.model.determineRobotPipelineLabel
import com.example.model.promptRequestsNarration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "FrameCutViewModel"

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data class Running(val label: String) : AiTaskState
    data class Success(val message: String) : AiTaskState
    data class Error(val message: String) : AiTaskState
}

sealed interface VoiceoverUiState {
    data object Idle : VoiceoverUiState
    data object Generating : VoiceoverUiState
    data class Ready(val wavPath: String) : VoiceoverUiState
    data class Error(val message: String) : VoiceoverUiState
}

sealed interface BlueprintUiState {
    data object Idle : BlueprintUiState
    data object Generating : BlueprintUiState
    data class Ready(val blueprint: StoryboardBlueprint) : BlueprintUiState
    data class Error(val message: String) : BlueprintUiState
}

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Exporting(val progress: Float, val modeLabel: String) : ExportUiState
    data class Completed(val shareUri: Uri, val savedToGallery: Boolean, val fileName: String) : ExportUiState
    data class Error(val message: String) : ExportUiState
}

sealed interface ShotImageGenState {
    data object Idle : ShotImageGenState
    data object Loading : ShotImageGenState
    data class Ready(val path: String) : ShotImageGenState
    data class Error(val message: String) : ShotImageGenState
}

sealed interface Scene3DUiState {
    data object Idle : Scene3DUiState
    data object Generating : Scene3DUiState
    data class Ready(val spec: Scene3DSpec) : Scene3DUiState
    data class Error(val message: String) : Scene3DUiState
}

sealed interface Scene3DExportState {
    data object Idle : Scene3DExportState
    data class Exporting(val progress: Float, val label: String) : Scene3DExportState
    data class Completed(
        val shareUri: Uri,
        val savedToGallery: Boolean,
        val fileName: String,
        val mimeType: String,
    ) : Scene3DExportState
    data class Error(val message: String) : Scene3DExportState
}

sealed interface AutoProduceUiState {
    data object Idle : AutoProduceUiState
    data class Running(
        val mode: AutoProduceMode,
        val steps: List<AutoProduceStep>,
        val currentLabel: String,
        val progress: Float,
    ) : AutoProduceUiState
    data class Completed2D(
        val projectId: String,
        val projectTitle: String,
        val blueprint: StoryboardBlueprint,
        val scorecard: QualityScorecard,
        val steps: List<AutoProduceStep>,
        val exportUri: Uri? = null,
        val savedToGallery: Boolean = false,
        val exportFileName: String = "",
        val exportError: String? = null,
        val isRenderingMp4: Boolean = false,
        val renderProgress: Float = 0f,
    ) : AutoProduceUiState
    data class Completed3D(
        val spec: Scene3DSpec,
        val scorecard: QualityScorecard,
        val steps: List<AutoProduceStep>,
    ) : AutoProduceUiState
    data class Error(
        val message: String,
        val steps: List<AutoProduceStep>,
    ) : AutoProduceUiState
}

enum class ProjectFilter {
    ALL,
    WITH_VIDEO,
    STORYBOARDS,
}

class FrameCutViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ProjectRepository(AppDatabase.getInstance(application).projectDao())
    private val cloudRepository = CloudProjectRepository(application)
    private val aiService = VideoAiService()

    val projects: StateFlow<List<VideoProject>> = repository.projects
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    private val _activeTab = MutableStateFlow(AppTab.STUDIO)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _projectSearchQuery = MutableStateFlow("")
    val projectSearchQuery: StateFlow<String> = _projectSearchQuery.asStateFlow()

    private val _projectFilter = MutableStateFlow(ProjectFilter.ALL)
    val projectFilter: StateFlow<ProjectFilter> = _projectFilter.asStateFlow()

    private val _currentProject = MutableStateFlow<VideoProject?>(null)
    val currentProject: StateFlow<VideoProject?> = _currentProject.asStateFlow()

    private val _selectedClipIndex = MutableStateFlow(0)
    val selectedClipIndex: StateFlow<Int> = _selectedClipIndex.asStateFlow()

    private val _activeTool = MutableStateFlow(EditorTool.AI)
    val activeTool: StateFlow<EditorTool> = _activeTool.asStateFlow()

    private val _playheadMs = MutableStateFlow(0L)
    val playheadMs: StateFlow<Long> = _playheadMs.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _filmstripFrames = MutableStateFlow<List<Bitmap>>(emptyList())
    val filmstripFrames: StateFlow<List<Bitmap>> = _filmstripFrames.asStateFlow()

    private val _isLoadingFrames = MutableStateFlow(false)
    val isLoadingFrames: StateFlow<Boolean> = _isLoadingFrames.asStateFlow()

    private val _aiTaskState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val aiTaskState: StateFlow<AiTaskState> = _aiTaskState.asStateFlow()

    private val _voiceoverState = MutableStateFlow<VoiceoverUiState>(VoiceoverUiState.Idle)
    val voiceoverState: StateFlow<VoiceoverUiState> = _voiceoverState.asStateFlow()

    private val _lastStyleRecommendation = MutableStateFlow<StyleDirectorResult?>(null)
    val lastStyleRecommendation: StateFlow<StyleDirectorResult?> = _lastStyleRecommendation.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<DirectorChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<DirectorChatMessage>> = _chatMessages.asStateFlow()

    private val _isChatStreaming = MutableStateFlow(false)
    val isChatStreaming: StateFlow<Boolean> = _isChatStreaming.asStateFlow()

    private val _blueprintState = MutableStateFlow<BlueprintUiState>(BlueprintUiState.Idle)
    val blueprintState: StateFlow<BlueprintUiState> = _blueprintState.asStateFlow()

    private val _directorPromptSeed = MutableStateFlow("")
    val directorPromptSeed: StateFlow<String> = _directorPromptSeed.asStateFlow()

    private val _directorStyleSeed = MutableStateFlow<DirectorVisualStyle?>(null)
    val directorStyleSeed: StateFlow<DirectorVisualStyle?> = _directorStyleSeed.asStateFlow()

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()
    private val projectExportCache = mutableMapOf<String, ExportUiState.Completed>()

    private val _renderedVideos = MutableStateFlow<List<RenderedVideoEntry>>(emptyList())
    val renderedVideos: StateFlow<List<RenderedVideoEntry>> = _renderedVideos.asStateFlow()

    private val _shotImageStates = MutableStateFlow<Map<Int, ShotImageGenState>>(emptyMap())
    val shotImageStates: StateFlow<Map<Int, ShotImageGenState>> = _shotImageStates.asStateFlow()

    private val _scene3DState = MutableStateFlow<Scene3DUiState>(Scene3DUiState.Idle)
    val scene3DState: StateFlow<Scene3DUiState> = _scene3DState.asStateFlow()

    private val _scene3DExportState = MutableStateFlow<Scene3DExportState>(Scene3DExportState.Idle)
    val scene3DExportState: StateFlow<Scene3DExportState> = _scene3DExportState.asStateFlow()

    private val _autoProduceState = MutableStateFlow<AutoProduceUiState>(AutoProduceUiState.Idle)
    val autoProduceState: StateFlow<AutoProduceUiState> = _autoProduceState.asStateFlow()

    private val _robotMaterials = MutableStateFlow<List<RobotMaterial>>(emptyList())
    val robotMaterials: StateFlow<List<RobotMaterial>> = _robotMaterials.asStateFlow()

    private val _robotWorkState = MutableStateFlow<RobotWorkState>(RobotWorkState.Idle)
    val robotWorkState: StateFlow<RobotWorkState> = _robotWorkState.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _cloudUser = MutableStateFlow<FirebaseUser?>(runCatching { Firebase.auth.currentUser }.getOrNull())
    val cloudUser: StateFlow<FirebaseUser?> = _cloudUser.asStateFlow()

    private val _cloudProjects = MutableStateFlow<List<CloudProject>>(emptyList())
    val cloudProjects: StateFlow<List<CloudProject>> = _cloudProjects.asStateFlow()

    private val _cloudSyncState = MutableStateFlow<CloudSyncUiState>(CloudSyncUiState.Idle)
    val cloudSyncState: StateFlow<CloudSyncUiState> = _cloudSyncState.asStateFlow()

    private val undoStack = ArrayDeque<VideoProject>()
    private val redoStack = ArrayDeque<VideoProject>()
    private var lastDeletedProject: VideoProject? = null
    private var exportJob: Job? = null
    private var scene3DExportJob: Job? = null
    private var autoProduceJob: Job? = null
    private var robotJob: Job? = null
    private var debouncedSaveJob: Job? = null
    private var cloudObserverJob: Job? = null
    private var lastTrimUndoTimeMs: Long = 0L

    init {
        refreshCloudAuth()
        refreshRenderedVideos()
    }

    fun refreshRenderedVideos() {
        viewModelScope.launch(Dispatchers.IO) {
            _renderedVideos.value = RenderedVideoRegistry.listAllRenderedVideos(getApplication())
        }
    }

    fun deleteRenderedVideo(entry: RenderedVideoEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = RenderedVideoRegistry.deleteRenderedVideo(getApplication(), entry)
            if (ok) {
                if (!entry.projectId.isNullOrBlank()) {
                    val cached = projectExportCache[entry.projectId]
                    if (cached?.fileName == entry.fileName) {
                        projectExportCache.remove(entry.projectId)
                    }
                    if (_currentProject.value?.id == entry.projectId &&
                        (_exportState.value as? ExportUiState.Completed)?.fileName == entry.fileName
                    ) {
                        _exportState.value = ExportUiState.Idle
                    }
                }
                _renderedVideos.value = RenderedVideoRegistry.listAllRenderedVideos(getApplication())
                _toastMessage.value = "Video MP4 dihapus."
            }
        }
    }

    private fun recordCompletedExport(
        projectId: String?,
        title: String,
        outcome: ExportOutcome.VideoSaved,
    ): ExportUiState.Completed {
        val entry = RenderedVideoRegistry.register(
            context = getApplication(),
            projectId = projectId,
            fileName = outcome.fileName,
            title = title,
            savedToGallery = outcome.savedToGallery,
        )
        val completed = ExportUiState.Completed(
            shareUri = entry?.shareUri ?: outcome.shareUri,
            savedToGallery = outcome.savedToGallery,
            fileName = outcome.fileName,
        )
        if (!projectId.isNullOrBlank()) {
            projectExportCache[projectId] = completed
        }
        refreshRenderedVideos()
        return completed
    }

    fun selectTab(tab: AppTab) {
        _activeTab.value = tab
    }

    fun openDirector3D() {
        _directorStyleSeed.value = DirectorVisualStyle.ANIMATION_3D
        _activeTab.value = AppTab.DIRECTOR
    }

    fun openDirectorAutoProduce() {
        _directorStyleSeed.value = DirectorVisualStyle.STORYBOARD_2D
        _activeTab.value = AppTab.DIRECTOR
    }

    fun consumeDirectorStyleSeed(): DirectorVisualStyle? {
        val seed = _directorStyleSeed.value
        _directorStyleSeed.value = null
        return seed
    }

    fun updateSearchQuery(query: String) {
        _projectSearchQuery.value = query
    }

    fun selectProjectFilter(filter: ProjectFilter) {
        _projectFilter.value = filter
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun dismissAiBanner() {
        _aiTaskState.value = AiTaskState.Idle
    }

    fun selectTool(tool: EditorTool) {
        _activeTool.value = tool
    }

    fun consumeDirectorPromptSeed(): String {
        val seed = _directorPromptSeed.value
        _directorPromptSeed.value = ""
        return seed
    }

    fun openDirectorWithTemplate(template: QuickTemplate) {
        _directorPromptSeed.value = template.promptSeed
        _activeTab.value = AppTab.DIRECTOR
    }

    fun importVideoUri(uri: Uri, extraUris: List<Uri> = emptyList()) {
        val context = getApplication<Application>()
        val allUris = listOf(uri) + extraUris
        allUris.forEach { VideoMediaHelper.tryTakePersistablePermission(context, it) }

        viewModelScope.launch {
            val extractedClips = allUris.map { clipUri ->
                val meta = VideoMediaHelper.extractMetadata(context, clipUri)
                VideoClip(
                    uri = clipUri.toString(),
                    title = meta.title,
                    durationMs = meta.durationMs,
                    trimStartMs = 0L,
                    trimEndMs = meta.durationMs,
                    width = meta.width,
                    height = meta.height,
                )
            }
            val first = extractedClips.first()
            val aspect = when {
                first.width > first.height * 1.15f -> AspectRatioPreset.LANDSCAPE_16_9
                first.height > first.width * 1.15f -> AspectRatioPreset.PORTRAIT_9_16
                else -> AspectRatioPreset.SQUARE_1_1
            }
            val projectId = java.util.UUID.randomUUID().toString()
            val thumbPath = VideoMediaHelper.createAndCacheProjectThumbnail(context, projectId, first.uri)
            val project = VideoProject(
                id = projectId,
                title = if (extractedClips.size > 1) "${first.title} (+${extractedClips.size - 1})" else first.title,
                videoUri = first.uri,
                clips = extractedClips,
                thumbnailPath = thumbPath,
                durationMs = first.durationMs,
                width = first.width,
                height = first.height,
                trimStartMs = 0L,
                trimEndMs = first.durationMs,
                aspectRatio = aspect,
            )
            repository.saveProject(project)
            openProject(project)
        }
    }

    fun attachVideoToCurrentProject(uri: Uri) {
        val active = _currentProject.value ?: run {
            importVideoUri(uri)
            return
        }
        val context = getApplication<Application>()
        VideoMediaHelper.tryTakePersistablePermission(context, uri)
        viewModelScope.launch {
            val meta = VideoMediaHelper.extractMetadata(context, uri)
            val clip = VideoClip(
                uri = uri.toString(),
                title = meta.title,
                durationMs = meta.durationMs,
                trimStartMs = 0L,
                trimEndMs = meta.durationMs,
                width = meta.width,
                height = meta.height,
            )
            val thumbPath = VideoMediaHelper.createAndCacheProjectThumbnail(context, active.id, clip.uri)
            val updated = active.copy(
                videoUri = clip.uri,
                clips = listOf(clip),
                thumbnailPath = thumbPath ?: active.thumbnailPath,
                durationMs = meta.durationMs,
                width = meta.width,
                height = meta.height,
                trimStartMs = 0L,
                trimEndMs = meta.durationMs,
            )
            _selectedClipIndex.value = 0
            applyEdit(updated)
            _playheadMs.value = 0L
            loadFilmstrip(clip.uri)
            _toastMessage.value = "Video attached to project."
        }
    }

    fun addClipsToCurrentProject(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val active = _currentProject.value ?: return
        val context = getApplication<Application>()
        uris.forEach { VideoMediaHelper.tryTakePersistablePermission(context, it) }
        viewModelScope.launch {
            val newClips = uris.map { clipUri ->
                val meta = VideoMediaHelper.extractMetadata(context, clipUri)
                VideoClip(
                    uri = clipUri.toString(),
                    title = meta.title,
                    durationMs = meta.durationMs,
                    trimStartMs = 0L,
                    trimEndMs = meta.durationMs,
                    width = meta.width,
                    height = meta.height,
                )
            }
            val merged = active.effectiveClips + newClips
            val thumbPath = active.thumbnailPath
                ?: merged.firstOrNull()?.let {
                    VideoMediaHelper.createAndCacheProjectThumbnail(context, active.id, it.uri)
                }
            val first = merged.first()
            val updated = active.copy(
                videoUri = first.uri,
                clips = merged,
                thumbnailPath = thumbPath,
                durationMs = if (active.effectiveClips.isEmpty()) first.durationMs else active.durationMs,
                trimStartMs = if (active.effectiveClips.isEmpty()) 0L else active.trimStartMs,
                trimEndMs = if (active.effectiveClips.isEmpty()) first.durationMs else active.trimEndMs,
            )
            applyEdit(updated)
            if (active.effectiveClips.isEmpty()) {
                _selectedClipIndex.value = 0
                loadFilmstrip(first.uri)
            }
            _toastMessage.value = "Added ${newClips.size} clip(s) to timeline."
        }
    }

    fun selectClip(index: Int) {
        val project = _currentProject.value ?: return
        val clips = project.effectiveClips
        if (index !in clips.indices) return
        val clip = clips[index]
        _selectedClipIndex.value = index
        _currentProject.value = project.copy(
            videoUri = clip.uri,
            durationMs = clip.durationMs,
            width = clip.width,
            height = clip.height,
            trimStartMs = clip.trimStartMs,
            trimEndMs = clip.trimEndMs,
        )
        _playheadMs.value = clip.trimStartMs
        loadFilmstrip(clip.uri)
    }

    fun moveClipLeft(index: Int) {
        val project = _currentProject.value ?: return
        val clips = project.effectiveClips.toMutableList()
        if (index <= 0 || index >= clips.size) return
        val tmp = clips[index - 1]
        clips[index - 1] = clips[index]
        clips[index] = tmp
        val newSel = when (_selectedClipIndex.value) {
            index -> index - 1
            index - 1 -> index
            else -> _selectedClipIndex.value
        }
        _selectedClipIndex.value = newSel
        val activeClip = clips[newSel]
        applyEdit(
            project.copy(
                clips = clips,
                videoUri = activeClip.uri,
                durationMs = activeClip.durationMs,
                trimStartMs = activeClip.trimStartMs,
                trimEndMs = activeClip.trimEndMs,
            )
        )
    }

    fun moveClipRight(index: Int) {
        val project = _currentProject.value ?: return
        val clips = project.effectiveClips.toMutableList()
        if (index < 0 || index >= clips.lastIndex) return
        val tmp = clips[index + 1]
        clips[index + 1] = clips[index]
        clips[index] = tmp
        val newSel = when (_selectedClipIndex.value) {
            index -> index + 1
            index + 1 -> index
            else -> _selectedClipIndex.value
        }
        _selectedClipIndex.value = newSel
        val activeClip = clips[newSel]
        applyEdit(
            project.copy(
                clips = clips,
                videoUri = activeClip.uri,
                durationMs = activeClip.durationMs,
                trimStartMs = activeClip.trimStartMs,
                trimEndMs = activeClip.trimEndMs,
            )
        )
    }

    fun duplicateClip(index: Int) {
        val project = _currentProject.value ?: return
        val clips = project.effectiveClips.toMutableList()
        if (index !in clips.indices) return
        val copy = clips[index].copy(id = java.util.UUID.randomUUID().toString())
        clips.add(index + 1, copy)
        applyEdit(project.copy(clips = clips))
        _toastMessage.value = "Duplicated clip \"${copy.title}\"."
    }

    fun removeClip(index: Int) {
        val project = _currentProject.value ?: return
        val clips = project.effectiveClips.toMutableList()
        if (clips.size <= 1 || index !in clips.indices) {
            _toastMessage.value = "Keep at least one clip on the timeline."
            return
        }
        val removed = clips.removeAt(index)
        val nextIndex = _selectedClipIndex.value.coerceIn(0, clips.lastIndex)
        _selectedClipIndex.value = nextIndex
        val activeClip = clips[nextIndex]
        applyEdit(
            project.copy(
                clips = clips,
                videoUri = activeClip.uri,
                durationMs = activeClip.durationMs,
                trimStartMs = activeClip.trimStartMs,
                trimEndMs = activeClip.trimEndMs,
            )
        )
        loadFilmstrip(activeClip.uri)
        _toastMessage.value = "Removed \"${removed.title}\"."
    }

    fun advanceToNextClipOrLoop() {
        val project = _currentProject.value ?: return
        val clips = project.effectiveClips
        if (clips.size <= 1) {
            _playheadMs.value = project.trimStartMs
            return
        }
        val nextIndex = (_selectedClipIndex.value + 1) % clips.size
        selectClip(nextIndex)
    }

    fun createProjectFromTemplate(template: QuickTemplate) {
        viewModelScope.launch {
            val project = VideoProject(
                title = template.title,
                templateBackdropResName = if (template.isCityImage) "city" else "nature",
                durationMs = template.defaultDurationMs,
                trimStartMs = 0L,
                trimEndMs = template.defaultDurationMs,
                aspectRatio = template.aspectRatio,
                filterPreset = template.filterPreset,
                brightness = template.filterPreset.defaultBrightness,
                contrast = template.filterPreset.defaultContrast,
                saturation = template.filterPreset.defaultSaturation,
                aiSummary = template.promptSeed,
            )
            repository.saveProject(project)
            openProject(project)
        }
    }

    fun openProject(project: VideoProject) {
        undoStack.clear()
        redoStack.clear()
        syncUndoRedoFlags()
        val firstClip = project.effectiveClips.firstOrNull()
        _selectedClipIndex.value = 0
        _currentProject.value = if (firstClip != null) {
            project.copy(
                videoUri = firstClip.uri,
                durationMs = firstClip.durationMs,
                width = firstClip.width,
                height = firstClip.height,
                trimStartMs = firstClip.trimStartMs,
                trimEndMs = firstClip.trimEndMs,
            )
        } else {
            project
        }
        _playheadMs.value = firstClip?.trimStartMs ?: project.trimStartMs
        _isPlaying.value = false
        _aiTaskState.value = AiTaskState.Idle
        _voiceoverState.value = if (!project.voiceoverPath.isNullOrBlank()) {
            VoiceoverUiState.Ready(project.voiceoverPath)
        } else {
            VoiceoverUiState.Idle
        }
        _lastStyleRecommendation.value = null
        _chatMessages.value = emptyList()
        val cachedExport = projectExportCache[project.id]
            ?: RenderedVideoRegistry.getLatestRecordForProject(getApplication(), project.id)?.let { rec ->
                ExportUiState.Completed(
                    shareUri = rec.shareUri,
                    savedToGallery = rec.savedToGallery,
                    fileName = rec.fileName,
                ).also { projectExportCache[project.id] = it }
            }
        _exportState.value = cachedExport ?: ExportUiState.Idle
        _shotImageStates.value = emptyMap()
        _activeTool.value = EditorTool.AI
        loadFilmstrip(firstClip?.uri ?: project.videoUri)

        // Backfill real cached thumbnail if project has video but no cached thumbnail yet
        val targetUri = firstClip?.uri ?: project.videoUri
        if (!targetUri.isNullOrBlank() && project.thumbnailPath.isNullOrBlank()) {
            viewModelScope.launch {
                val path = VideoMediaHelper.createAndCacheProjectThumbnail(
                    getApplication(),
                    project.id,
                    targetUri,
                )
                if (path != null) {
                    val latest = _currentProject.value
                    if (latest != null && latest.id == project.id) {
                        val updated = latest.copy(thumbnailPath = path)
                        _currentProject.value = updated
                        repository.saveProject(updated)
                    }
                }
            }
        }
    }

    fun closeEditor() {
        _isPlaying.value = false
        debouncedSaveJob?.cancel()
        val project = _currentProject.value
        if (project != null) {
            viewModelScope.launch { repository.saveProject(project) }
        }
        _currentProject.value = null
        clearFilmstrip()
        _exportState.value = ExportUiState.Idle
        _shotImageStates.value = emptyMap()
    }

    private fun loadFilmstrip(videoUri: String?) {
        clearFilmstrip()
        if (videoUri.isNullOrBlank()) return
        val context = getApplication<Application>()
        viewModelScope.launch {
            _isLoadingFrames.value = true
            val thumbs = VideoMediaHelper.extractFilmstripThumbnails(context, videoUri, frameCount = 10)
            _filmstripFrames.value = thumbs
            _isLoadingFrames.value = false
        }
    }

    private fun clearFilmstrip() {
        // Release reference and let GC collect bitmaps safely so Compose never draws a recycled Bitmap.
        _filmstripFrames.value = emptyList()
    }

    fun deleteProject(project: VideoProject) {
        viewModelScope.launch {
            lastDeletedProject = project
            repository.deleteProject(project.id)
            if (_currentProject.value?.id == project.id) {
                closeEditor()
            }
            _toastMessage.value = "Deleted \"${project.title}\""
        }
    }

    fun undoDeleteProject() {
        val deleted = lastDeletedProject ?: return
        lastDeletedProject = null
        viewModelScope.launch {
            repository.saveProject(deleted)
            _toastMessage.value = "Restored \"${deleted.title}\""
        }
    }

    fun duplicateProject(project: VideoProject) {
        viewModelScope.launch {
            repository.duplicateProject(project)
            _toastMessage.value = "Duplicated \"${project.title}\""
        }
    }

    fun renameCurrentProject(newTitle: String) {
        val clean = newTitle.trim().take(60)
        if (clean.isEmpty()) return
        updateProject { it.copy(title = clean) }
    }

    fun setAiLanguage(language: AiLanguage) {
        updateProject { it.copy(aiLanguage = language) }
    }

    fun setVoiceoverVoice(voice: AiVoice) {
        updateProject { it.copy(voiceoverVoice = voice) }
    }

    fun togglePlayPause() {
        val project = _currentProject.value ?: return
        if (!_isPlaying.value && _playheadMs.value >= project.trimEndMs - 150L) {
            _playheadMs.value = project.trimStartMs
        }
        _isPlaying.value = !_isPlaying.value
    }

    fun setPlaying(playing: Boolean) {
        _isPlaying.value = playing
    }

    fun seekTo(ms: Long) {
        val project = _currentProject.value ?: return
        _playheadMs.value = ms.coerceIn(0L, project.durationMs)
    }

    fun jumpToTrimStart() {
        val project = _currentProject.value ?: return
        _playheadMs.value = project.trimStartMs
    }

    fun jumpToTrimEnd() {
        val project = _currentProject.value ?: return
        _playheadMs.value = project.trimEndMs
        _isPlaying.value = false
    }

    fun updateTrimRange(startMs: Long, endMs: Long) {
        val project = _currentProject.value ?: return
        val maxDur = project.durationMs.coerceAtLeast(1_000L)
        val safeStart = startMs.coerceIn(0L, (maxDur - 500L).coerceAtLeast(0L))
        val safeEnd = endMs.coerceIn(safeStart + 500L, maxDur)
        val updatedClips = project.effectiveClips.mapIndexed { idx, clip ->
            if (idx == _selectedClipIndex.value) {
                clip.copy(trimStartMs = safeStart, trimEndMs = safeEnd)
            } else {
                clip
            }
        }
        val now = System.currentTimeMillis()
        val shouldPushUndo = (now - lastTrimUndoTimeMs) > 650L
        lastTrimUndoTimeMs = now
        applyEdit(
            project.copy(
                trimStartMs = safeStart,
                trimEndMs = safeEnd,
                clips = updatedClips,
            ),
            pushUndo = shouldPushUndo,
        )
        if (_playheadMs.value < safeStart || _playheadMs.value > safeEnd) {
            _playheadMs.value = safeStart
        }
    }

    fun setTrimStartToPlayhead() {
        val project = _currentProject.value ?: return
        updateTrimRange(_playheadMs.value, project.trimEndMs)
    }

    fun setTrimEndToPlayhead() {
        val project = _currentProject.value ?: return
        updateTrimRange(project.trimStartMs, _playheadMs.value)
    }

    fun resetTrim() {
        val project = _currentProject.value ?: return
        updateTrimRange(0L, project.durationMs)
    }

    fun splitCaptionOrAddCutAtPlayhead() {
        val project = _currentProject.value ?: return
        val playhead = _playheadMs.value.coerceIn(project.trimStartMs, project.trimEndMs)
        val existingCaption = project.captions.firstOrNull { playhead in (it.startMs + 300L)..(it.endMs - 300L) }
        if (existingCaption != null) {
            val words = existingCaption.text.split(" ").filter { it.isNotBlank() }
            if (words.size >= 2) {
                val mid = words.size / 2
                val first = existingCaption.copy(
                    endMs = playhead,
                    text = words.take(mid).joinToString(" "),
                )
                val second = CaptionCue(
                    startMs = playhead,
                    endMs = existingCaption.endMs,
                    text = words.drop(mid).joinToString(" "),
                    highlight = existingCaption.highlight,
                )
                val updated = (project.captions - existingCaption + first + second).sortedBy { it.startMs }
                updateProject { it.copy(captions = updated) }
                _toastMessage.value = "Split caption at playhead."
                return
            }
        }
        val marker = AiCutSuggestion(
            label = "Marker",
            startMs = playhead,
            endMs = (playhead + 2_500L).coerceAtMost(project.durationMs),
            reason = "Manual cut point",
            energyScore = 7,
        )
        updateProject { it.copy(aiCutSuggestions = (it.aiCutSuggestions + marker).sortedBy { c -> c.startMs }) }
        _toastMessage.value = "Added cut marker at playhead."
    }

    fun applyFilterPreset(preset: FilterPreset) {
        updateProject {
            it.copy(
                filterPreset = preset,
                brightness = preset.defaultBrightness,
                contrast = preset.defaultContrast,
                saturation = preset.defaultSaturation,
            )
        }
    }

    fun updateColorAdjustments(brightness: Float, contrast: Float, saturation: Float) {
        updateProject(pushUndo = false) {
            it.copy(
                brightness = brightness.coerceIn(-0.25f, 0.25f),
                contrast = contrast.coerceIn(0.7f, 1.5f),
                saturation = saturation.coerceIn(0f, 1.7f),
            )
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        updateProject { it.copy(playbackSpeed = speed) }
    }

    fun setVolume(volume: Float) {
        updateProject(pushUndo = false) {
            it.copy(volume = volume.coerceIn(0f, 1f), isMuted = volume <= 0.01f)
        }
    }

    fun toggleMute() {
        updateProject { it.copy(isMuted = !it.isMuted) }
    }

    fun toggleFadeIn() {
        updateProject { it.copy(fadeIn = !it.fadeIn) }
    }

    fun toggleFadeOut() {
        updateProject { it.copy(fadeOut = !it.fadeOut) }
    }

    fun setAspectRatio(ratio: AspectRatioPreset) {
        updateProject { it.copy(aspectRatio = ratio) }
    }

    fun toggleFillFrame() {
        updateProject { it.copy(fillFrame = !it.fillFrame) }
    }

    fun setBgmUri(uri: Uri) {
        val context = getApplication<Application>()
        VideoMediaHelper.tryTakePersistablePermission(context, uri)
        val displayName = VideoMediaHelper.extractAudioDisplayName(context, uri)
        updateProject {
            it.copy(bgmUri = uri.toString(), bgmTitle = displayName)
        }
        _toastMessage.value = "Musik latar ditambahkan: $displayName"
    }

    fun clearBgm() {
        updateProject { it.copy(bgmUri = null, bgmTitle = "") }
    }

    fun setBgmVolume(volume: Float) {
        updateProject(pushUndo = false) {
            it.copy(bgmVolume = volume.coerceIn(0f, 1f))
        }
    }

    fun setVoiceoverVolume(volume: Float) {
        updateProject(pushUndo = false) {
            it.copy(voiceoverVolume = volume.coerceIn(0f, 1.5f))
        }
    }

    fun toggleAutoDuckBgm() {
        updateProject { it.copy(autoDuckBgm = !it.autoDuckBgm) }
    }

    fun setClipTransition(transition: ClipTransition) {
        updateProject { it.copy(clipTransition = transition) }
    }

    fun updateWatermark(text: String, position: WatermarkPosition, opacity: Float) {
        updateProject(pushUndo = false) {
            it.copy(
                watermarkText = text.take(40),
                watermarkPosition = position,
                watermarkOpacity = opacity.coerceIn(0.2f, 1f),
            )
        }
    }

    fun setExportQuality(quality: ExportQuality) {
        updateProject(pushUndo = false) { it.copy(exportQuality = quality) }
    }

    fun saveSrtToDownloads() {
        val project = _currentProject.value ?: return
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                VideoMediaHelper.saveSrtToDownloads(getApplication(), project)
            }
            _toastMessage.value = if (saved != null) {
                "Subtitle tersimpan: $saved"
            } else {
                "Gagal menyimpan ke Downloads — gunakan tombol Share."
            }
        }
    }

    fun saveVoiceoverToDownloads() {
        val project = _currentProject.value ?: return
        val wavPath = project.voiceoverPath ?: return
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                VideoMediaHelper.saveVoiceoverToDownloads(getApplication(), wavPath, project.title)
            }
            _toastMessage.value = if (saved != null) {
                "Voiceover tersimpan: $saved"
            } else {
                "Gagal menyimpan ke Downloads — gunakan tombol Share."
            }
        }
    }

    fun setCaptionStyle(style: CaptionStyle) {
        updateProject { it.copy(captionStyle = style) }
    }

    fun setCaptionPosition(position: CaptionPosition) {
        updateProject { it.copy(captionPosition = position) }
    }

    fun addCaptionAtPlayhead(text: String) {
        val project = _currentProject.value ?: return
        val clean = text.trim()
        if (clean.isEmpty()) return
        val start = _playheadMs.value.coerceIn(0L, (project.durationMs - 500L).coerceAtLeast(0L))
        val end = (start + 2_500L).coerceAtMost(project.durationMs)
        val cue = CaptionCue(startMs = start, endMs = end, text = clean)
        updateProject { it.copy(captions = (it.captions + cue).sortedBy { c -> c.startMs }) }
    }

    fun updateCaption(cue: CaptionCue) {
        val project = _currentProject.value ?: return
        val maxDur = project.durationMs.coerceAtLeast(1_000L)
        val safeStart = cue.startMs.coerceIn(0L, (maxDur - 500L).coerceAtLeast(0L))
        val safeEnd = cue.endMs.coerceIn(safeStart + 500L, maxDur)
        val normalized = cue.copy(startMs = safeStart, endMs = safeEnd, text = cue.text.trim())
        updateProject { p ->
            p.copy(
                captions = p.captions.map { if (it.id == normalized.id) normalized else it }
                    .sortedBy { it.startMs }
            )
        }
        _toastMessage.value = "Caption updated."
    }

    fun deleteCaption(captionId: String) {
        updateProject { project ->
            project.copy(captions = project.captions.filterNot { it.id == captionId })
        }
    }

    fun applyCutSuggestion(cut: AiCutSuggestion) {
        updateTrimRange(cut.startMs, cut.endMs)
        _playheadMs.value = cut.startMs
        _toastMessage.value = "Applied \"${cut.label}\" trim range."
    }

    fun applyStyleRecommendation(rec: StyleDirectorResult) {
        updateProject {
            it.copy(
                filterPreset = rec.filterPreset,
                brightness = rec.brightness,
                contrast = rec.contrast,
                saturation = rec.saturation,
                playbackSpeed = rec.playbackSpeed,
                aspectRatio = rec.aspectRatio,
                musicMood = rec.musicMood,
            )
        }
        _toastMessage.value = "Applied ${rec.filterPreset.label} grade & ${rec.aspectRatio.label}."
    }

    fun undo() {
        val current = _currentProject.value ?: return
        if (undoStack.isEmpty()) return
        val previous = undoStack.removeLast()
        redoStack.addLast(current)
        _selectedClipIndex.value = _selectedClipIndex.value.coerceIn(
            0,
            (previous.effectiveClips.size - 1).coerceAtLeast(0),
        )
        _currentProject.value = previous
        syncUndoRedoFlags()
        viewModelScope.launch { repository.saveProject(previous) }
    }

    fun redo() {
        val current = _currentProject.value ?: return
        if (redoStack.isEmpty()) return
        val next = redoStack.removeLast()
        undoStack.addLast(current)
        _selectedClipIndex.value = _selectedClipIndex.value.coerceIn(
            0,
            (next.effectiveClips.size - 1).coerceAtLeast(0),
        )
        _currentProject.value = next
        syncUndoRedoFlags()
        viewModelScope.launch { repository.saveProject(next) }
    }

    private fun updateProject(pushUndo: Boolean = true, transform: (VideoProject) -> VideoProject) {
        val current = _currentProject.value ?: return
        val next = transform(current)
        if (next == current) return
        applyEdit(next, pushUndo)
    }

    private fun applyEdit(next: VideoProject, pushUndo: Boolean = true) {
        val current = _currentProject.value
        if (pushUndo && current != null) {
            if (undoStack.size >= 25) undoStack.removeFirst()
            undoStack.addLast(current)
            redoStack.clear()
            syncUndoRedoFlags()
        }
        _currentProject.value = next
        debouncedSaveJob?.cancel()
        if (pushUndo) {
            viewModelScope.launch { repository.saveProject(next) }
        } else {
            debouncedSaveJob = viewModelScope.launch {
                kotlinx.coroutines.delay(180L)
                repository.saveProject(next)
            }
        }
    }

    private fun syncUndoRedoFlags() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    private suspend fun extractFramesForAi(project: VideoProject, maxFrames: Int = 5): List<Bitmap> {
        val uri = project.videoUri ?: project.effectiveClips.firstOrNull()?.uri ?: return emptyList()
        return VideoMediaHelper.extractAiKeyframes(
            context = getApplication(),
            uriString = uri,
            trimStartMs = project.trimStartMs,
            trimEndMs = project.trimEndMs,
            maxFrames = maxFrames,
        )
    }

    private fun isAiBusy(): Boolean = _aiTaskState.value is AiTaskState.Running

    private fun formatAiError(e: Exception, fallback: String): String {
        val combined = deduplicateErrorMessages(e).joinToString(" ")
        val lower = combined.lowercase()
        return when {
            "app check" in lower || "attestation" in lower || "permission_denied" in lower || Regex("\\b403\\b").containsMatchIn(lower) ->
                "Akses AI ditolak Firebase App Check (403). Gunakan Release APK (reCAPTCHA), atau jika memakai Debug APK di luar emulator AI Studio, daftarkan debug token di Firebase Console."
            "unauthenticated" in lower || "api key" in lower || Regex("\\b401\\b").containsMatchIn(lower) ->
                "Autentikasi Firebase AI gagal (401). Pastikan konfigurasi google-services.json sudah benar dan aplikasi di-build ulang."
            "not found" in lower || "model" in lower && Regex("\\b404\\b").containsMatchIn(lower) ->
                "Model AI tidak ditemukan (404). Pastikan Firebase AI Logic aktif pada project Firebase ini."
            "invalid_argument" in lower || "invalid argument" in lower || Regex("\\b400\\b").containsMatchIn(lower) ->
                "Permintaan AI ditolak (400): ${combined.take(180)}"
            "unknownhost" in lower || "unable to resolve host" in lower || "failed to connect" in lower || "sockettimeout" in lower || "network" in lower ->
                "Tidak ada koneksi internet atau server AI tidak dapat dijangkau. Periksa jaringan lalu coba lagi."
            "429" in lower || "quota" in lower || "resource_exhausted" in lower || "resource exhausted" in lower ->
                "Kuota AI sedang penuh sementara (429). Tunggu beberapa saat lalu coba lagi."
            "503" in lower || "unavailable" in lower || "overloaded" in lower || "504" in lower ->
                "Server AI sedang sibuk sementara. Silakan coba lagi sebentar."
            "safety" in lower || "blocked" in lower ->
                "Konten diblokir oleh filter keamanan AI. Coba ubah deskripsi atau klip video."
            isJsonTruncationOrStreamError(e) ->
                "Respons server AI terputus sebelum selesai (EOF) setelah dicoba ulang otomatis. Periksa koneksi lalu coba tekan lagi."
            "not valid json" in lower ->
                "Format respons AI belum lengkap. Silakan coba tekan tombol sekali lagi."
            "empty response" in lower || "max_tokens" in lower ->
                "Respons AI kosong atau terpotong (${combined.take(140)}). Silakan coba lagi."
            combined.isNotBlank() -> combined.take(240)
            else -> fallback
        }
    }

    fun runAiAutoEdit() {
        val initialProject = _currentProject.value ?: return
        if (isAiBusy()) return
        viewModelScope.launch {
            var frames: List<Bitmap> = emptyList()
            try {
                _aiTaskState.value = AiTaskState.Running("Menganalisis & mengedit otomatis (${initialProject.aiLanguage.shortLabel})…")
                frames = extractFramesForAi(initialProject, maxFrames = 4)

                val plan = aiService.generateAutoEditPlan(
                    project = initialProject,
                    frames = frames,
                )
                _lastStyleRecommendation.value = plan.style

                val maxDur = initialProject.durationMs.coerceAtLeast(1_000L)
                val bestCut = plan.cuts.maxByOrNull { it.energyScore }
                val rawStart = bestCut?.startMs ?: initialProject.trimStartMs
                val rawEnd = bestCut?.endMs ?: initialProject.trimEndMs
                val trimStart = rawStart.coerceIn(0L, (maxDur - 500L).coerceAtLeast(0L))
                val trimEnd = rawEnd.coerceIn(trimStart + 500L, maxDur)

                val updatedProject = initialProject.copy(
                    aiSummary = plan.summary,
                    aiHook = plan.hook.ifBlank { initialProject.aiHook },
                    aiCutSuggestions = plan.cuts,
                    captions = if (plan.captions.isNotEmpty()) plan.captions else initialProject.captions,
                    trimStartMs = trimStart,
                    trimEndMs = trimEnd,
                    filterPreset = plan.style.filterPreset,
                    brightness = plan.style.brightness,
                    contrast = plan.style.contrast,
                    saturation = plan.style.saturation,
                    playbackSpeed = plan.style.playbackSpeed,
                    aspectRatio = plan.style.aspectRatio,
                    musicMood = plan.style.musicMood,
                    clips = initialProject.effectiveClips.mapIndexed { idx, clip ->
                        if (idx == _selectedClipIndex.value) {
                            clip.copy(trimStartMs = trimStart, trimEndMs = trimEnd)
                        } else clip
                    },
                )
                applyEdit(updatedProject)
                _playheadMs.value = trimStart

                _aiTaskState.value = AiTaskState.Success(
                    "Auto-Edit selesai: ${plan.style.filterPreset.label} · ${plan.style.playbackSpeed}x · ${plan.cuts.size} cut · ${plan.captions.size} subtitle."
                )
                _toastMessage.value = "Auto-Edit AI berhasil diterapkan ke video!"
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI Auto-Edit timed out", e)
                _aiTaskState.value = AiTaskState.Error("Auto-Edit AI kehabisan waktu (timeout). Silakan coba lagi.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Auto-Edit failed", e)
                _aiTaskState.value = AiTaskState.Error(formatAiError(e, "Auto-Edit AI gagal dijalankan."))
            } finally {
                frames.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    fun runAiSmartCuts(goal: String = "Find the strongest hook, highest-energy highlight moments, and tightest trim cuts.") {
        val project = _currentProject.value ?: return
        if (isAiBusy()) return
        viewModelScope.launch {
            _aiTaskState.value = AiTaskState.Running("Analyzing keyframes (${project.aiLanguage.shortLabel})…")
            var frames: List<Bitmap> = emptyList()
            try {
                frames = extractFramesForAi(project, maxFrames = 5)
                val result = aiService.analyzeSmartCuts(project, frames, goal)
                updateProject {
                    it.copy(
                        aiSummary = result.summary,
                        aiHook = result.hook,
                        aiCutSuggestions = result.cuts,
                    )
                }
                _aiTaskState.value = AiTaskState.Success(
                    "Found ${result.cuts.size} smart cuts (${project.aiLanguage.shortLabel}). Tap a cut chip to apply."
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Smart cuts timed out", e)
                _aiTaskState.value = AiTaskState.Error("AI analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Smart cuts failed", e)
                _aiTaskState.value = AiTaskState.Error(formatAiError(e, "Smart cut analysis failed."))
            } finally {
                frames.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    fun runAiAutoCaptions(tone: String = "Punchy, high-retention social style") {
        val project = _currentProject.value ?: return
        if (isAiBusy()) return
        viewModelScope.launch {
            _aiTaskState.value = AiTaskState.Running("Generating ${project.aiLanguage.label} captions…")
            var frames: List<Bitmap> = emptyList()
            try {
                frames = extractFramesForAi(project, maxFrames = 5)
                val result = aiService.generateAutoCaptions(project, frames, tone)
                updateProject {
                    it.copy(
                        aiHook = result.hook.ifBlank { it.aiHook },
                        captions = result.captions,
                    )
                }
                _aiTaskState.value = AiTaskState.Success(
                    "Added ${result.captions.size} synced captions (${project.aiLanguage.shortLabel})."
                )
                _activeTool.value = EditorTool.CAPTIONS
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Auto-captions timed out", e)
                _aiTaskState.value = AiTaskState.Error("Caption generation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Auto-captions failed", e)
                _aiTaskState.value = AiTaskState.Error(formatAiError(e, "Auto-captioning failed."))
            } finally {
                frames.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    fun runAiColorDirector(mood: String = "Modern cinematic contrast with clean skin tones") {
        val project = _currentProject.value ?: return
        if (isAiBusy()) return
        viewModelScope.launch {
            _aiTaskState.value = AiTaskState.Running("Scoring color grade & pacing…")
            var frames: List<Bitmap> = emptyList()
            try {
                frames = extractFramesForAi(project, maxFrames = 4)
                val rec = aiService.recommendColorAndStyle(project, frames, mood)
                _lastStyleRecommendation.value = rec
                _aiTaskState.value = AiTaskState.Success(
                    "Recommended ${rec.filterPreset.label} · ${rec.aspectRatio.label} · ${rec.playbackSpeed}x"
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Color director timed out", e)
                _aiTaskState.value = AiTaskState.Error("Color analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Color director failed", e)
                _aiTaskState.value = AiTaskState.Error(formatAiError(e, "Color director failed."))
            } finally {
                frames.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    fun generateVoiceover(script: String, voice: AiVoice) {
        val project = _currentProject.value ?: return
        if (_voiceoverState.value is VoiceoverUiState.Generating) return
        val clean = script.trim()
        if (clean.isEmpty()) {
            _voiceoverState.value = VoiceoverUiState.Error("Tulis naskah voiceover terlebih dahulu.")
            return
        }
        viewModelScope.launch {
            _voiceoverState.value = VoiceoverUiState.Generating
            try {
                val audio = aiService.generateVoiceoverAudio(clean, voice, project.aiLanguage)
                val wavPath = VideoMediaHelper.saveAudioBytesAsWavFile(
                    context = getApplication(),
                    projectId = project.id,
                    audioBytes = audio.bytes,
                    mimeType = audio.mimeType,
                )
                updateProject {
                    it.copy(
                        voiceoverPath = wavPath,
                        voiceoverScript = clean,
                        voiceoverVoice = voice,
                    )
                }
                _voiceoverState.value = VoiceoverUiState.Ready(wavPath)
                _toastMessage.value = "Voiceover siap diputar & dibagikan!"
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Voiceover TTS timed out", e)
                _voiceoverState.value = VoiceoverUiState.Error("TTS timed out. Silakan coba lagi.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voiceover TTS failed", e)
                _voiceoverState.value = VoiceoverUiState.Error(
                    formatAiError(e, "Voiceover AI gagal dibuat.")
                )
            }
        }
    }

    fun generateFreeVoiceover(script: String, voice: AiVoice) {
        val project = _currentProject.value ?: return
        if (_voiceoverState.value is VoiceoverUiState.Generating) return
        val clean = script.trim()
        if (clean.isEmpty()) {
            _voiceoverState.value = VoiceoverUiState.Error("Tulis naskah voiceover terlebih dahulu.")
            return
        }
        viewModelScope.launch {
            _voiceoverState.value = VoiceoverUiState.Generating
            try {
                val wavFile = StoryboardAudioMixer.synthesizeFreeVoiceoverWav(
                    context = getApplication(),
                    script = clean,
                    language = project.aiLanguage,
                    speechRate = project.playbackSpeed.coerceIn(0.8f, 1.35f),
                )
                if (wavFile != null) {
                    updateProject {
                        it.copy(
                            voiceoverPath = wavFile.absolutePath,
                            voiceoverScript = clean,
                            voiceoverVoice = voice,
                        )
                    }
                    _voiceoverState.value = VoiceoverUiState.Ready(wavFile.absolutePath)
                    _toastMessage.value = "Narator TTS Gratis (0 kuota) siap diputar!"
                } else {
                    _voiceoverState.value = VoiceoverUiState.Error(
                        "TTS perangkat tidak tersedia untuk bahasa ini. Pastikan Google Speech Services terpasang."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Free device TTS failed", e)
                _voiceoverState.value = VoiceoverUiState.Error("Gagal membuat narator gratis di perangkat.")
            }
        }
    }

    fun sendDirectorChatMessage(text: String) {
        val clean = text.trim()
        val project = _currentProject.value ?: return
        if (clean.isEmpty() || _isChatStreaming.value) return

        if (_aiTaskState.value is AiTaskState.Error) {
            _aiTaskState.value = AiTaskState.Idle
        }

        val historySnapshot = _chatMessages.value
        val userMsg = DirectorChatMessage(isUser = true, text = clean)
        val pendingAiMsg = DirectorChatMessage(isUser = false, text = "", isStreaming = true)
        _chatMessages.value = historySnapshot + userMsg + pendingAiMsg
        _isChatStreaming.value = true

        viewModelScope.launch {
            var frames: List<Bitmap> = emptyList()
            try {
                frames = extractFramesForAi(project, maxFrames = 3)
                val finalReply = aiService.streamDirectorChat(
                    project = project,
                    frames = frames,
                    history = historySnapshot,
                    userMessage = clean,
                    onDelta = { partial ->
                        _chatMessages.value = _chatMessages.value.map { msg ->
                            if (msg.id == pendingAiMsg.id) msg.copy(text = partial, isStreaming = true) else msg
                        }
                    },
                )
                _chatMessages.value = _chatMessages.value.map { msg ->
                    if (msg.id == pendingAiMsg.id) {
                        msg.copy(
                            text = finalReply.ifBlank { "No response returned. Try rephrasing your editing note." },
                            isStreaming = false,
                        )
                    } else msg
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Director chat timed out", e)
                _chatMessages.value = _chatMessages.value.filterNot { it.id == pendingAiMsg.id }
                _aiTaskState.value = AiTaskState.Error("Director response timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Director chat failed", e)
                _chatMessages.value = _chatMessages.value.filterNot { it.id == pendingAiMsg.id }
                _aiTaskState.value = AiTaskState.Error(formatAiError(e, "AI Director request failed."))
            } finally {
                _isChatStreaming.value = false
                frames.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    fun generateStoryboardBlueprint(
        topic: String,
        format: String,
        targetSeconds: Int,
        tone: String,
        language: AiLanguage,
    ) {
        val clean = topic.trim()
        if (clean.isEmpty()) {
            _blueprintState.value = BlueprintUiState.Error("Describe your video concept first.")
            return
        }
        viewModelScope.launch {
            _blueprintState.value = BlueprintUiState.Generating
            try {
                val blueprint = aiService.generateStoryboardBlueprint(clean, format, targetSeconds, tone, language)
                _blueprintState.value = BlueprintUiState.Ready(blueprint)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Blueprint timed out", e)
                _blueprintState.value = BlueprintUiState.Error("Generation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Blueprint generation failed", e)
                _blueprintState.value = BlueprintUiState.Error(formatAiError(e, "Could not generate blueprint."))
            }
        }
    }

    fun generateScene3D(
        topic: String,
        targetSeconds: Int,
        aspectRatio: AspectRatioPreset,
        tone: String,
        language: AiLanguage,
    ) {
        val clean = topic.trim()
        if (clean.isEmpty()) {
            _scene3DState.value = Scene3DUiState.Error("Tulis ide animasi 3D terlebih dahulu.")
            return
        }
        viewModelScope.launch {
            _scene3DExportState.value = Scene3DExportState.Idle
            _scene3DState.value = Scene3DUiState.Generating
            try {
                val spec = aiService.generateScene3DSpec(
                    topic = clean,
                    targetSeconds = targetSeconds,
                    aspectRatio = aspectRatio,
                    tone = tone,
                    language = language,
                )
                _scene3DState.value = Scene3DUiState.Ready(spec)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "3D scene generation timed out", e)
                _scene3DState.value = Scene3DUiState.Error("Pembuatan adegan 3D kehabisan waktu. Silakan coba lagi.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "3D scene generation failed", e)
                _scene3DState.value = Scene3DUiState.Error(formatAiError(e, "Gagal merancang skenario animasi 3D."))
            }
        }
    }

    fun loadScene3DPreset(
        presetId: String,
        targetSeconds: Int,
        aspectRatio: AspectRatioPreset,
    ) {
        val spec = Scene3DPresets.buildById(
            id = presetId,
            durationMs = targetSeconds.coerceIn(8, 45) * 1000L,
            aspectRatio = aspectRatio,
        ) ?: return
        _scene3DExportState.value = Scene3DExportState.Idle
        _scene3DState.value = Scene3DUiState.Ready(spec)
        _toastMessage.value = "Preset 3D '${spec.title}' dimuat (Gratis & Offline)!"
    }

    fun updateScene3DExportProgress(progress: Float, label: String) {
        _scene3DExportState.value = Scene3DExportState.Exporting(progress.coerceIn(0f, 1f), label)
    }

    fun setScene3DExportError(message: String) {
        _scene3DExportState.value = Scene3DExportState.Error(message)
    }

    fun resetScene3DExportState() {
        _scene3DExportState.value = Scene3DExportState.Idle
    }

    fun cancelScene3DExport() {
        scene3DExportJob?.cancel()
        scene3DExportJob = null
        _scene3DExportState.value = Scene3DExportState.Idle
        _toastMessage.value = "Export 3D dibatalkan."
    }

    fun saveScene3DRecordedFileToGallery(
        recordedFile: java.io.File,
        title: String,
        rawMimeType: String,
    ) {
        val context = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val cleanMime = if ("mp4" in rawMimeType.lowercase()) "video/mp4" else "video/webm"
                val ext = if (cleanMime == "video/mp4") "mp4" else "webm"
                val safeBase = title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "framecut_3d" }
                val fileName = "${safeBase}_3d_${System.currentTimeMillis()}.$ext"
                val saved = VideoMediaHelper.saveVideoFileWithMimeToGallery(context, recordedFile, fileName, cleanMime)
                val shareUri = androidx.core.content.FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    recordedFile,
                )
                _scene3DExportState.value = Scene3DExportState.Completed(
                    shareUri = shareUri,
                    savedToGallery = saved,
                    fileName = fileName,
                    mimeType = cleanMime,
                )
                _toastMessage.value = if (saved) "Video 3D tersimpan di Galeri (Movies/FrameCut)!" else "Video 3D siap dibagikan!"
            } catch (e: Exception) {
                Log.e(TAG, "Failed saving 3D WebM recording", e)
                _scene3DExportState.value = Scene3DExportState.Error(e.localizedMessage ?: "Gagal menyimpan video 3D ke galeri.")
            }
        }
    }

    fun exportScene3DMp4(
        spec: Scene3DSpec,
        language: AiLanguage,
        fetchFrameBitmap: suspend (timeMs: Long) -> Bitmap?,
        onCompleteUi: () -> Unit,
    ) {
        scene3DExportJob?.cancel()
        scene3DExportJob = viewModelScope.launch {
            _scene3DExportState.value = Scene3DExportState.Exporting(0.03f, "Menyiapkan render 3D MP4 8 Mbps…")
            try {
                when (val outcome = Scene3DMp4Exporter.exportScene3DMp4(
                    context = getApplication(),
                    spec = spec,
                    language = language,
                    fetchFrameBitmap = fetchFrameBitmap,
                ) { p, label ->
                    _scene3DExportState.value = Scene3DExportState.Exporting(p, label)
                }) {
                    is ExportOutcome.VideoSaved -> {
                        val completed = recordCompletedExport(
                            projectId = null,
                            title = spec.title,
                            outcome = outcome,
                        )
                        _scene3DExportState.value = Scene3DExportState.Completed(
                            shareUri = completed.shareUri,
                            savedToGallery = completed.savedToGallery,
                            fileName = completed.fileName,
                            mimeType = "video/mp4",
                        )
                        _toastMessage.value = if (outcome.savedToGallery) {
                            "Video 3D MP4 8 Mbps tersimpan di Galeri!"
                        } else {
                            "Video 3D MP4 siap dibagikan!"
                        }
                    }
                    is ExportOutcome.Error -> {
                        _scene3DExportState.value = Scene3DExportState.Error(outcome.message)
                    }
                }
            } catch (e: CancellationException) {
                _scene3DExportState.value = Scene3DExportState.Idle
                throw e
            } finally {
                onCompleteUi()
            }
        }
    }

    fun openBlueprintInEditor(blueprint: StoryboardBlueprint, language: AiLanguage) {
        viewModelScope.launch {
            val backdrop = if (blueprint.filterPreset == FilterPreset.CINEMATIC || blueprint.filterPreset == FilterPreset.WARM_FILM) {
                "nature"
            } else {
                "city"
            }
            val voiceScript = blueprint.shots.mapNotNull { it.voiceover.takeIf(String::isNotBlank) }.joinToString(" ")
            val project = VideoProject(
                title = blueprint.title,
                templateBackdropResName = backdrop,
                durationMs = blueprint.durationMs,
                trimStartMs = 0L,
                trimEndMs = blueprint.durationMs,
                aspectRatio = blueprint.aspectRatio,
                filterPreset = blueprint.filterPreset,
                brightness = blueprint.filterPreset.defaultBrightness,
                contrast = blueprint.filterPreset.defaultContrast,
                saturation = blueprint.filterPreset.defaultSaturation,
                captions = blueprint.captions,
                storyboardShots = blueprint.shots,
                aiSummary = blueprint.summary,
                aiHook = blueprint.hook,
                musicMood = blueprint.musicMood,
                aiLanguage = language,
                voiceoverScript = voiceScript,
            )
            repository.saveProject(project)
            openProject(project)
        }
    }

    fun cancelAutoProduce() {
        autoProduceJob?.cancel()
        autoProduceJob = null
        _autoProduceState.value = AutoProduceUiState.Idle
        _toastMessage.value = "Produksi otomatis dibatalkan."
    }

    fun resetAutoProduce() {
        _autoProduceState.value = AutoProduceUiState.Idle
    }

    fun openAutoProducedProject(projectId: String) {
        viewModelScope.launch {
            val found = projects.value.firstOrNull { it.id == projectId }
                ?: repository.getProject(projectId)
            if (found != null) {
                openProject(found)
            } else {
                _toastMessage.value = "Proyek tidak ditemukan."
            }
        }
    }

    fun renderMp4ForAutoProducedProject(projectId: String) {
        val current = _autoProduceState.value as? AutoProduceUiState.Completed2D ?: return
        if (current.projectId != projectId || current.isRenderingMp4) return
        viewModelScope.launch {
            val project = projects.value.firstOrNull { it.id == projectId }
                ?: repository.getProject(projectId)
            if (project == null) {
                _toastMessage.value = "Proyek tidak ditemukan."
                return@launch
            }
            _autoProduceState.value = current.copy(
                isRenderingMp4 = true,
                renderProgress = 0.05f,
                exportError = null,
            )
            when (val outcome = StoryboardMp4Exporter.exportAnimatedStoryboardMp4(
                context = getApplication(),
                project = project,
            ) { p, _ ->
                val latest = _autoProduceState.value as? AutoProduceUiState.Completed2D
                if (latest != null && latest.projectId == projectId) {
                    _autoProduceState.value = latest.copy(
                        isRenderingMp4 = true,
                        renderProgress = p.coerceIn(0f, 1f),
                    )
                }
            }) {
                is ExportOutcome.VideoSaved -> {
                    val completed = recordCompletedExport(
                        projectId = projectId,
                        title = project.title,
                        outcome = outcome,
                    )
                    val latest = _autoProduceState.value as? AutoProduceUiState.Completed2D
                    if (latest != null && latest.projectId == projectId) {
                        _autoProduceState.value = latest.copy(
                            exportUri = completed.shareUri,
                            savedToGallery = completed.savedToGallery,
                            exportFileName = completed.fileName,
                            exportError = null,
                            isRenderingMp4 = false,
                            renderProgress = 1f,
                        )
                    }
                    _toastMessage.value = if (outcome.savedToGallery) {
                        "Video MP4 siap diputar & tersimpan di Galeri HP."
                    } else {
                        "Video MP4 siap diputar!"
                    }
                }
                is ExportOutcome.Error -> {
                    val latest = _autoProduceState.value as? AutoProduceUiState.Completed2D
                    if (latest != null && latest.projectId == projectId) {
                        _autoProduceState.value = latest.copy(
                            exportError = outcome.message,
                            isRenderingMp4 = false,
                            renderProgress = 0f,
                        )
                    }
                    _toastMessage.value = "Render MP4 gagal: ${outcome.message}"
                }
            }
        }
    }

    fun runOnePromptAutoProduce(
        topic: String,
        mode: AutoProduceMode,
        format: String,
        targetSeconds: Int,
        aspectRatio3D: AspectRatioPreset,
        tone: String,
        language: AiLanguage,
        autoExportMp4: Boolean,
    ) {
        val clean = topic.trim()
        if (clean.isEmpty()) {
            _autoProduceState.value = AutoProduceUiState.Error(
                message = "Tulis 1 ide video terlebih dahulu.",
                steps = emptyList(),
            )
            return
        }
        autoProduceJob?.cancel()
        val is3D = mode == AutoProduceMode.ANIMATION_3D_PRO
        var steps = buildAutoProduceInitialSteps(is3D = is3D, autoExportMp4 = autoExportMp4)

        fun updateStep(id: String, status: AutoProduceStepStatus, detail: String? = null) {
            steps = steps.map { step ->
                if (step.id == id) step.copy(status = status, detail = detail ?: step.detail) else step
            }
        }

        fun emitRunning(label: String, progress: Float) {
            _autoProduceState.value = AutoProduceUiState.Running(
                mode = mode,
                steps = steps,
                currentLabel = label,
                progress = progress.coerceIn(0f, 1f),
            )
        }

        autoProduceJob = viewModelScope.launch {
            try {
                if (is3D) {
                    // Stage 1: Draft 3D world
                    updateStep("draft", AutoProduceStepStatus.RUNNING, "Merancang dunia 3D Three.js…")
                    emitRunning("Tahap 1/4: Menyusun objek & kamera 3D…", 0.14f)
                    val draft3D = aiService.generateScene3DSpec(
                        topic = clean,
                        targetSeconds = targetSeconds,
                        aspectRatio = aspectRatio3D,
                        tone = tone,
                        language = language,
                    )
                    updateStep("draft", AutoProduceStepStatus.DONE, "${draft3D.objects.size} objek & ${draft3D.particles.size} efek partikel")

                    // Stage 2: Real AI Critic & Polish -> 10/10
                    updateStep("polish", AutoProduceStepStatus.RUNNING, "Meningkatkan pencahayaan, kamera & punchline…")
                    emitRunning("Tahap 2/4: AI Critic memoles adegan 3D → 10/10…", 0.45f)
                    val polished3D = try {
                        aiService.auditAndPolishScene3DTo10(draft3D, clean, tone, language)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "3D AI polish pass failed transiently; keeping real AI draft", e)
                        com.example.ai.PolishedScene3DResult(
                            spec = draft3D,
                            scorecard = computeLocalScene3DAudit(draft3D),
                        )
                    }
                    updateStep(
                        "polish",
                        AutoProduceStepStatus.DONE,
                        "Skor ${String.format(java.util.Locale.US, "%.1f", polished3D.scorecard.overallScore)}/10",
                    )

                    // Stage 3 & 4: Prepare live Three.js preview + narration
                    updateStep("visual", AutoProduceStepStatus.DONE, "Siap render WebGL 60 FPS")
                    updateStep("audio", AutoProduceStepStatus.DONE, "${polished3D.spec.subtitles.size} narasi + mood ${polished3D.spec.soundMood.label}")
                    updateStep("master", AutoProduceStepStatus.DONE, "Preview 3D interaktif aktif")
                    _scene3DExportState.value = Scene3DExportState.Idle
                    _scene3DState.value = Scene3DUiState.Ready(polished3D.spec)
                    _autoProduceState.value = AutoProduceUiState.Completed3D(
                        spec = polished3D.spec,
                        scorecard = polished3D.scorecard,
                        steps = steps,
                    )
                    _toastMessage.value = "Video 3D '${polished3D.spec.title}' siap! Skor ${String.format(java.util.Locale.US, "%.1f", polished3D.scorecard.overallScore)}/10"
                } else {
                    // Stage 1: AI Storyboard Draft
                    updateStep("draft", AutoProduceStepStatus.RUNNING, "Menyusun hook, shotlist & subtitle…")
                    emitRunning("Tahap 1/5: Menulis naskah & storyboard…", 0.12f)
                    val draftBp = aiService.generateStoryboardBlueprint(clean, format, targetSeconds, tone, language)
                    updateStep("draft", AutoProduceStepStatus.DONE, "${draftBp.shots.size} shot · ${draftBp.captions.size} subtitle")

                    // Stage 2: Real AI Critic & Polish -> 10/10
                    updateStep("polish", AutoProduceStepStatus.RUNNING, "AI Critic menaikkan hook, ritme & visual…")
                    emitRunning("Tahap 2/5: Audit & poles kualitas → 10/10…", 0.30f)
                    val polished = try {
                        aiService.polishStoryboardTo10(draftBp, clean, format, tone, language)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Storyboard AI polish pass failed transiently; keeping real AI draft", e)
                        com.example.ai.PolishedStoryboardResult(
                            blueprint = draftBp,
                            scorecard = computeLocalStoryboardAudit(draftBp),
                        )
                    }
                    val finalBp = polished.blueprint
                    updateStep(
                        "polish",
                        AutoProduceStepStatus.DONE,
                        "Skor ${String.format(java.util.Locale.US, "%.1f", polished.scorecard.overallScore)}/10",
                    )

                    // Stage 3: Auto-render upgraded thematic cartoon artwork for EVERY shot (0 cost!)
                    updateStep("visual", AutoProduceStepStatus.RUNNING, "Menggambar 0/${finalBp.shots.size} adegan HD…")
                    emitRunning("Tahap 3/5: Menggambar semua ilustrasi adegan (gratis)…", 0.48f)
                    val projectId = java.util.UUID.randomUUID().toString()
                    val context = getApplication<Application>()
                    val illustratedShots = finalBp.shots.mapIndexed { idx, shot ->
                        val bmp = withContext(Dispatchers.Default) {
                            ProceduralCartoonRenderer.renderShotIllustration(
                                shot = shot,
                                projectTitle = finalBp.title,
                                aspectRatio = finalBp.aspectRatio,
                                shortDim = 720,
                            )
                        }
                        val path = VideoMediaHelper.saveShotIllustrationBitmap(
                            context = context,
                            projectId = projectId,
                            shotIndex = shot.index,
                            bitmap = bmp,
                        )
                        if (!bmp.isRecycled) bmp.recycle()
                        val progressFrac = 0.48f + ((idx + 1).toFloat() / finalBp.shots.size.coerceAtLeast(1)) * 0.22f
                        updateStep("visual", AutoProduceStepStatus.RUNNING, "Menggambar ${idx + 1}/${finalBp.shots.size} adegan HD…")
                        emitRunning("Tahap 3/5: Ilustrasi Shot ${idx + 1}/${finalBp.shots.size} selesai", progressFrac)
                        shot.copy(imagePath = path)
                    }
                    updateStep("visual", AutoProduceStepStatus.DONE, "${illustratedShots.size} ilustrasi tematik HD selesai")

                    // Stage 4: Free Device TTS Narration (0 API cost)
                    updateStep("audio", AutoProduceStepStatus.RUNNING, "Merekam suara narator gratis (${language.shortLabel})…")
                    emitRunning("Tahap 4/5: Menyiapkan narator gratis & musik latar…", 0.76f)
                    val voiceScript = illustratedShots
                        .mapNotNull { it.voiceover.takeIf(String::isNotBlank) }
                        .joinToString(" ")
                        .ifBlank { finalBp.hook }
                    val voiceWav = if (voiceScript.isNotBlank()) {
                        runCatching {
                            StoryboardAudioMixer.synthesizeFreeVoiceoverWav(
                                context = context,
                                script = voiceScript,
                                language = language,
                                speechRate = 1.02f,
                            )
                        }.getOrNull()
                    } else null
                    if (voiceWav != null) {
                        updateStep("audio", AutoProduceStepStatus.DONE, "TTS gratis + musik auto-ducking siap")
                    } else {
                        updateStep("audio", AutoProduceStepStatus.SKIPPED, "Musik latar & SFX siap (TTS perangkat tidak aktif)")
                    }

                    // Stage 5: Finalize mastering, style match & save to Room DB
                    updateStep("master", AutoProduceStepStatus.RUNNING, "Menyimpan proyek siap tayang…")
                    emitRunning("Tahap 5: Color grade, caption & simpan proyek…", 0.86f)
                    val autoCaptionStyle = when {
                        tone.contains("Cinematic", ignoreCase = true) -> CaptionStyle.CINEMA
                        tone.contains("Minimal", ignoreCase = true) || tone.contains("Educational", ignoreCase = true) -> CaptionStyle.MINIMAL
                        else -> CaptionStyle.BOLD_POP
                    }
                    val backdrop = if (finalBp.filterPreset == FilterPreset.CINEMATIC || finalBp.filterPreset == FilterPreset.WARM_FILM) {
                        "nature"
                    } else {
                        "city"
                    }
                    val finalProject = VideoProject(
                        id = projectId,
                        title = finalBp.title,
                        thumbnailPath = illustratedShots.firstOrNull()?.imagePath,
                        templateBackdropResName = backdrop,
                        durationMs = finalBp.durationMs,
                        trimStartMs = 0L,
                        trimEndMs = finalBp.durationMs,
                        aspectRatio = finalBp.aspectRatio,
                        filterPreset = finalBp.filterPreset,
                        brightness = finalBp.filterPreset.defaultBrightness,
                        contrast = finalBp.filterPreset.defaultContrast,
                        saturation = finalBp.filterPreset.defaultSaturation,
                        captionStyle = autoCaptionStyle,
                        captionPosition = CaptionPosition.BOTTOM,
                        captions = finalBp.captions,
                        storyboardShots = illustratedShots,
                        aiSummary = finalBp.summary,
                        aiHook = finalBp.hook,
                        musicMood = finalBp.musicMood,
                        aiLanguage = language,
                        voiceoverPath = voiceWav?.absolutePath,
                        voiceoverScript = voiceScript,
                        bgmVolume = 0.28f,
                        autoDuckBgm = true,
                        exportQuality = ExportQuality.HD_720P,
                    )
                    repository.saveProject(finalProject)
                    _blueprintState.value = BlueprintUiState.Ready(finalBp.copy(shots = illustratedShots))
                    updateStep("master", AutoProduceStepStatus.DONE, "${finalBp.filterPreset.label} · ${autoCaptionStyle.label}")

                    var exportUri: Uri? = null
                    var savedToGallery = false
                    var exportFileName = ""
                    var exportError: String? = null

                    // Optional Stage 6: Auto-Render MP4 straight to Gallery!
                    if (autoExportMp4) {
                        updateStep("export", AutoProduceStepStatus.RUNNING, "Merender MP4 24 FPS + musik…")
                        emitRunning("Tahap 6: Render MP4 ke Galeri HP…", 0.90f)
                        when (val outcome = StoryboardMp4Exporter.exportAnimatedStoryboardMp4(
                            context = context,
                            project = finalProject,
                        ) { p, label ->
                            updateStep("export", AutoProduceStepStatus.RUNNING, label)
                            emitRunning(label, 0.88f + p * 0.12f)
                        }) {
                            is ExportOutcome.VideoSaved -> {
                                val completed = recordCompletedExport(
                                    projectId = finalProject.id,
                                    title = finalProject.title,
                                    outcome = outcome,
                                )
                                exportUri = completed.shareUri
                                savedToGallery = completed.savedToGallery
                                exportFileName = completed.fileName
                                updateStep(
                                    "export",
                                    AutoProduceStepStatus.DONE,
                                    if (savedToGallery) "Tersimpan di Movies/FrameCut" else "Siap diputar & dibagikan",
                                )
                            }
                            is ExportOutcome.Error -> {
                                exportError = outcome.message
                                updateStep("export", AutoProduceStepStatus.FAILED, outcome.message)
                            }
                        }
                    }

                    _autoProduceState.value = AutoProduceUiState.Completed2D(
                        projectId = finalProject.id,
                        projectTitle = finalProject.title,
                        blueprint = finalBp.copy(shots = illustratedShots),
                        scorecard = polished.scorecard,
                        steps = steps,
                        exportUri = exportUri,
                        savedToGallery = savedToGallery,
                        exportFileName = exportFileName,
                        exportError = exportError,
                    )
                    _toastMessage.value = if (exportUri != null) {
                        if (savedToGallery) "Selesai! Video MP4 siap diputar & tersimpan di Galeri."
                        else "Selesai! Video MP4 siap diputar."
                    } else if (exportError != null) {
                        "Proyek siap, tapi render MP4 gagal: $exportError"
                    } else {
                        "Produksi otomatis selesai! Skor ${String.format(java.util.Locale.US, "%.1f", polished.scorecard.overallScore)}/10"
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Auto-Produce timed out", e)
                _autoProduceState.value = AutoProduceUiState.Error(
                    message = "Proses otomatis kehabisan waktu (timeout). Silakan coba tekan ulang.",
                    steps = steps,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Auto-Produce failed", e)
                _autoProduceState.value = AutoProduceUiState.Error(
                    message = formatAiError(e, "Gagal menjalankan produksi otomatis."),
                    steps = steps,
                )
            }
        }
    }

    fun generateShotCartoonImage(shotIndex: Int) {
        val project = _currentProject.value ?: return
        val shot = project.storyboardShots.firstOrNull { it.index == shotIndex } ?: return
        if (_shotImageStates.value[shotIndex] is ShotImageGenState.Loading) return

        viewModelScope.launch {
            _shotImageStates.value = _shotImageStates.value + (shotIndex to ShotImageGenState.Loading)
            try {
                val bitmap = withContext(Dispatchers.Default) {
                    ProceduralCartoonRenderer.renderShotIllustration(
                        shot = shot,
                        projectTitle = project.title,
                        aspectRatio = project.aspectRatio,
                        shortDim = 720,
                    )
                }
                val savedPath = VideoMediaHelper.saveShotIllustrationBitmap(
                    context = getApplication(),
                    projectId = project.id,
                    shotIndex = shot.index,
                    bitmap = bitmap,
                )
                if (!bitmap.isRecycled) bitmap.recycle()
                updateProject { current ->
                    current.copy(
                        storyboardShots = current.storyboardShots.map { item ->
                            if (item.index == shotIndex) item.copy(imagePath = savedPath) else item
                        }
                    )
                }
                _shotImageStates.value = _shotImageStates.value + (shotIndex to ShotImageGenState.Ready(savedPath))
                _toastMessage.value = "Kartun gratis Shot $shotIndex siap (0 biaya)!"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Shot $shotIndex free cartoon generation failed", e)
                _shotImageStates.value = _shotImageStates.value + (
                    shotIndex to ShotImageGenState.Error("Gagal menggambar ilustrasi kartun shot.")
                )
            }
        }
    }

    private var batchCartoonJob: Job? = null

    fun generateAllShotCartoonImages() {
        if (batchCartoonJob?.isActive == true) return
        val project = _currentProject.value ?: return
        if (project.storyboardShots.isEmpty()) return
        val projectId = project.id
        val projectTitle = project.title
        val aspectRatio = project.aspectRatio
        val snapshotShots = project.storyboardShots
        batchCartoonJob = viewModelScope.launch {
            try {
                val generatedPaths = mutableMapOf<Int, String>()
                val newStates = _shotImageStates.value.toMutableMap()
                for (shot in snapshotShots) {
                    newStates[shot.index] = ShotImageGenState.Loading
                    _shotImageStates.value = newStates.toMap()
                    val bitmap = withContext(Dispatchers.Default) {
                        ProceduralCartoonRenderer.renderShotIllustration(
                            shot = shot,
                            projectTitle = projectTitle,
                            aspectRatio = aspectRatio,
                            shortDim = 720,
                        )
                    }
                    val savedPath = VideoMediaHelper.saveShotIllustrationBitmap(
                        context = getApplication(),
                        projectId = projectId,
                        shotIndex = shot.index,
                        bitmap = bitmap,
                    )
                    if (!bitmap.isRecycled) bitmap.recycle()
                    generatedPaths[shot.index] = savedPath
                    newStates[shot.index] = ShotImageGenState.Ready(savedPath)
                    _shotImageStates.value = newStates.toMap()
                }
                updateProject { current ->
                    if (current.id != projectId) current
                    else current.copy(
                        storyboardShots = current.storyboardShots.map { item ->
                            val path = generatedPaths[item.index]
                            if (path != null) item.copy(imagePath = path) else item
                        }
                    )
                }
                _toastMessage.value = "Semua ${generatedPaths.size} ilustrasi kartun gratis selesai!"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Batch cartoon generation failed", e)
                _toastMessage.value = "Gagal membuat sebagian ilustrasi kartun."
            }
        }
    }

    fun attachShotPhotoUri(shotIndex: Int, uri: Uri) {
        val project = _currentProject.value ?: return
        val projectId = project.id
        viewModelScope.launch {
            try {
                val context = getApplication<Application>()
                val bitmap = withContext(Dispatchers.IO) {
                    VideoMediaHelper.decodeSampledBitmapFromUri(context, uri, maxDimension = 1280)
                } ?: run {
                    _toastMessage.value = "Gagal membaca gambar dari galeri."
                    return@launch
                }
                val savedPath = VideoMediaHelper.saveShotIllustrationBitmap(
                    context = context,
                    projectId = projectId,
                    shotIndex = shotIndex,
                    bitmap = bitmap,
                )
                if (!bitmap.isRecycled) bitmap.recycle()
                updateProject { current ->
                    if (current.id != projectId) current
                    else current.copy(
                        storyboardShots = current.storyboardShots.map { item ->
                            if (item.index == shotIndex) item.copy(imagePath = savedPath) else item
                        }
                    )
                }
                _shotImageStates.value = _shotImageStates.value + (shotIndex to ShotImageGenState.Ready(savedPath))
                _toastMessage.value = "Foto galeri dipasang ke Shot $shotIndex!"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Attach shot photo failed", e)
                _toastMessage.value = "Gagal memuat gambar galeri."
            }
        }
    }

    fun exportAnimatedStoryboardMp4() {
        val project = _currentProject.value ?: return
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _exportState.value = ExportUiState.Exporting(
                0.03f,
                "Menyiapkan animasi, TTS & SFX…",
            )
            try {
                when (val outcome = StoryboardMp4Exporter.exportAnimatedStoryboardMp4(
                    context = getApplication(),
                    project = project,
                ) { progress, label ->
                    _exportState.value = ExportUiState.Exporting(progress, label)
                }) {
                    is ExportOutcome.VideoSaved -> {
                        val completed = recordCompletedExport(
                            projectId = project.id,
                            title = project.title,
                            outcome = outcome,
                        )
                        _exportState.value = completed
                    }
                    is ExportOutcome.Error -> {
                        _exportState.value = ExportUiState.Error(outcome.message)
                    }
                }
            } catch (e: CancellationException) {
                _exportState.value = ExportUiState.Idle
                throw e
            }
        }
    }

    fun exportBurnInMp4() {
        val project = _currentProject.value ?: return
        if (!project.hasVideo) {
            exportAnimatedStoryboardMp4()
            return
        }
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _exportState.value = ExportUiState.Exporting(
                0.03f,
                "Rendering ${project.exportQuality.label} MP4 (Media3)…",
            )
            try {
                when (val outcome = Media3BurnInExporter.exportBurnInMp4(getApplication(), project) { p ->
                    _exportState.value = ExportUiState.Exporting(
                        p,
                        "Rendering ${project.exportQuality.label} MP4 (Media3)…",
                    )
                }) {
                    is ExportOutcome.VideoSaved -> {
                        val completed = recordCompletedExport(
                            projectId = project.id,
                            title = project.title,
                            outcome = outcome,
                        )
                        _exportState.value = completed
                    }
                    is ExportOutcome.Error -> {
                        _exportState.value = ExportUiState.Error(outcome.message)
                    }
                }
            } catch (e: CancellationException) {
                _exportState.value = ExportUiState.Idle
                throw e
            }
        }
    }

    fun exportLosslessTrim() {
        val project = _currentProject.value ?: return
        if (!project.hasVideo) {
            _exportState.value = ExportUiState.Error("Attach a video clip first to export an MP4.")
            return
        }
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _exportState.value = ExportUiState.Exporting(0.05f, "Fast lossless trim…")
            try {
                when (val outcome = VideoMediaHelper.exportTrimmedVideoLossless(
                    getApplication(),
                    project,
                    selectedClipIndex = _selectedClipIndex.value,
                ) { p ->
                    _exportState.value = ExportUiState.Exporting(p, "Fast lossless trim…")
                }) {
                    is ExportOutcome.VideoSaved -> {
                        val completed = recordCompletedExport(
                            projectId = project.id,
                            title = project.title,
                            outcome = outcome,
                        )
                        _exportState.value = completed
                    }
                    is ExportOutcome.Error -> {
                        _exportState.value = ExportUiState.Error(outcome.message)
                    }
                }
            } catch (e: CancellationException) {
                _exportState.value = ExportUiState.Idle
                throw e
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        exportJob = null
        _exportState.value = ExportUiState.Idle
        _toastMessage.value = "Render dibatalkan."
    }

    fun resetExportState() {
        _exportState.value = ExportUiState.Idle
    }

    fun refreshCloudAuth() {
        val user = runCatching { Firebase.auth.currentUser }.getOrNull()
        _cloudUser.value = user
        cloudObserverJob?.cancel()
        cloudObserverJob = null
        if (user == null || user.uid.isBlank()) {
            _cloudProjects.value = emptyList()
            _cloudSyncState.value = CloudSyncUiState.Idle
            return
        }
        cloudObserverJob = viewModelScope.launch {
            cloudRepository.observeCloudProjects()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    _cloudSyncState.value = CloudSyncUiState.Error(
                        rootError.message ?: "Gagal membaca proyek cloud."
                    )
                }
                .collect { items ->
                    _cloudProjects.value = items
                }
        }
    }

    fun prepareForCloudSignOut() {
        cloudObserverJob?.cancel()
        cloudObserverJob = null
        _cloudProjects.value = emptyList()
        _cloudSyncState.value = CloudSyncUiState.Idle
    }

    fun backupAllProjectsToCloud() {
        val user = runCatching { Firebase.auth.currentUser }.getOrNull()
        if (user == null || user.uid.isBlank()) {
            _cloudSyncState.value = CloudSyncUiState.Error("Silakan masuk dengan Google terlebih dahulu.")
            return
        }
        val localList = projects.value
        if (localList.isEmpty()) {
            _cloudSyncState.value = CloudSyncUiState.Error("Belum ada proyek lokal untuk dibackup.")
            return
        }
        viewModelScope.launch {
            _cloudSyncState.value = CloudSyncUiState.Syncing("Menyimpan ${localList.size} proyek ke cloud…")
            var successCount = 0
            var firstError: String? = null
            for (proj in localList) {
                val res = cloudRepository.upsertProject(proj)
                if (res.isSuccess) {
                    successCount++
                } else if (firstError == null) {
                    firstError = res.exceptionOrNull()?.localizedMessage ?: "Gagal backup proyek."
                }
            }
            if (successCount == localList.size) {
                _cloudSyncState.value = CloudSyncUiState.Success("Berhasil backup $successCount proyek ke cloud.")
                _toastMessage.value = "Backup cloud selesai ($successCount proyek)."
            } else {
                _cloudSyncState.value = CloudSyncUiState.Error(
                    "Backup selesai sebagian ($successCount/${localList.size}): ${firstError.orEmpty()}"
                )
            }
        }
    }

    fun restoreProjectsFromCloud() {
        val cloudList = _cloudProjects.value
        if (cloudList.isEmpty()) {
            _cloudSyncState.value = CloudSyncUiState.Error("Belum ada proyek tersimpan di cloud.")
            return
        }
        viewModelScope.launch {
            _cloudSyncState.value = CloudSyncUiState.Syncing("Memulihkan ${cloudList.size} proyek dari cloud…")
            var restored = 0
            for (cp in cloudList) {
                val local = cp.toLocalVideoProject()
                val existing = projects.value.firstOrNull { it.id == local.id }
                val merged = if (existing != null) {
                    local.copy(
                        videoUri = existing.videoUri,
                        clips = existing.clips,
                        thumbnailPath = existing.thumbnailPath,
                        bgmUri = existing.bgmUri,
                        bgmTitle = existing.bgmTitle,
                        voiceoverPath = existing.voiceoverPath,
                    )
                } else {
                    local
                }
                repository.saveProject(merged)
                restored++
            }
            _cloudSyncState.value = CloudSyncUiState.Success("Berhasil memulihkan $restored proyek dari cloud.")
            _toastMessage.value = "Restore selesai ($restored proyek)."
        }
    }

    fun addRobotPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val existingUris = _robotMaterials.value.map { it.uri.toString() }.toSet()
            val added = uris.filterNot { it.toString() in existingUris }.mapIndexed { idx, uri ->
                VideoMediaHelper.tryTakePersistablePermission(app, uri)
                val name = VideoMediaHelper.extractAudioDisplayName(app, uri)
                    .takeIf { it != "Background Music" }
                    ?: "Foto ${_robotMaterials.value.size + idx + 1}"
                RobotMaterial(
                    uri = uri,
                    type = RobotMaterialType.PHOTO,
                    displayName = name,
                )
            }
            if (added.isNotEmpty()) {
                _robotMaterials.value = (_robotMaterials.value + added).take(8)
                _toastMessage.value = "${added.size} foto ditambahkan ke Robot AI."
            }
        }
    }

    fun addRobotVideos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val existingUris = _robotMaterials.value.map { it.uri.toString() }.toSet()
            val added = uris.filterNot { it.toString() in existingUris }.mapIndexed { idx, uri ->
                VideoMediaHelper.tryTakePersistablePermission(app, uri)
                val meta = VideoMediaHelper.extractMetadata(app, uri)
                RobotMaterial(
                    uri = uri,
                    type = RobotMaterialType.VIDEO,
                    displayName = meta.title.ifBlank { "Video ${_robotMaterials.value.size + idx + 1}" },
                )
            }
            if (added.isNotEmpty()) {
                _robotMaterials.value = (_robotMaterials.value + added).take(8)
                _toastMessage.value = "${added.size} video ditambahkan ke Robot AI."
            }
        }
    }

    fun removeRobotMaterial(id: String) {
        _robotMaterials.value = _robotMaterials.value.filterNot { it.id == id }
    }

    fun clearRobotMaterials() {
        _robotMaterials.value = emptyList()
    }

    fun resetRobotWork() {
        _robotWorkState.value = RobotWorkState.Idle
    }

    fun cancelRobotWork() {
        robotJob?.cancel()
        robotJob = null
        _robotWorkState.value = RobotWorkState.Idle
        _toastMessage.value = "Pekerjaan Robot dibatalkan."
    }

    fun saveRenderedVideoToGalleryAgain(fileName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication<Application>()
            val file = java.io.File(RenderedVideoRegistry.getRenderedDir(app), fileName)
            if (!file.exists()) {
                _toastMessage.value = "File MP4 tidak ditemukan."
                return@launch
            }
            val saved = VideoMediaHelper.saveFileToGallery(app, file, fileName)
            if (saved) {
                val latest = _robotWorkState.value as? RobotWorkState.Done
                if (latest != null && latest.fileName == fileName) {
                    _robotWorkState.value = latest.copy(savedToGallery = true)
                }
                _toastMessage.value = "Video tersimpan di Galeri (Movies/FrameCut)!"
            } else {
                _toastMessage.value = "Gagal menyimpan ke Galeri. Coba tombol Bagikan."
            }
        }
    }

    fun executeRobotEditor(
        prompt: String,
        aspectRatio: AspectRatioPreset = AspectRatioPreset.PORTRAIT_9_16,
        targetSeconds: Int = 20,
        quality: ExportQuality = ExportQuality.HD_720P,
        mode: RobotEngineMode = RobotEngineMode.AUTO,
    ) {
        val cleanPrompt = prompt.trim()
        val materials = _robotMaterials.value
        val photos = materials.filter { it.type == RobotMaterialType.PHOTO }
        val videos = materials.filter { it.type == RobotMaterialType.VIDEO }

        if (cleanPrompt.isEmpty() && materials.isEmpty()) {
            _robotWorkState.value = RobotWorkState.Error(
                "Tulis perintah (prompt) atau tambahkan foto/video terlebih dahulu."
            )
            return
        }

        val effectivePrompt = cleanPrompt.ifBlank {
            when {
                videos.isNotEmpty() -> "Edit video ini menjadi sinematik, hook kuat di 3 detik pertama, warna tajam, dan subtitle Bahasa Indonesia yang jelas."
                photos.isNotEmpty() -> "Gabungkan foto-foto ini menjadi video cerita sinematik yang rapi dengan gerak kamera halus, warna serasi, dan subtitle Bahasa Indonesia."
                else -> "Buat video pendek menarik yang jelas dan sinematik."
            }
        }

        // Hand off cleanly to the existing 3D Three.js WebGL studio when user picks 3D mode.
        if (mode == RobotEngineMode.ANIMATION_3D) {
            _directorPromptSeed.value = effectivePrompt
            openDirector3D()
            _toastMessage.value = "Dialihkan ke Studio 3D AI."
            return
        }

        robotJob?.cancel()
        val pipelineLabel = determineRobotPipelineLabel(photos.size, videos.size, mode)

        robotJob = viewModelScope.launch {
            val app = getApplication<Application>()
            val language = AiLanguage.INDONESIAN
            try {
                when {
                    // CASE 1: Real user video(s) attached -> AI Vision Auto-Edit + Media3 MP4 Render
                    videos.isNotEmpty() -> {
                        val totalSteps = 4
                        _robotWorkState.value = RobotWorkState.Working(
                            progress = 0.12f,
                            stepLabel = "Membaca bahan video…",
                            stepIndex = 1,
                            totalSteps = totalSteps,
                            detail = "${videos.size} video siap diolah",
                        )
                        val clips = videos.mapIndexed { idx, mat ->
                            val meta = VideoMediaHelper.extractMetadata(app, mat.uri)
                            VideoClip(
                                uri = mat.uri.toString(),
                                title = meta.title.ifBlank { "Klip ${idx + 1}" },
                                durationMs = meta.durationMs,
                                trimStartMs = 0L,
                                trimEndMs = meta.durationMs,
                                width = meta.width,
                                height = meta.height,
                            )
                        }
                        val firstClip = clips.first()
                        val projectId = java.util.UUID.randomUUID().toString()
                        val thumbPath = VideoMediaHelper.createAndCacheProjectThumbnail(app, projectId, firstClip.uri)
                        val baseTitle = cleanPrompt.take(36).trim().ifBlank { firstClip.title }
                        var workingProject = VideoProject(
                            id = projectId,
                            title = baseTitle,
                            videoUri = firstClip.uri,
                            clips = clips,
                            thumbnailPath = thumbPath,
                            durationMs = firstClip.durationMs,
                            width = firstClip.width,
                            height = firstClip.height,
                            trimStartMs = 0L,
                            trimEndMs = firstClip.durationMs,
                            aspectRatio = aspectRatio,
                            exportQuality = quality,
                            aiLanguage = language,
                        )

                        _robotWorkState.value = RobotWorkState.Working(
                            progress = 0.34f,
                            stepLabel = "Robot AI menganalisis & memilih editan terbaik…",
                            stepIndex = 2,
                            totalSteps = totalSteps,
                            detail = "Sesuai prompt kamu",
                        )
                        val frames = extractFramesForAi(workingProject, maxFrames = 4)
                        val plan = try {
                            aiService.generateAutoEditPlan(
                                project = workingProject,
                                frames = frames,
                                goal = effectivePrompt,
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "AI auto-edit failed transiently; applying smart fallback", e)
                            null
                        } finally {
                            frames.forEach { if (!it.isRecycled) it.recycle() }
                        }

                        if (plan != null) {
                            workingProject = workingProject.copy(
                                filterPreset = plan.style.filterPreset,
                                brightness = plan.style.brightness,
                                contrast = plan.style.contrast,
                                saturation = plan.style.saturation,
                                playbackSpeed = plan.style.playbackSpeed,
                                aspectRatio = aspectRatio,
                                musicMood = plan.style.musicMood,
                                aiSummary = plan.summary,
                                aiHook = plan.hook,
                                aiCutSuggestions = plan.cuts,
                                captions = plan.captions,
                                captionStyle = CaptionStyle.BOLD_POP,
                                captionPosition = CaptionPosition.BOTTOM,
                            )
                        }

                        val wantsVoice = promptRequestsNarration(effectivePrompt) && workingProject.aiHook.isNotBlank()
                        if (wantsVoice) {
                            _robotWorkState.value = RobotWorkState.Working(
                                progress = 0.56f,
                                stepLabel = "Membuat suara narator Bahasa Indonesia…",
                                stepIndex = 3,
                                totalSteps = totalSteps,
                                detail = "Suara gratis dari perangkat",
                            )
                            val script = listOf(workingProject.aiHook, workingProject.aiSummary)
                                .filter { it.isNotBlank() }
                                .joinToString(". ")
                            val voiceWav = runCatching {
                                StoryboardAudioMixer.synthesizeFreeVoiceoverWav(app, script, language, 1.02f)
                            }.getOrNull()
                            if (voiceWav != null) {
                                workingProject = workingProject.copy(
                                    voiceoverPath = voiceWav.absolutePath,
                                    voiceoverScript = script,
                                )
                            }
                        }

                        repository.saveProject(workingProject)

                        _robotWorkState.value = RobotWorkState.Working(
                            progress = 0.68f,
                            stepLabel = "Merender video MP4 (${quality.label})…",
                            stepIndex = 4,
                            totalSteps = totalSteps,
                            detail = "Menerapkan filter, subtitle & audio",
                        )
                        val outcome = Media3BurnInExporter.exportBurnInMp4(app, workingProject) { p ->
                            _robotWorkState.value = RobotWorkState.Working(
                                progress = 0.65f + p * 0.34f,
                                stepLabel = "Merender video MP4 (${quality.label})…",
                                stepIndex = 4,
                                totalSteps = totalSteps,
                                detail = "${(p * 100).toInt()}% selesai",
                            )
                        }
                        when (outcome) {
                            is ExportOutcome.VideoSaved -> {
                                val completed = recordCompletedExport(workingProject.id, workingProject.title, outcome)
                                _robotWorkState.value = RobotWorkState.Done(
                                    projectId = workingProject.id,
                                    title = workingProject.title,
                                    summary = workingProject.aiSummary.ifBlank {
                                        "Filter ${workingProject.filterPreset.label} + ${workingProject.captions.size} subtitle diterapkan."
                                    },
                                    exportUri = completed.shareUri,
                                    fileName = completed.fileName,
                                    savedToGallery = completed.savedToGallery,
                                    pipelineLabel = pipelineLabel,
                                    usedPrompt = effectivePrompt,
                                )
                                _toastMessage.value = "Berhasil! Video MP4 siap diputar & disimpan."
                            }
                            is ExportOutcome.Error -> {
                                _robotWorkState.value = RobotWorkState.Done(
                                    projectId = workingProject.id,
                                    title = workingProject.title,
                                    summary = workingProject.aiSummary.ifBlank { "Editan siap dibuka di editor." },
                                    exportUri = null,
                                    fileName = "",
                                    savedToGallery = false,
                                    pipelineLabel = pipelineLabel,
                                    exportError = outcome.message,
                                    usedPrompt = effectivePrompt,
                                )
                            }
                        }
                    }

                    // CASE 2 & 3: Real user photo(s) attached OR prompt-only -> Storyboard + TTS + Music + MP4
                    else -> {
                        val hasPhotos = photos.isNotEmpty()
                        val totalSteps = 5
                        val projectId = java.util.UUID.randomUUID().toString()
                        val savedPhotoPaths = if (hasPhotos) {
                            _robotWorkState.value = RobotWorkState.Working(
                                progress = 0.10f,
                                stepLabel = "Menyiapkan ${photos.size} foto kamu…",
                                stepIndex = 1,
                                totalSteps = totalSteps,
                                detail = "Mengoptimalkan resolusi HD",
                            )
                            photos.mapIndexedNotNull { idx, mat ->
                                val bmp = withContext(Dispatchers.IO) {
                                    VideoMediaHelper.decodeSampledBitmapFromUri(app, mat.uri, 1280)
                                } ?: return@mapIndexedNotNull null
                                val path = VideoMediaHelper.saveShotIllustrationBitmap(app, projectId, idx + 1, bmp)
                                if (!bmp.isRecycled) bmp.recycle()
                                path
                            }
                        } else {
                            emptyList()
                        }

                        _robotWorkState.value = RobotWorkState.Working(
                            progress = 0.24f,
                            stepLabel = "Robot AI menyusun alur, naskah & subtitle…",
                            stepIndex = 2,
                            totalSteps = totalSteps,
                            detail = if (savedPhotoPaths.isNotEmpty()) "${savedPhotoPaths.size} foto dijadikan adegan" else "Merancang konsep terbaik",
                        )
                        val formatLabel = when (aspectRatio) {
                            AspectRatioPreset.LANDSCAPE_16_9 -> "YouTube Vlog"
                            AspectRatioPreset.SQUARE_1_1 -> "Product Ad"
                            else -> "Reel / Short"
                        }
                        val draftBp = aiService.generateStoryboardBlueprint(
                            topic = effectivePrompt,
                            format = formatLabel,
                            targetSeconds = targetSeconds,
                            tone = "Cinematic",
                            language = language,
                        )
                        val polished = try {
                            aiService.polishStoryboardTo10(draftBp, effectivePrompt, formatLabel, "Cinematic", language)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "Polish pass fallback to draft", e)
                            com.example.ai.PolishedStoryboardResult(
                                blueprint = draftBp,
                                scorecard = computeLocalStoryboardAudit(draftBp),
                            )
                        }
                        val finalBp = polished.blueprint

                        _robotWorkState.value = RobotWorkState.Working(
                            progress = 0.48f,
                            stepLabel = if (savedPhotoPaths.isNotEmpty()) "Menata foto asli & efek kamera…" else "Menggambar adegan animasi HD…",
                            stepIndex = 3,
                            totalSteps = totalSteps,
                            detail = "Skor rancangan ${String.format(java.util.Locale.US, "%.1f", polished.scorecard.overallScore)}/10",
                        )
                        val visualShots = finalBp.shots.mapIndexed { idx, shot ->
                            if (savedPhotoPaths.isNotEmpty()) {
                                shot.copy(imagePath = savedPhotoPaths[idx % savedPhotoPaths.size])
                            } else {
                                val bmp = withContext(Dispatchers.Default) {
                                    ProceduralCartoonRenderer.renderShotIllustration(
                                        shot = shot,
                                        projectTitle = finalBp.title,
                                        aspectRatio = aspectRatio,
                                        shortDim = quality.shortDim,
                                    )
                                }
                                val path = VideoMediaHelper.saveShotIllustrationBitmap(app, projectId, shot.index, bmp)
                                if (!bmp.isRecycled) bmp.recycle()
                                shot.copy(imagePath = path)
                            }
                        }

                        _robotWorkState.value = RobotWorkState.Working(
                            progress = 0.68f,
                            stepLabel = "Menyiapkan suara narator & musik…",
                            stepIndex = 4,
                            totalSteps = totalSteps,
                            detail = "Gratis tanpa watermark",
                        )
                        val voiceScript = visualShots
                            .mapNotNull { it.voiceover.takeIf(String::isNotBlank) }
                            .joinToString(" ")
                            .ifBlank { finalBp.hook }
                        val voiceWav = if (voiceScript.isNotBlank()) {
                            runCatching {
                                StoryboardAudioMixer.synthesizeFreeVoiceoverWav(app, voiceScript, language, 1.02f)
                            }.getOrNull()
                        } else null

                        val finalProject = VideoProject(
                            id = projectId,
                            title = finalBp.title,
                            thumbnailPath = visualShots.firstOrNull()?.imagePath,
                            templateBackdropResName = if (finalBp.filterPreset == FilterPreset.WARM_FILM) "nature" else "city",
                            durationMs = finalBp.durationMs,
                            trimStartMs = 0L,
                            trimEndMs = finalBp.durationMs,
                            aspectRatio = aspectRatio,
                            filterPreset = finalBp.filterPreset,
                            brightness = finalBp.filterPreset.defaultBrightness,
                            contrast = finalBp.filterPreset.defaultContrast,
                            saturation = finalBp.filterPreset.defaultSaturation,
                            captionStyle = CaptionStyle.BOLD_POP,
                            captionPosition = CaptionPosition.BOTTOM,
                            captions = finalBp.captions,
                            storyboardShots = visualShots,
                            aiSummary = finalBp.summary,
                            aiHook = finalBp.hook,
                            musicMood = finalBp.musicMood,
                            aiLanguage = language,
                            voiceoverPath = voiceWav?.absolutePath,
                            voiceoverScript = voiceScript,
                            bgmVolume = 0.28f,
                            autoDuckBgm = true,
                            exportQuality = quality,
                        )
                        repository.saveProject(finalProject)

                        _robotWorkState.value = RobotWorkState.Working(
                            progress = 0.78f,
                            stepLabel = "Merender video MP4 (${quality.label})…",
                            stepIndex = 5,
                            totalSteps = totalSteps,
                            detail = "Menggabungkan visual, subtitle, narasi & musik",
                        )
                        val outcome = StoryboardMp4Exporter.exportAnimatedStoryboardMp4(app, finalProject) { p, label ->
                            _robotWorkState.value = RobotWorkState.Working(
                                progress = 0.76f + p * 0.23f,
                                stepLabel = label.ifBlank { "Merender video MP4…" },
                                stepIndex = 5,
                                totalSteps = totalSteps,
                                detail = "${(p * 100).toInt()}% selesai",
                            )
                        }
                        when (outcome) {
                            is ExportOutcome.VideoSaved -> {
                                val completed = recordCompletedExport(finalProject.id, finalProject.title, outcome)
                                _robotWorkState.value = RobotWorkState.Done(
                                    projectId = finalProject.id,
                                    title = finalProject.title,
                                    summary = finalProject.aiSummary.ifBlank { finalBp.hook },
                                    exportUri = completed.shareUri,
                                    fileName = completed.fileName,
                                    savedToGallery = completed.savedToGallery,
                                    pipelineLabel = pipelineLabel,
                                    qualityScore = polished.scorecard.overallScore,
                                    usedPrompt = effectivePrompt,
                                )
                                _toastMessage.value = "Berhasil! Video MP4 siap diputar & disimpan."
                            }
                            is ExportOutcome.Error -> {
                                _robotWorkState.value = RobotWorkState.Done(
                                    projectId = finalProject.id,
                                    title = finalProject.title,
                                    summary = finalProject.aiSummary,
                                    exportUri = null,
                                    fileName = "",
                                    savedToGallery = false,
                                    pipelineLabel = pipelineLabel,
                                    qualityScore = polished.scorecard.overallScore,
                                    exportError = outcome.message,
                                    usedPrompt = effectivePrompt,
                                )
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Robot editor execution failed", e)
                _robotWorkState.value = RobotWorkState.Error(
                    formatAiError(e, "Terjadi kendala saat Robot mengerjakan video. Coba tekan ulang.")
                )
            }
        }
    }

    override fun onCleared() {
        exportJob?.cancel()
        scene3DExportJob?.cancel()
        autoProduceJob?.cancel()
        robotJob?.cancel()
        debouncedSaveJob?.cancel()
        cloudObserverJob?.cancel()
        clearFilmstrip()
        super.onCleared()
    }
}
