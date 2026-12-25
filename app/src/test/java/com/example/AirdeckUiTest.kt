package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import com.example.core.UserSettings
import com.example.data.models.ThemeMode
import com.example.data.models.ThemePalette
import com.example.data.repository.VaultStats
import com.example.ui.components.ScreenEdgeGlow
import com.example.ui.screens.SettingsScreen
import com.example.ui.state.ModelFetchState
import com.example.ui.theme.AirdeckTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class AirdeckUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `simplified SettingsScreen shows only 4 clean groups and drops clutter`() {
        var chosenMode: ThemeMode? = null
        var chosenPalette: ThemePalette? = null

        composeRule.setContent {
            AirdeckTheme(palette = ThemePalette.SLATE, mode = ThemeMode.DARK) {
                SettingsScreen(
                    settings = UserSettings(),
                    activeProvider = null,
                    isScreenControlEnabled = false,
                    modelFetchState = ModelFetchState.Idle,
                    vaultStats = VaultStats(0, 0L),
                    conversationCount = 0,
                    automationCount = 0,
                    hasKeyFor = { false },
                    maskedKeyFor = { "" },
                    onFetchModels = { _, _, _, _ -> },
                    onSaveProvider = { _, _ -> },
                    onSetHeyAirdeck = {},
                    onSetSpeakReplies = {},
                    onSetNotifications = {},
                    onSetPalette = { chosenPalette = it },
                    onSetThemeMode = { chosenMode = it },
                    onSetAmoled = {},
                    onSetDynamicColor = {},
                    onSetReduceMotion = {},
                    onSetPowerProfile = {},
                    onExportJson = {},
                    onClearConversations = {},
                    onClearLogs = {},
                    onWipeAll = {},
                    onShowMessage = {}
                )
            }
        }
        composeRule.waitForIdle()

        val list = composeRule.onNode(hasScrollAction())

        // Verify essential top group & controls exist
        composeRule.onNodeWithText("AI connection", ignoreCase = true).assertIsDisplayed()
        composeRule.onNodeWithTag("provider_dropdown").assertIsDisplayed()
        composeRule.onNodeWithTag("fetch_models_button").assertIsDisplayed()
        composeRule.onNodeWithTag("save_connection_button").assertIsDisplayed()

        // Verify removed clutter does NOT exist
        composeRule.onNodeWithText("API format").assertDoesNotExist()
        composeRule.onNodeWithText("Stream replies").assertDoesNotExist()
        composeRule.onNodeWithText("Speak replies").assertDoesNotExist()
        composeRule.onNodeWithText("Efficiency").assertDoesNotExist()
        composeRule.onNodeWithText("AMOLED true black").assertDoesNotExist()
        composeRule.onNodeWithText("Material You").assertDoesNotExist()

        // Test interactive controls: invalid HTTP URL triggers HTTPS error
        composeRule.onNodeWithTag("settings_base_url_input")
            .performTextReplacement("http://evil.example.com/v1")
        composeRule.onNodeWithTag("fetch_models_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Use https://", substring = true).assertIsDisplayed()

        // Test Provider dropdown -> Custom Provider reveals optional name input
        composeRule.onNodeWithTag("provider_dropdown").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("provider_option_custom").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("custom_provider_name_input").assertIsDisplayed()

        // Scroll to Controls & verify Screen control disclosure dialog
        list.performScrollToNode(hasTestTag("row_screen_control"))
        composeRule.onNodeWithTag("row_screen_control").assertIsDisplayed()
        composeRule.onNodeWithTag("row_screen_control").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_enable_screen_control").assertIsDisplayed()
        composeRule.onNodeWithText("Not now").performClick()
        composeRule.waitForIdle()

        // Scroll to Appearance & test theme mode + palette switching
        list.performScrollToNode(hasTestTag("theme_mode_light"))
        composeRule.onNodeWithTag("theme_mode_light").performClick()
        composeRule.waitForIdle()
        assertEquals(ThemeMode.LIGHT, chosenMode)

        composeRule.onNodeWithTag("palette_obsidian").performClick()
        composeRule.waitForIdle()
        assertEquals(ThemePalette.OBSIDIAN, chosenPalette)

        // Verify Data group shows only minimal reset actions
        list.performScrollToNode(hasText("Clear chats", substring = true))
        composeRule.onNodeWithText("Clear chats").assertIsDisplayed()
        composeRule.onNodeWithText("Reset all data").assertIsDisplayed()
    }

    @Test
    fun `ScreenEdgeGlow renders cleanly when active and with reduceMotion`() {
        var rendered = false
        composeRule.setContent {
            AirdeckTheme(palette = ThemePalette.OBSIDIAN, mode = ThemeMode.DARK) {
                ScreenEdgeGlow(active = true, reduceMotion = true)
                rendered = true
            }
        }
        composeRule.waitForIdle()
        assertTrue(rendered)
    }
}
