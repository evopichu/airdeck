package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.DeviceActions
import com.example.core.UrlValidator
import com.example.core.UserSettings
import com.example.data.db.ProviderEntity
import com.example.data.models.ApiFormat
import com.example.data.models.PowerProfile
import com.example.data.models.ProviderPresets
import com.example.data.models.ThemeMode
import com.example.data.models.ThemePalette
import com.example.data.repository.VaultStats
import com.example.ui.components.AirdeckInputField
import com.example.ui.components.AirdeckMotion
import com.example.ui.components.AirdeckSegmentedControl
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.PremiumDivider
import com.example.ui.components.PremiumNavRow
import com.example.ui.components.PremiumPrimaryButton
import com.example.ui.components.PremiumSettingsGroup
import com.example.ui.components.PremiumSwitchRow
import com.example.ui.components.PremiumTonalButton
import com.example.ui.components.ScreenControlDisclosureDialog
import com.example.ui.components.StaggeredEntrance
import com.example.ui.components.airdeckAtmosphere
import com.example.ui.state.ModelFetchState
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusLive
import com.example.ui.theme.previewSwatchesFor
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    activeProvider: ProviderEntity?,
    isScreenControlEnabled: Boolean,
    modelFetchState: ModelFetchState,
    @Suppress("UNUSED_PARAMETER") vaultStats: VaultStats,
    @Suppress("UNUSED_PARAMETER") conversationCount: Int,
    @Suppress("UNUSED_PARAMETER") automationCount: Int,
    hasKeyFor: (String) -> Boolean,
    maskedKeyFor: (String) -> String,
    onFetchModels: (baseUrl: String, apiKey: String, format: ApiFormat, fallbackId: String?) -> Unit,
    onSaveProvider: (ProviderEntity, String?) -> Unit,
    onSetHeyAirdeck: (Boolean) -> Unit,
    @Suppress("UNUSED_PARAMETER") onSetSpeakReplies: (Boolean) -> Unit,
    @Suppress("UNUSED_PARAMETER") onSetNotifications: (Boolean) -> Unit,
    onSetPalette: (ThemePalette) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    @Suppress("UNUSED_PARAMETER") onSetAmoled: (Boolean) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    @Suppress("UNUSED_PARAMETER") onSetReduceMotion: (Boolean) -> Unit,
    @Suppress("UNUSED_PARAMETER") onSetPowerProfile: (PowerProfile) -> Unit,
    @Suppress("UNUSED_PARAMETER") onExportJson: (Uri) -> Unit,
    onClearConversations: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onClearLogs: () -> Unit,
    onWipeAll: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    fun dismissKeyboard() {
        focusManager.clearFocus(force = true)
        keyboard?.hide()
    }

    var selectedPresetId by remember(activeProvider?.id) {
        mutableStateOf(
            activeProvider?.presetId?.takeIf { id -> ProviderPresets.all.any { it.id == id } }
                ?: ProviderPresets.all.first().id
        )
    }
    var providerMenuExpanded by remember { mutableStateOf(false) }
    var customName by remember(activeProvider?.id) { mutableStateOf(activeProvider?.name.orEmpty()) }
    var baseUrl by remember(activeProvider?.id) { mutableStateOf(activeProvider?.baseUrl ?: "https://api.openai.com/v1") }
    var apiKey by remember(activeProvider?.id) { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var modelId by remember(activeProvider?.id) { mutableStateOf(activeProvider?.modelId.orEmpty()) }
    var apiFormat by remember(activeProvider?.id) {
        mutableStateOf(
            ApiFormat.entries.find { it.name == activeProvider?.apiFormat }
                ?: ApiFormat.OPENAI_COMPATIBLE
        )
    }
    var requiresKey by remember(activeProvider?.id) { mutableStateOf(activeProvider?.requiresKey ?: true) }
    var urlError by remember { mutableStateOf<String?>(null) }
    var showModelPicker by remember { mutableStateOf(false) }
    var showScreenControlDialog by remember { mutableStateOf(false) }
    var showClearChatsDialog by remember { mutableStateOf(false) }
    var showWipeDialog by remember { mutableStateOf(false) }

    val selectedPreset = ProviderPresets.byId(selectedPresetId)
    val isCustomProvider = selectedPresetId == "custom"
    val fetchedModels = (modelFetchState as? ModelFetchState.Success)?.models.orEmpty()
    val hasSavedKey = activeProvider != null && hasKeyFor(activeProvider.id)

    // Infer protocol automatically for custom URLs so users never have to configure API formats
    fun resolveFormat(normalizedUrl: String): ApiFormat =
        if (!isCustomProvider) selectedPreset.apiFormat
        else if (normalizedUrl.contains("anthropic", ignoreCase = true)) ApiFormat.ANTHROPIC
        else apiFormat

    LaunchedEffect(modelFetchState) {
        if (modelFetchState is ModelFetchState.Success && modelFetchState.models.isNotEmpty()) {
            if (modelId.isBlank() || modelId !in modelFetchState.models) {
                modelId = modelFetchState.models.first()
            }
            dismissKeyboard()
            showModelPicker = true
        }
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onSetHeyAirdeck(granted)
        if (!granted) onShowMessage("Microphone permission needed for Hey Airdeck.")
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .airdeckAtmosphere(
                accent = MaterialTheme.colorScheme.primary,
                intensity = if (isDark) 0.06f else 0.035f
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { dismissKeyboard() }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
                .imePadding(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 20.dp,
                bottom = 36.dp
            ),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Minimal header
            item {
                StaggeredEntrance(index = 0, reduceMotion = settings.reduceMotion) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // 1. AI Connection (only what's essential)
            item {
                StaggeredEntrance(index = 1, reduceMotion = settings.reduceMotion) {
                    PremiumSettingsGroup(title = "AI connection") {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            val chevronRotation by animateFloatAsState(
                                targetValue = if (providerMenuExpanded) 180f else 0f,
                                animationSpec = AirdeckMotion.snappySpring(),
                                label = "providerChevron"
                            )

                            ExposedDropdownMenuBox(
                                expanded = providerMenuExpanded,
                                onExpandedChange = {
                                    dismissKeyboard()
                                    providerMenuExpanded = !providerMenuExpanded
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val displayLabel = if (isCustomProvider && customName.isNotBlank()) {
                                    "Custom · $customName"
                                } else {
                                    selectedPreset.name
                                }
                                AirdeckInputField(
                                    label = "Provider",
                                    value = displayLabel,
                                    onValueChange = {},
                                    readOnly = true,
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Hub,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "Choose provider",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .padding(end = 10.dp)
                                                .size(20.dp)
                                                .graphicsLayer { rotationZ = chevronRotation }
                                        )
                                    },
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    inputModifier = Modifier
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                        .testTag("provider_dropdown")
                                )

                                ExposedDropdownMenu(
                                    expanded = providerMenuExpanded,
                                    onDismissRequest = { providerMenuExpanded = false },
                                    shape = RoundedCornerShape(18.dp),
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        0.7.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
                                    ),
                                    shadowElevation = 10.dp
                                ) {
                                    ProviderPresets.all.forEach { preset ->
                                        val isCurrent = preset.id == selectedPresetId
                                        DropdownMenuItem(
                                            text = {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Text(
                                                        text = if (preset.id == "custom") "Custom Provider" else preset.name,
                                                        style = MaterialTheme.typography.bodyMedium.copy(
                                                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
                                                        ),
                                                        color = if (isCurrent) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (isCurrent) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = "Selected",
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                            },
                                            onClick = {
                                                selectedPresetId = preset.id
                                                if (preset.id == "custom") {
                                                    if (baseUrl.isBlank() || ProviderPresets.all.any { it.id != "custom" && it.baseUrl == baseUrl }) {
                                                        baseUrl = "https://"
                                                    }
                                                    customName = ""
                                                } else {
                                                    baseUrl = preset.baseUrl
                                                    customName = preset.name
                                                }
                                                apiFormat = preset.apiFormat
                                                requiresKey = preset.requiresKey
                                                urlError = null
                                                providerMenuExpanded = false
                                            },
                                            modifier = Modifier.testTag("provider_option_${preset.id}")
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(
                                visible = isCustomProvider,
                                enter = fadeIn(tween(160)) + expandVertically(),
                                exit = fadeOut(tween(120)) + shrinkVertically()
                            ) {
                                AirdeckInputField(
                                    label = "Name (optional)",
                                    value = customName,
                                    onValueChange = { customName = it },
                                    placeholder = "e.g. Together AI, LM Studio",
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    inputModifier = Modifier.testTag("custom_provider_name_input")
                                )
                            }

                            AirdeckInputField(
                                label = "Base URL",
                                value = baseUrl,
                                onValueChange = {
                                    baseUrl = it
                                    urlError = null
                                },
                                placeholder = "https://api.openai.com/v1",
                                isError = urlError != null,
                                errorText = urlError,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Link,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                textStyle = MaterialTheme.typography.labelMedium,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Next
                                ),
                                inputModifier = Modifier.testTag("settings_base_url_input")
                            )

                            AirdeckInputField(
                                label = "API key",
                                helperTag = if (hasSavedKey && activeProvider != null) {
                                    "${maskedKeyFor(activeProvider.id)} saved"
                                } else {
                                    null
                                },
                                value = apiKey,
                                onValueChange = { apiKey = it },
                                placeholder = if (hasSavedKey) "Replace saved key…" else "sk-…",
                                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Key,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = {
                                    IconButton(onClick = { showKey = !showKey }) {
                                        Icon(
                                            imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = "Toggle key visibility",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                },
                                textStyle = MaterialTheme.typography.labelMedium,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { dismissKeyboard() }),
                                inputModifier = Modifier.testTag("settings_api_key_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PremiumTonalButton(
                                    text = if (modelFetchState is ModelFetchState.Loading) "Fetching…" else "Fetch models",
                                    enabled = modelFetchState !is ModelFetchState.Loading,
                                    onClick = {
                                        dismissKeyboard()
                                        when (val res = UrlValidator.validateApiBaseUrl(baseUrl)) {
                                            is UrlValidator.Result.Invalid -> urlError = res.reason
                                            is UrlValidator.Result.Valid -> {
                                                onFetchModels(
                                                    res.normalizedUrl,
                                                    apiKey,
                                                    resolveFormat(res.normalizedUrl),
                                                    activeProvider?.id
                                                )
                                            }
                                        }
                                    },
                                    leadingContent = {
                                        if (modelFetchState is ModelFetchState.Loading) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(15.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("fetch_models_button")
                                )

                                PremiumPrimaryButton(
                                    text = "Save",
                                    onClick = {
                                        dismissKeyboard()
                                        when (val res = UrlValidator.validateApiBaseUrl(baseUrl)) {
                                            is UrlValidator.Result.Invalid -> urlError = res.reason
                                            is UrlValidator.Result.Valid -> {
                                                val chosenModel = modelId.trim()
                                                if (chosenModel.isEmpty()) {
                                                    onShowMessage("Fetch and pick a model first.")
                                                    return@PremiumPrimaryButton
                                                }
                                                val resolvedName = if (isCustomProvider && customName.isNotBlank()) {
                                                    customName.trim()
                                                } else if (!isCustomProvider) {
                                                    selectedPreset.name
                                                } else {
                                                    Uri.parse(res.normalizedUrl).host.orEmpty()
                                                        .removePrefix("api.")
                                                        .substringBefore(".")
                                                        .replaceFirstChar { it.uppercase() }
                                                        .ifBlank { "Custom Provider" }
                                                }
                                                val entity = ProviderEntity(
                                                    id = activeProvider?.id ?: UUID.randomUUID().toString(),
                                                    name = resolvedName,
                                                    presetId = selectedPresetId,
                                                    baseUrl = res.normalizedUrl,
                                                    modelId = chosenModel,
                                                    apiFormat = resolveFormat(res.normalizedUrl).name,
                                                    maxTokens = activeProvider?.maxTokens ?: 1280,
                                                    temperature = activeProvider?.temperature ?: 0.4f,
                                                    streamingEnabled = true,
                                                    requiresKey = requiresKey,
                                                    createdAt = activeProvider?.createdAt ?: System.currentTimeMillis()
                                                )
                                                val newKey = when {
                                                    apiKey.isNotBlank() -> apiKey.trim()
                                                    activeProvider == null -> ""
                                                    else -> null
                                                }
                                                onSaveProvider(entity, newKey)
                                                apiKey = ""
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("save_connection_button")
                                )
                            }

                            AnimatedVisibility(
                                visible = modelFetchState is ModelFetchState.Success || modelFetchState is ModelFetchState.Error
                            ) {
                                val isOk = modelFetchState is ModelFetchState.Success
                                val msg = when (modelFetchState) {
                                    is ModelFetchState.Success -> "${modelFetchState.models.size} models ready"
                                    is ModelFetchState.Error -> modelFetchState.message
                                    else -> ""
                                }
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isOk) StatusLive else StatusError,
                                    modifier = Modifier.padding(horizontal = 2.dp)
                                )
                            }
                        }

                        PremiumDivider()

                        PremiumNavRow(
                            icon = Icons.Rounded.Memory,
                            title = "Model",
                            subtitle = modelId.ifBlank { "Fetch models to select" },
                            accentSubtitle = if (modelId.isNotBlank()) MaterialTheme.colorScheme.primary else null,
                            trailingLabel = if (fetchedModels.isNotEmpty()) "Change" else null,
                            showChevron = fetchedModels.isNotEmpty(),
                            enabled = fetchedModels.isNotEmpty(),
                            onClick = { showModelPicker = true },
                            modifier = Modifier.testTag("model_picker_row")
                        )
                    }
                }
            }

            // 2. Controls (Screen control + Hey Airdeck)
            item {
                StaggeredEntrance(index = 2, reduceMotion = settings.reduceMotion) {
                    PremiumSettingsGroup(title = "Controls") {
                        PremiumNavRow(
                            icon = Icons.Rounded.TouchApp,
                            title = "Screen control",
                            subtitle = if (isScreenControlEnabled) "Active" else "Off · Required to control apps",
                            accentSubtitle = if (isScreenControlEnabled) StatusLive else null,
                            onClick = {
                                if (isScreenControlEnabled) {
                                    DeviceActions.openAccessibilitySettings(context)
                                } else {
                                    showScreenControlDialog = true
                                }
                            },
                            modifier = Modifier.testTag("row_screen_control")
                        )
                        PremiumDivider()
                        PremiumSwitchRow(
                            icon = Icons.Rounded.Mic,
                            title = "Hey Airdeck",
                            subtitle = "Hands-free voice wake",
                            checked = settings.heyAirdeckEnabled,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) onSetHeyAirdeck(true)
                                    else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    onSetHeyAirdeck(false)
                                }
                            },
                            testTag = "toggle_hey_airdeck"
                        )
                    }
                }
            }

            // 3. Appearance (Mode + sleek single-row swatch selector)
            item {
                StaggeredEntrance(index = 3, reduceMotion = settings.reduceMotion) {
                    PremiumSettingsGroup(title = "Appearance") {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            AirdeckSegmentedControl(
                                options = ThemeMode.entries,
                                selected = settings.themeMode,
                                labelOf = { it.displayName },
                                tagOf = { "theme_mode_${it.name.lowercase()}" },
                                onSelect = onSetThemeMode
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ThemePalette.entries.forEach { palette ->
                                    val selected = settings.themePalette == palette && !settings.dynamicColor
                                    val (bg, accent, _) = previewSwatchesFor(palette)
                                    val ringColor by animateColorAsState(
                                        targetValue = if (selected) accent else Color.Transparent,
                                        animationSpec = tween(180),
                                        label = "paletteRing"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(CircleShape)
                                            .clickable {
                                                onSetDynamicColor(false)
                                                onSetPalette(palette)
                                            }
                                            .padding(4.dp)
                                            .testTag("palette_${palette.name.lowercase()}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .border(2.dp, ringColor, CircleShape)
                                                .padding(3.dp)
                                                .clip(CircleShape)
                                                .background(accent),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = palette.displayName,
                                                    tint = if (accent.luminance() > 0.55f) Color.Black else Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .clip(CircleShape)
                                                        .background(bg.copy(alpha = 0.35f))
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Data (clean & minimal)
            item {
                StaggeredEntrance(index = 4, reduceMotion = settings.reduceMotion) {
                    PremiumSettingsGroup(title = "Data") {
                        PremiumNavRow(
                            icon = Icons.Rounded.History,
                            title = "Clear chats",
                            subtitle = null,
                            onClick = { showClearChatsDialog = true }
                        )
                        PremiumDivider()
                        PremiumNavRow(
                            icon = Icons.Rounded.DeleteOutline,
                            title = "Reset all data",
                            subtitle = null,
                            destructive = true,
                            onClick = { showWipeDialog = true }
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showModelPicker) {
        ModelPickerSheet(
            models = fetchedModels,
            selectedModel = modelId,
            onSelect = { chosen ->
                modelId = chosen
                showModelPicker = false
            },
            onDismiss = { showModelPicker = false }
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

    if (showClearChatsDialog) {
        ConfirmActionDialog(
            title = "Clear chat history?",
            body = "Removes all local conversations. Your provider and tasks stay intact.",
            confirmLabel = "Clear",
            destructive = true,
            onConfirm = {
                onClearConversations()
                showClearChatsDialog = false
            },
            onDismiss = { showClearChatsDialog = false }
        )
    }

    if (showWipeDialog) {
        ConfirmActionDialog(
            title = "Reset all data?",
            body = "Deletes your saved API key, conversations, tasks, and logs.",
            confirmLabel = "Reset",
            destructive = true,
            onConfirm = {
                onWipeAll()
                apiKey = ""
                modelId = ""
                showWipeDialog = false
            },
            onDismiss = { showWipeDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelPickerSheet(
    models: List<String>,
    selectedModel: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, models) {
        if (query.isBlank()) models
        else models.filter { it.contains(query.trim(), ignoreCase = true) }
    }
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Select model",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = "${filtered.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            AirdeckInputField(
                label = null,
                value = query,
                onValueChange = { query = it },
                placeholder = "Search models…",
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                },
                textStyle = MaterialTheme.typography.labelMedium,
                inputModifier = Modifier.testTag("model_search_input")
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(filtered, key = { it }) { id ->
                    val isSelected = id == selectedModel
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else Color.Transparent
                            )
                            .clickable { onSelect(id) }
                            .padding(horizontal = 12.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = id,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal
                            ),
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (!isSelected) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                }
            }
        }
    }
}
