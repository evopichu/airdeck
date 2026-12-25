package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DeviceActions
import com.example.core.UserSettings
import com.example.data.db.AutomationEntity
import com.example.data.db.ConversationEntity
import com.example.data.db.MessageEntity
import com.example.data.db.ProviderEntity
import com.example.ui.components.AgentShimmerBar
import com.example.ui.components.AirdeckOrb
import com.example.ui.components.ScreenControlDisclosureDialog
import com.example.ui.components.StaggeredEntrance
import com.example.ui.components.TasksSheet
import com.example.ui.components.airdeckAtmosphere
import com.example.ui.components.formatRelativeTime
import com.example.ui.components.pressScale
import com.example.ui.state.LiveRunState
import com.example.ui.state.RunPhase
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusLive
import com.example.ui.theme.StatusWarning
import java.util.Locale

private val QUIET_STARTERS = listOf(
    "Open YouTube and play the second latest video from Tech Burner",
    "Set a daily task for a 3-point morning plan",
    "Summarize what is currently on my screen"
)

@Composable
fun CommandScreen(
    settings: UserSettings,
    activeProvider: ProviderEntity?,
    isScreenControlEnabled: Boolean,
    conversations: List<ConversationEntity>,
    currentConversationId: String?,
    messages: List<MessageEntity>,
    tasks: List<AutomationEntity>,
    liveRun: LiveRunState,
    isVoiceListening: Boolean,
    composerPrefill: String?,
    onConsumePrefill: () -> Unit,
    onMicClick: () -> Unit,
    onSendCommand: (String) -> Unit,
    onTogglePause: () -> Unit,
    onStopRun: () -> Unit,
    onDismissError: () -> Unit,
    onNewSession: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onToggleTask: (AutomationEntity, Boolean) -> Unit,
    onSaveTask: (AutomationEntity) -> Unit,
    onRunTaskNow: (AutomationEntity) -> Unit,
    onDeleteTask: (AutomationEntity) -> Unit,
    onAskAiEditTask: (AutomationEntity) -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var draft by rememberSaveable { mutableStateOf("") }
    var composerFocused by remember { mutableStateOf(false) }
    var showTasks by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showScreenControlDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    fun dismissKeyboard() {
        focusManager.clearFocus(force = true)
        keyboard?.hide()
    }

    val isRunActive = liveRun.phase != RunPhase.IDLE
    val activeTaskCount = tasks.count { it.enabled }

    LaunchedEffect(composerPrefill) {
        if (!composerPrefill.isNullOrBlank()) {
            draft = composerPrefill
            onConsumePrefill()
        }
    }

    LaunchedEffect(messages.size, isRunActive) {
        val total = messages.size + if (isRunActive) 1 else 0
        if (total > 0) {
            if (settings.reduceMotion) listState.scrollToItem(total - 1)
            else listState.animateScrollToItem(total - 1)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .airdeckAtmosphere(
                accent = MaterialTheme.colorScheme.primary,
                intensity = if (messages.isEmpty() && !isRunActive) 0.11f else 0.045f
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 700.dp)
                .align(Alignment.TopCenter)
                .imePadding()
        ) {
            // Precision editorial top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 22.dp, end = 10.dp, top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Airdeck",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        val dotColor by animateColorAsState(
                            targetValue = when {
                                isVoiceListening -> MaterialTheme.colorScheme.primary
                                liveRun.phase == RunPhase.RUNNING -> StatusLive
                                liveRun.phase == RunPhase.PAUSED -> StatusWarning
                                liveRun.phase == RunPhase.STEERING -> MaterialTheme.colorScheme.primary
                                isScreenControlEnabled -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                settings.heyAirdeckEnabled -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                else -> MaterialTheme.colorScheme.outline
                            },
                            animationSpec = tween(220),
                            label = "statusDotColor"
                        )
                        Box(
                            modifier = Modifier
                                .size(6.5.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                    Text(
                        text = when {
                            isVoiceListening -> "listening"
                            isRunActive -> "live · ${String.format(Locale.US, "%.1fs", liveRun.elapsedMs / 1000f)}"
                            activeProvider != null -> activeProvider.modelId
                            else -> "no model connected"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isVoiceListening || isRunActive) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = {
                        dismissKeyboard()
                        showHistory = true
                    },
                    modifier = Modifier.testTag("history_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = "History",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp)
                    )
                }
                IconButton(
                    onClick = {
                        dismissKeyboard()
                        onNewSession()
                    },
                    modifier = Modifier.testTag("new_session_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "New session",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = {
                        dismissKeyboard()
                        showTasks = true
                    },
                    modifier = Modifier.testTag("top_right_tasks_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (activeTaskCount > 0) {
                                Badge(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ) {
                                    Text("$activeTaskCount", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Checklist,
                            contentDescription = "Tasks",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Quiet inline error notice
            AnimatedVisibility(
                visible = !liveRun.errorMessage.isNullOrBlank(),
                enter = fadeIn(tween(180)) + expandVertically(),
                exit = fadeOut(tween(140)) + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StatusError.copy(alpha = 0.08f))
                        .padding(horizontal = 22.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = liveRun.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusError,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismissError) {
                        Text("Dismiss")
                    }
                }
            }

            // Main canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { dismissKeyboard() }
            ) {
                AnimatedContent(
                    targetState = messages.isEmpty() && !isRunActive,
                    transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(160)) },
                    label = "canvasState"
                ) { showHome ->
                    if (showHome) {
                        MinimalHomeCanvas(
                            hasProvider = activeProvider != null,
                            isScreenControlEnabled = isScreenControlEnabled,
                            heyAirdeckEnabled = settings.heyAirdeckEnabled,
                            isVoiceListening = isVoiceListening,
                            reduceMotion = settings.reduceMotion,
                            onMicClick = onMicClick,
                            onConnectProvider = onOpenSettings,
                            onEnableScreenControl = { showScreenControlDialog = true },
                            onSelectStarter = { prompt -> onSendCommand(prompt) }
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(22.dp)
                        ) {
                            items(messages, key = { it.id }) { msg ->
                                EditorialMessageItem(
                                    message = msg,
                                    onCopy = { DeviceActions.copyToClipboard(context, "Airdeck", msg.content) },
                                    onShare = { DeviceActions.shareText(context, msg.content) },
                                    onRunAction = { type, value ->
                                        when (type) {
                                            "enable_screen_control" -> showScreenControlDialog = true
                                            "open_url" -> {
                                                val out = DeviceActions.openWebUrl(context, value)
                                                if (!out.success) Toast.makeText(context, out.message, Toast.LENGTH_SHORT).show()
                                            }
                                            "open_app" -> {
                                                val out = DeviceActions.launchInstalledApp(context, value)
                                                if (!out.success) Toast.makeText(context, out.message, Toast.LENGTH_SHORT).show()
                                            }
                                            "share" -> DeviceActions.shareText(context, value)
                                        }
                                    }
                                )
                            }
                            if (isRunActive) {
                                item(key = "live_stream") {
                                    LiveResponseBlock(
                                        liveRun = liveRun,
                                        reduceMotion = settings.reduceMotion,
                                        onOpenSettings = onOpenSettings
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Sleek live steering bar
            AnimatedVisibility(
                visible = isRunActive,
                enter = fadeIn(tween(180)) + expandVertically(),
                exit = fadeOut(tween(140)) + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (liveRun.phase == RunPhase.PAUSED) "paused" else "type or speak to redirect",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onTogglePause,
                        modifier = Modifier.testTag("pause_resume_button")
                    ) {
                        Icon(
                            imageVector = if (liveRun.phase == RunPhase.PAUSED) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(if (liveRun.phase == RunPhase.PAUSED) "Resume" else "Pause")
                    }
                    IconButton(
                        onClick = onStopRun,
                        modifier = Modifier.testTag("stop_run_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Stop",
                            tint = StatusError,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Precision elevated composer pill
            val borderColor by animateColorAsState(
                targetValue = when {
                    isVoiceListening -> MaterialTheme.colorScheme.primary
                    composerFocused -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    else -> MaterialTheme.colorScheme.outlineVariant
                },
                animationSpec = tween(200),
                label = "composerBorder"
            )

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                shape = RoundedCornerShape(30.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(width = 1.dp, color = borderColor),
                tonalElevation = if (composerFocused) 2.dp else 0.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            dismissKeyboard()
                            onMicClick()
                        },
                        modifier = Modifier.testTag("voice_input_button")
                    ) {
                        Icon(
                            imageVector = if (isVoiceListening) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                            contentDescription = "Voice command",
                            tint = if (isVoiceListening) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = {
                            Text(
                                text = when {
                                    isVoiceListening -> "Listening…"
                                    isRunActive -> "Redirect run…"
                                    else -> "Ask or command…"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        maxLines = 4,
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { composerFocused = it.isFocused }
                            .testTag("command_input"),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (draft.isNotBlank()) {
                                    val msg = draft
                                    draft = ""
                                    dismissKeyboard()
                                    onSendCommand(msg)
                                }
                            }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent
                        )
                    )

                    val sendInteraction = remember { MutableInteractionSource() }
                    val sendPressed by sendInteraction.collectIsPressedAsState()

                    FilledIconButton(
                        onClick = {
                            if (draft.isNotBlank()) {
                                val msg = draft
                                draft = ""
                                dismissKeyboard()
                                onSendCommand(msg)
                            }
                        },
                        enabled = draft.isNotBlank(),
                        interactionSource = sendInteraction,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .pressScale(sendPressed, 0.9f)
                            .testTag("send_command_button")
                    ) {
                        AnimatedContent(
                            targetState = isRunActive,
                            transitionSpec = {
                                (scaleIn(tween(150)) + fadeIn(tween(150))) togetherWith
                                    (scaleOut(tween(120)) + fadeOut(tween(120)))
                            },
                            label = "sendIconMorph"
                        ) { redirecting ->
                            Icon(
                                imageVector = if (redirecting) Icons.Rounded.Tune else Icons.Rounded.ArrowUpward,
                                contentDescription = if (redirecting) "Redirect" else "Send",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTasks) {
        TasksSheet(
            tasks = tasks,
            onToggle = onToggleTask,
            onSave = onSaveTask,
            onRunNow = onRunTaskNow,
            onDelete = onDeleteTask,
            onAskAiToEdit = onAskAiEditTask,
            onDismiss = { showTasks = false }
        )
    }

    if (showHistory) {
        HistorySheet(
            conversations = conversations,
            currentId = currentConversationId,
            onSelect = {
                onSelectConversation(it)
                showHistory = false
            },
            onDelete = onDeleteConversation,
            onDismiss = { showHistory = false }
        )
    }

    if (showScreenControlDialog) {
        ScreenControlDisclosureDialog(
            onOpenSettings = {
                showScreenControlDialog = false
                DeviceActions.openAccessibilitySettings(context)
            },
            onDismiss = { showScreenControlDialog = false }
        )
    }
}

@Composable
private fun MinimalHomeCanvas(
    hasProvider: Boolean,
    isScreenControlEnabled: Boolean,
    heyAirdeckEnabled: Boolean,
    isVoiceListening: Boolean,
    reduceMotion: Boolean,
    onMicClick: () -> Unit,
    onConnectProvider: () -> Unit,
    onEnableScreenControl: () -> Unit,
    onSelectStarter: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Spacer(modifier = Modifier.weight(0.55f))

        StaggeredEntrance(index = 0, reduceMotion = reduceMotion) {
            AirdeckOrb(
                listening = isVoiceListening,
                armed = heyAirdeckEnabled || isScreenControlEnabled,
                running = false,
                reduceMotion = reduceMotion,
                icon = if (isVoiceListening) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                onClick = onMicClick
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        StaggeredEntrance(index = 1, reduceMotion = reduceMotion) {
            Text(
                text = if (hasProvider) "What should we handle?" else "Connect a provider",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        StaggeredEntrance(index = 2, reduceMotion = reduceMotion) {
            Text(
                text = when {
                    !hasProvider -> "Paste any base URL and API key in Settings to fetch live models."
                    heyAirdeckEnabled -> "Say “Hey Airdeck” or tap the orb to speak."
                    else -> "Speak, type, or let Airdeck operate the screen step-by-step."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        if (!hasProvider) {
            StaggeredEntrance(index = 3, reduceMotion = reduceMotion) {
                Button(
                    onClick = onConnectProvider,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("connect_provider_cta")
                ) {
                    Text("Open Settings")
                }
            }
        } else {
            // Subtle tactile Screen Control status chip
            StaggeredEntrance(index = 3, reduceMotion = reduceMotion) {
                Surface(
                    onClick = onEnableScreenControl,
                    shape = CircleShape,
                    color = if (isScreenControlEnabled) StatusLive.copy(alpha = 0.08f)
                    else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        0.75.dp,
                        if (isScreenControlEnabled) StatusLive.copy(alpha = 0.35f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.testTag("enable_screen_control_home")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isScreenControlEnabled) StatusLive
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                        )
                        Text(
                            text = if (isScreenControlEnabled) "Screen Control active" else "Enable Screen Control",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isScreenControlEnabled) StatusLive else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Column(modifier = Modifier.fillMaxWidth()) {
                QUIET_STARTERS.forEachIndexed { index, prompt ->
                    StaggeredEntrance(index = index + 4, reduceMotion = reduceMotion) {
                        val rowInteraction = remember { MutableInteractionSource() }
                        val pressed by rowInteraction.collectIsPressedAsState()
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pressScale(pressed, 0.98f)
                                    .clickable(interactionSource = rowInteraction, indication = null) {
                                        onSelectStarter(prompt)
                                    }
                                    .padding(vertical = 15.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.size(12.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            if (index < QUIET_STARTERS.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun EditorialMessageItem(
    message: MessageEntity,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onRunAction: (String, String) -> Unit
) {
    val isUser = message.role == "user"
    val isSteer = message.role == "steer"

    if (isUser || isSteer) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End
        ) {
            if (isSteer) {
                Text(
                    text = "redirect",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 4.dp, end = 6.dp)
                )
            }
            Surface(
                modifier = Modifier.widthIn(max = 520.dp),
                shape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp),
                color = if (isSteer) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    0.75.dp,
                    if (isSteer) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                )
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isSteer) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)
                )
            }
        }
    } else {
        val isError = message.providerLabel?.endsWith("· error") == true
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = message.content,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isError) StatusError else MaterialTheme.colorScheme.onBackground
            )

            val actionType = message.actionType
            val actionValue = message.actionValue
            if (!actionType.isNullOrBlank() && !actionValue.isNullOrBlank()) {
                Surface(
                    onClick = { onRunAction(actionType, actionValue) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        val icon = when (actionType) {
                            "enable_screen_control" -> Icons.Rounded.TouchApp
                            "open_url", "open_app" -> Icons.AutoMirrored.Rounded.OpenInNew
                            else -> Icons.Outlined.Share
                        }
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = message.actionLabel ?: "Open",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = buildString {
                        append(message.providerLabel ?: "Airdeck")
                        message.latencyMs?.let { append(" · ${it}ms") }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isError) StatusError else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = onCopy) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = "Copy",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "Share",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveResponseBlock(
    liveRun: LiveRunState,
    reduceMotion: Boolean,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (liveRun.phase != RunPhase.PAUSED) {
            AgentShimmerBar(reduceMotion = reduceMotion)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(
                        if (liveRun.phase == RunPhase.PAUSED) StatusWarning
                        else MaterialTheme.colorScheme.primary
                    )
            )
            Text(
                text = when (liveRun.phase) {
                    RunPhase.STEERING -> "Redirecting…"
                    RunPhase.PAUSED -> "Paused"
                    else -> liveRun.activeProviderLabel.ifBlank { "Analyzing screen…" }
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (liveRun.streamingText.isNotBlank()) {
            Text(
                text = liveRun.streamingText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (liveRun.elapsedMs >= 10_000L && liveRun.phase != RunPhase.PAUSED) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Model is slow.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = onOpenSettings,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) {
                    Text("Switch model", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistorySheet(
    conversations: List<ConversationEntity>,
    currentId: String?,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "History",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (conversations.isEmpty()) {
                Text(
                    text = "No past sessions yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.height(320.dp)) {
                    items(conversations, key = { it.id }) { conv ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(conv.id) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = conv.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (conv.id == currentId) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatRelativeTime(conv.updatedAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onDelete(conv.id) }) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        }
                    }
                }
            }
        }
    }
}
