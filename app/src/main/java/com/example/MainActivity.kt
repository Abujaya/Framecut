package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.model.AppTab
import com.example.ui.FrameCutViewModel
import com.example.ui.screens.AiDirectorScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.ProjectsLibraryScreen
import com.example.ui.screens.StudioHomeScreen
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.CyanAi
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.FrameCutTheme
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Step 1: Configure Firebase App Check with launch intent before any UI or Firebase calls.
        configureAppCheck(this, intent)

        // Step 2: Enable dark-mode edge-to-edge system bars.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        setContent {
            FrameCutTheme {
                FrameCutApp()
            }
        }
    }
}

@Composable
private fun FrameCutApp(
    viewModel: FrameCutViewModel = viewModel(),
) {
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val searchQuery by viewModel.projectSearchQuery.collectAsStateWithLifecycle()
    val projectFilter by viewModel.projectFilter.collectAsStateWithLifecycle()
    val currentProject by viewModel.currentProject.collectAsStateWithLifecycle()
    val selectedClipIndex by viewModel.selectedClipIndex.collectAsStateWithLifecycle()
    val activeTool by viewModel.activeTool.collectAsStateWithLifecycle()
    val playheadMs by viewModel.playheadMs.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val filmstripFrames by viewModel.filmstripFrames.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val aiTaskState by viewModel.aiTaskState.collectAsStateWithLifecycle()
    val voiceoverState by viewModel.voiceoverState.collectAsStateWithLifecycle()
    val styleRecommendation by viewModel.lastStyleRecommendation.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val isChatStreaming by viewModel.isChatStreaming.collectAsStateWithLifecycle()
    val blueprintState by viewModel.blueprintState.collectAsStateWithLifecycle()
    val promptSeed by viewModel.directorPromptSeed.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    // Zero-permission Android Photo Picker launchers
    val singleVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) viewModel.importVideoUri(uri)
        },
    )

    val attachVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) viewModel.attachVideoToCurrentProject(uri)
        },
    )

    val multiVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                viewModel.importVideoUri(uris.first(), uris.drop(1))
            }
        },
    )

    val addClipsPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                viewModel.addClipsToCurrentProject(uris)
            }
        },
    )

    val bgmAudioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                viewModel.setBgmUri(uri)
            }
        },
    )

    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        val isDelete = msg.startsWith("Deleted ")
        val result = snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = if (isDelete) "Undo" else null,
            duration = if (isDelete) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed && isDelete) {
            viewModel.undoDeleteProject()
        }
        viewModel.clearToast()
    }

    val openProject = currentProject
    if (openProject != null) {
        Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
            EditorScreen(
                project = openProject,
                selectedClipIndex = selectedClipIndex,
                activeTool = activeTool,
                playheadMs = playheadMs,
                isPlaying = isPlaying,
                filmstripFrames = filmstripFrames,
                canUndo = canUndo,
                canRedo = canRedo,
                aiTaskState = aiTaskState,
                voiceoverState = voiceoverState,
                styleRecommendation = styleRecommendation,
                chatMessages = chatMessages,
                isChatStreaming = isChatStreaming,
                exportState = exportState,
                onBack = { viewModel.closeEditor() },
                onRename = { viewModel.renameCurrentProject(it) },
                onAttachVideo = {
                    attachVideoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    )
                },
                onAddClips = {
                    addClipsPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    )
                },
                onSelectClip = { viewModel.selectClip(it) },
                onMoveClipLeft = { viewModel.moveClipLeft(it) },
                onMoveClipRight = { viewModel.moveClipRight(it) },
                onDuplicateClip = { viewModel.duplicateClip(it) },
                onRemoveClip = { viewModel.removeClip(it) },
                onAdvanceClip = { viewModel.advanceToNextClipOrLoop() },
                onUndo = { viewModel.undo() },
                onRedo = { viewModel.redo() },
                onSelectTool = { viewModel.selectTool(it) },
                onTogglePlay = { viewModel.togglePlayPause() },
                onSetPlaying = { viewModel.setPlaying(it) },
                onSeek = { viewModel.seekTo(it) },
                onJumpStart = { viewModel.jumpToTrimStart() },
                onJumpEnd = { viewModel.jumpToTrimEnd() },
                onTrimChange = { s, e -> viewModel.updateTrimRange(s, e) },
                onSetTrimStartToPlayhead = { viewModel.setTrimStartToPlayhead() },
                onSetTrimEndToPlayhead = { viewModel.setTrimEndToPlayhead() },
                onResetTrim = { viewModel.resetTrim() },
                onSplitOrMarker = { viewModel.splitCaptionOrAddCutAtPlayhead() },
                onApplyCut = { viewModel.applyCutSuggestion(it) },
                onLanguageChange = { viewModel.setAiLanguage(it) },
                onVoiceSelect = { viewModel.setVoiceoverVoice(it) },
                onGenerateVoiceover = { script, voice -> viewModel.generateVoiceover(script, voice) },
                onRunSmartCuts = { viewModel.runAiSmartCuts() },
                onRunAutoCaptions = { viewModel.runAiAutoCaptions() },
                onRunColorDirector = { viewModel.runAiColorDirector() },
                onApplyStyle = { viewModel.applyStyleRecommendation(it) },
                onSendChat = { viewModel.sendDirectorChatMessage(it) },
                onDismissAiBanner = { viewModel.dismissAiBanner() },
                onAddCaption = { viewModel.addCaptionAtPlayhead(it) },
                onUpdateCaption = { viewModel.updateCaption(it) },
                onDeleteCaption = { viewModel.deleteCaption(it) },
                onCaptionStyleChange = { viewModel.setCaptionStyle(it) },
                onCaptionPositionChange = { viewModel.setCaptionPosition(it) },
                onSelectFilter = { viewModel.applyFilterPreset(it) },
                onAdjustColor = { b, c, s -> viewModel.updateColorAdjustments(b, c, s) },
                onSpeedChange = { viewModel.setPlaybackSpeed(it) },
                onVolumeChange = { viewModel.setVolume(it) },
                onToggleMute = { viewModel.toggleMute() },
                onToggleFadeIn = { viewModel.toggleFadeIn() },
                onToggleFadeOut = { viewModel.toggleFadeOut() },
                onPickBgm = { bgmAudioPicker.launch(arrayOf("audio/*")) },
                onClearBgm = { viewModel.clearBgm() },
                onBgmVolumeChange = { viewModel.setBgmVolume(it) },
                onVoiceoverVolumeChange = { viewModel.setVoiceoverVolume(it) },
                onToggleAutoDuck = { viewModel.toggleAutoDuckBgm() },
                onTransitionSelect = { viewModel.setClipTransition(it) },
                onAspectSelect = { viewModel.setAspectRatio(it) },
                onToggleFill = { viewModel.toggleFillFrame() },
                onUpdateWatermark = { text, pos, opacity -> viewModel.updateWatermark(text, pos, opacity) },
                onExportQualityChange = { viewModel.setExportQuality(it) },
                onExportBurnIn = { viewModel.exportBurnInMp4() },
                onExportLossless = { viewModel.exportLosslessTrim() },
                onCancelExport = { viewModel.cancelExport() },
                onSaveSrtDownloads = { viewModel.saveSrtToDownloads() },
                onSaveVoiceoverDownloads = { viewModel.saveVoiceoverToDownloads() },
                onResetExport = { viewModel.resetExportState() },
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(androidx.compose.ui.Alignment.BottomCenter)
                    .padding(bottom = 84.dp),
            )
        }
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
    ) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        tonalElevation = 0.dp,
                    ) {
                        val navItems = listOf(
                            Triple(AppTab.STUDIO, stringResource(R.string.tab_studio), Pair(Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary)),
                            Triple(AppTab.DIRECTOR, stringResource(R.string.tab_ai_director), Pair(Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome)),
                            Triple(AppTab.PROJECTS, stringResource(R.string.tab_projects), Pair(Icons.Rounded.Folder, Icons.Outlined.Folder)),
                        )
                        navItems.forEach { (tab, label, icons) ->
                            val selected = activeTab == tab
                            val accent = if (tab == AppTab.DIRECTOR) CyanAi else CoralPrimary
                            val container = if (tab == AppTab.DIRECTOR) CyanContainer else CoralContainer
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label,
                                    )
                                },
                                label = { Text(label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = accent,
                                    selectedTextColor = accent,
                                    unselectedIconColor = InkSecondary,
                                    unselectedTextColor = InkSecondary,
                                    indicatorColor = container,
                                ),
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets(0, 0, 0, 0)),
                    ) {
                        val navItems = listOf(
                            Triple(AppTab.STUDIO, stringResource(R.string.tab_studio), Pair(Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary)),
                            Triple(AppTab.DIRECTOR, stringResource(R.string.tab_ai_director), Pair(Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome)),
                            Triple(AppTab.PROJECTS, stringResource(R.string.tab_projects), Pair(Icons.Rounded.Folder, Icons.Outlined.Folder)),
                        )
                        navItems.forEach { (tab, label, icons) ->
                            val selected = activeTab == tab
                            val accent = if (tab == AppTab.DIRECTOR) CyanAi else CoralPrimary
                            val container = if (tab == AppTab.DIRECTOR) CyanContainer else CoralContainer
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label,
                                    )
                                },
                                label = { Text(label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = accent,
                                    selectedTextColor = accent,
                                    unselectedIconColor = InkSecondary,
                                    unselectedTextColor = InkSecondary,
                                    indicatorColor = container,
                                ),
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (activeTab) {
                        AppTab.STUDIO -> StudioHomeScreen(
                            projects = projects,
                            onImportVideo = {
                                singleVideoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            onImportMultiClip = {
                                multiVideoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            onOpenDirector = { viewModel.selectTab(AppTab.DIRECTOR) },
                            onOpenProjectsTab = { viewModel.selectTab(AppTab.PROJECTS) },
                            onOpenTemplate = { viewModel.createProjectFromTemplate(it) },
                            onSeedDirectorTemplate = { viewModel.openDirectorWithTemplate(it) },
                            onOpenProject = { viewModel.openProject(it) },
                            onDuplicateProject = { viewModel.duplicateProject(it) },
                            onDeleteProject = { viewModel.deleteProject(it) },
                        )
                        AppTab.DIRECTOR -> AiDirectorScreen(
                            blueprintState = blueprintState,
                            promptSeed = promptSeed,
                            onConsumeSeed = { viewModel.consumeDirectorPromptSeed() },
                            onGenerate = { topic, format, secs, tone, language ->
                                viewModel.generateStoryboardBlueprint(topic, format, secs, tone, language)
                            },
                            onOpenBlueprintInEditor = { blueprint, language ->
                                viewModel.openBlueprintInEditor(blueprint, language)
                            },
                        )
                        AppTab.PROJECTS -> ProjectsLibraryScreen(
                            projects = projects,
                            searchQuery = searchQuery,
                            activeFilter = projectFilter,
                            onSearchChange = { viewModel.updateSearchQuery(it) },
                            onFilterSelect = { viewModel.selectProjectFilter(it) },
                            onOpenProject = { viewModel.openProject(it) },
                            onDuplicateProject = { viewModel.duplicateProject(it) },
                            onDeleteProject = { viewModel.deleteProject(it) },
                        )
                    }
                }
            }
        }
    }
}
