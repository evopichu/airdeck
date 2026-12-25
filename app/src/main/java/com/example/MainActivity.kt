package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.components.AirdeckFloatingDock
import com.example.ui.components.DockDestinationItem
import com.example.ui.components.ScreenEdgeGlow
import com.example.ui.screens.CommandScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.state.AirdeckViewModel
import com.example.ui.state.AppDestination
import com.example.ui.state.RunPhase
import com.example.ui.theme.AirdeckTheme
import com.example.voice.VoiceController

private val DOCK_ITEMS = listOf(
    DockDestinationItem("Airdeck", Icons.Rounded.Terminal, Icons.Outlined.Terminal, "nav_command"),
    DockDestinationItem("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: AirdeckViewModel = viewModel(
                factory = AirdeckViewModel.Factory(application)
            )
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            AirdeckTheme(
                palette = settings.themePalette,
                mode = settings.themeMode,
                amoledTrueBlack = settings.amoledTrueBlack,
                dynamicColor = settings.dynamicColor
            ) {
                AirdeckShell(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun AirdeckShell(viewModel: AirdeckViewModel) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    var currentDest by rememberSaveable { mutableStateOf(AppDestination.COMMAND) }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val currentConversationId by viewModel.currentConversationId.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val tasks by viewModel.automations.collectAsStateWithLifecycle()
    val liveRun by viewModel.liveRun.collectAsStateWithLifecycle()
    val modelFetchState by viewModel.modelFetchState.collectAsStateWithLifecycle()
    val vaultStats by viewModel.vaultStats.collectAsStateWithLifecycle()
    val conversationCount by viewModel.conversationCount.collectAsStateWithLifecycle()
    val automationCount by viewModel.automationCount.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val speakEvent by viewModel.speakEvent.collectAsStateWithLifecycle()
    val isVoiceListening by viewModel.isVoiceListening.collectAsStateWithLifecycle()
    val wakeGlowPulse by viewModel.wakeGlowPulse.collectAsStateWithLifecycle()
    val composerPrefill by viewModel.composerPrefill.collectAsStateWithLifecycle()

    val activeProvider = providers.find { it.id == settings.activeProviderId } ?: providers.firstOrNull()
    val isScreenControlEnabled by viewModel.isScreenControlEnabled.collectAsStateWithLifecycle()

    val voiceController = remember(context) {
        VoiceController(
            context = context,
            onPartialText = { },
            onFinalCommand = { command ->
                currentDest = AppDestination.COMMAND
                viewModel.sendCommand(command)
            },
            onWakeTriggered = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.triggerWakeGlow()
            },
            onListeningChanged = { active ->
                viewModel.setVoiceListening(active)
            },
            onError = { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.triggerWakeGlow()
            voiceController.startDirectListening()
        } else {
            Toast.makeText(context, "Microphone permission is required.", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(settings.heyAirdeckEnabled) {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        voiceController.setWakeModeEnabled(settings.heyAirdeckEnabled && hasMic)
    }

    DisposableEffect(lifecycleOwner, voiceController) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> voiceController.pauseForBackground()
                Lifecycle.Event.ON_START -> voiceController.resumeForForeground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            voiceController.release()
        }
    }

    LaunchedEffect(speakEvent) {
        val text = speakEvent
        if (!text.isNullOrBlank()) {
            voiceController.speak(text)
            viewModel.consumeSpeakEvent()
        }
    }

    LaunchedEffect(toastMessage) {
        if (!toastMessage.isNullOrBlank()) {
            Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
            viewModel.consumeToast()
        }
    }

    LaunchedEffect(currentDest) {
        if (currentDest == AppDestination.SETTINGS) {
            viewModel.refreshVaultStats()
        }
    }

    BackHandler(enabled = currentDest != AppDestination.COMMAND) {
        currentDest = AppDestination.COMMAND
    }

    val edgeGlowVisible = isVoiceListening || wakeGlowPulse || liveRun.phase != RunPhase.IDLE

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
                bottomBar = {
                    if (!useRail) {
                        AnimatedVisibility(
                            visible = !isImeVisible,
                            enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
                            exit = fadeOut(tween(120)) + slideOutVertically { it / 2 }
                        ) {
                            AirdeckFloatingDock(
                                items = DOCK_ITEMS,
                                selectedIndex = currentDest.ordinal,
                                onSelect = { index ->
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    focusManager.clearFocus(force = true)
                                    keyboard?.hide()
                                    currentDest = AppDestination.entries[index]
                                }
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            modifier = Modifier
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets(0, 0, 0, 0)),
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            AppDestination.entries.forEachIndexed { idx, dest ->
                                val item = DOCK_ITEMS[idx]
                                val selected = currentDest == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentDest = dest },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = { Text(item.label) },
                                    modifier = Modifier.testTag(item.tag)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        AnimatedContent(
                            targetState = currentDest,
                            transitionSpec = {
                                if (settings.reduceMotion) {
                                    fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                                } else {
                                    val forward = targetState.ordinal > initialState.ordinal
                                    (fadeIn(tween(240)) + slideInHorizontally { w ->
                                        if (forward) w / 14 else -w / 14
                                    }) togetherWith (fadeOut(tween(180)) + slideOutHorizontally { w ->
                                        if (forward) -w / 16 else w / 16
                                    })
                                }
                            },
                            label = "screenTransition"
                        ) { dest ->
                            when (dest) {
                                AppDestination.COMMAND -> CommandScreen(
                                    settings = settings,
                                    activeProvider = activeProvider,
                                    isScreenControlEnabled = isScreenControlEnabled,
                                    conversations = conversations,
                                    currentConversationId = currentConversationId,
                                    messages = messages,
                                    tasks = tasks,
                                    liveRun = liveRun,
                                    isVoiceListening = isVoiceListening,
                                    composerPrefill = composerPrefill,
                                    onConsumePrefill = viewModel::consumeComposerPrefill,
                                    onMicClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (isVoiceListening) {
                                            voiceController.stopDirectListening()
                                        } else {
                                            val granted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (granted) {
                                                viewModel.triggerWakeGlow()
                                                voiceController.startDirectListening()
                                            } else {
                                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                    },
                                    onSendCommand = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        voiceController.stopSpeaking()
                                        viewModel.sendCommand(it)
                                    },
                                    onTogglePause = viewModel::togglePauseRun,
                                    onStopRun = viewModel::stopActiveRun,
                                    onDismissError = viewModel::dismissRunError,
                                    onNewSession = {
                                        voiceController.stopSpeaking()
                                        viewModel.startNewSession()
                                    },
                                    onSelectConversation = viewModel::selectConversation,
                                    onDeleteConversation = viewModel::deleteConversation,
                                    onToggleTask = { t, enabled -> viewModel.toggleAutomation(context, t, enabled) },
                                    onSaveTask = { viewModel.saveAutomation(context, it) },
                                    onRunTaskNow = { viewModel.runAutomationNow(context, it) },
                                    onDeleteTask = { viewModel.deleteAutomation(context, it.id) },
                                    onAskAiEditTask = { t ->
                                        viewModel.requestComposerPrefill("Edit task \"${t.name}\": ")
                                    },
                                    onOpenSettings = { currentDest = AppDestination.SETTINGS }
                                )

                                AppDestination.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    activeProvider = activeProvider,
                                    isScreenControlEnabled = isScreenControlEnabled,
                                    modelFetchState = modelFetchState,
                                    vaultStats = vaultStats,
                                    conversationCount = conversationCount,
                                    automationCount = automationCount,
                                    hasKeyFor = viewModel::hasKeyFor,
                                    maskedKeyFor = viewModel::maskedKeyFor,
                                    onFetchModels = viewModel::fetchModels,
                                    onSaveProvider = { entity, key -> viewModel.saveProvider(entity, key) },
                                    onSetHeyAirdeck = viewModel::setHeyAirdeckEnabled,
                                    onSetSpeakReplies = viewModel::setSpeakReplies,
                                    onSetNotifications = viewModel::setNotificationsEnabled,
                                    onSetPalette = viewModel::setPalette,
                                    onSetThemeMode = viewModel::setThemeMode,
                                    onSetAmoled = viewModel::setAmoled,
                                    onSetDynamicColor = viewModel::setDynamicColor,
                                    onSetReduceMotion = viewModel::setReduceMotion,
                                    onSetPowerProfile = viewModel::setPowerProfile,
                                    onExportJson = { viewModel.exportJsonToUri(context, it) },
                                    onClearConversations = viewModel::clearConversations,
                                    onClearLogs = viewModel::clearLogs,
                                    onWipeAll = { viewModel.wipeAllData(context) },
                                    onShowMessage = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Refined feathered perimeter glow for wake, listening & active agent runs
        ScreenEdgeGlow(
            active = edgeGlowVisible,
            reduceMotion = settings.reduceMotion
        )
    }
}
