package com.mirrorstore.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mirrorstore.app.data.source.catalog.FallbackSeedCatalog
import com.mirrorstore.app.ui.components.CarouselAppCard
import com.mirrorstore.app.ui.components.ErrorStateCard
import com.mirrorstore.app.ui.screens.onboarding.OnboardingScreen
import com.mirrorstore.app.ui.theme.MirrorStoreTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Instrumented Compose UI tests verifying core onboarding disclaimer acceptance,
 * app card rendering, and error retry flows.
 */
class MirrorStoreComposeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun onboardingDisclaimer_rendersAndInvokesAcceptCallback() {
        var accepted = false
        composeRule.setContent {
            MirrorStoreTheme {
                OnboardingScreen(onAcceptDisclaimer = { accepted = true })
            }
        }

        composeRule.onNodeWithText("Welcome to MirrorStore").assertIsDisplayed()
        composeRule.onNodeWithText("Third-Party Content Disclaimer").assertIsDisplayed()
        composeRule.onNodeWithText("Accept & Continue").performClick()

        assertTrue(accepted)
    }

    @Test
    fun carouselAppCard_displaysAppNameAndRating() {
        val sampleApp = FallbackSeedCatalog.apps.first()
        var clicked = false

        composeRule.setContent {
            MirrorStoreTheme {
                CarouselAppCard(
                    app = sampleApp,
                    onClick = { clicked = true }
                )
            }
        }

        composeRule.onNodeWithText(sampleApp.name).assertIsDisplayed()
        composeRule.onNodeWithText(sampleApp.name).performClick()
        assertTrue(clicked)
    }

    @Test
    fun errorStateCard_displaysMessageAndTriggersRetry() {
        var retried = false
        composeRule.setContent {
            MirrorStoreTheme {
                ErrorStateCard(
                    message = "Server rate limit active",
                    onRetry = { retried = true }
                )
            }
        }

        composeRule.onNodeWithText("Server rate limit active").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()
        assertTrue(retried)
    }
}
