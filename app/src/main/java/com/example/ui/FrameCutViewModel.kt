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
import com.example.data.AppDatabase
import com.example.data.ProjectRepository
import com.example.media.ExportOutcome
import com.example.media.Media3BurnInExporter
import com.example.media.VideoMediaHelper
import com.example.model.AiCutSuggestion
import com.example.model.AiLanguage
import com.example.model.AiVoice
import com.example.model.AppTab
import com.example.model.AspectRatioPreset
import com.example.model.CaptionCue
import com.example.model.CaptionPosition
import com.example.model.CaptionStyle
import com.example.model.ClipTransition
import com.example.model.DirectorChatMessage
import com.example.model.EditorTool
import com.example.model.ExportQuality
import com.example.model.FilterPreset
import com.example.model.QuickTemplate
import com.example.model.VideoClip
import com.example.model.VideoProject
import com.example.model.WatermarkPosition
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

enum class ProjectFilter {
    ALL,
    WITH_VIDEO,
    STORYBOARDS,
}

class FrameCutViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ProjectRepository(AppDatabase.getInstance(application).projectDao())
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

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val undoStack = ArrayDeque<VideoProject>()
    private val redoStack = ArrayDeque<VideoProject>()
    private var lastDeletedProject: VideoProject? = null
    private var exportJob: Job? = null

    fun selectTab(tab: AppTab) {
        _activeTab.value = tab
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
        _exportState.value = ExportUiState.Idle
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
        val project = _currentProject.value
        if (project != null) {
            viewModelScope.launch { repository.saveProject(project) }
        }
        _currentProject.value = null
        clearFilmstrip()
        _exportState.value = ExportUiState.Idle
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
        applyEdit(
            project.copy(
                trimStartMs = safeStart,
                trimEndMs = safeEnd,
                clips = updatedClips,
            )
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
        viewModelScope.launch { repository.saveProject(next) }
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

    fun runAiSmartCuts(goal: String = "Find the strongest hook, highest-energy highlight moments, and tightest trim cuts.") {
        val project = _currentProject.value ?: return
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
                    "Found ${result.cuts.size} smart cuts (${project.aiLanguage.shortLabel})."
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Smart cuts timed out", e)
                _aiTaskState.value = AiTaskState.Error("AI analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Smart cuts failed", e)
                _aiTaskState.value = AiTaskState.Error(e.localizedMessage ?: "Smart cut analysis failed.")
            } finally {
                frames.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    fun runAiAutoCaptions(tone: String = "Punchy, high-retention social style") {
        val project = _currentProject.value ?: return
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
                _aiTaskState.value = AiTaskState.Error(e.localizedMessage ?: "Auto-captioning failed.")
            } finally {
                frames.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    fun runAiColorDirector(mood: String = "Modern cinematic contrast with clean skin tones") {
        val project = _currentProject.value ?: return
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
                _aiTaskState.value = AiTaskState.Error(e.localizedMessage ?: "Color director failed.")
            } finally {
                frames.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    fun generateVoiceover(script: String, voice: AiVoice) {
        val project = _currentProject.value ?: return
        val clean = script.trim()
        if (clean.isEmpty()) {
            _voiceoverState.value = VoiceoverUiState.Error("Tulis naskah voiceover terlebih dahulu.")
            return
        }
        viewModelScope.launch {
            _voiceoverState.value = VoiceoverUiState.Generating
            try {
                val pcmBytes = aiService.generateVoiceoverPcm(clean, voice, project.aiLanguage)
                val wavPath = VideoMediaHelper.savePcmAsWavFile(
                    context = getApplication(),
                    projectId = project.id,
                    pcmBytes = pcmBytes,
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
                    e.localizedMessage ?: "Voiceover AI gagal dibuat."
                )
            }
        }
    }

    fun sendDirectorChatMessage(text: String) {
        val clean = text.trim()
        val project = _currentProject.value ?: return
        if (clean.isEmpty() || _isChatStreaming.value) return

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
                _aiTaskState.value = AiTaskState.Error(e.localizedMessage ?: "AI Director request failed.")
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
                _blueprintState.value = BlueprintUiState.Error(e.localizedMessage ?: "Could not generate blueprint.")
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

    fun exportBurnInMp4() {
        val project = _currentProject.value ?: return
        if (!project.hasVideo) {
            _exportState.value = ExportUiState.Error("Attach a video clip first to render an MP4.")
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
                        _exportState.value = ExportUiState.Completed(
                            shareUri = outcome.shareUri,
                            savedToGallery = outcome.savedToGallery,
                            fileName = outcome.fileName,
                        )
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
                        _exportState.value = ExportUiState.Completed(
                            shareUri = outcome.shareUri,
                            savedToGallery = outcome.savedToGallery,
                            fileName = outcome.fileName,
                        )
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

    override fun onCleared() {
        exportJob?.cancel()
        clearFilmstrip()
        super.onCleared()
    }
}
