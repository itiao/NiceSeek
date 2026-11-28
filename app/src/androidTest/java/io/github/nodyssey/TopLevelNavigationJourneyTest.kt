package io.github.nodyssey

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.test.core.app.ApplicationProvider
import io.github.nodyssey.ui.resources.Res
import io.github.nodyssey.ui.resources.action_create_post
import io.github.nodyssey.ui.resources.action_search
import io.github.nodyssey.ui.resources.composer_title_hint
import io.github.nodyssey.ui.resources.tab_home
import io.github.nodyssey.ui.resources.tab_notifications
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** A device-level smoke journey for tab selection, configuration restoration, and root back. */
@RunWith(Parameterized::class)
class TopLevelNavigationJourneyTest(private val frostedGlass: Boolean) {
    private val composeRule = createAndroidComposeRule<MainActivity>()

    /**
     * 新手引导 out of the way, then the activity — which is the whole reason this is a chain.
     *
     * `OnboardingScreen` is drawn *over* `MainNavigation` on a launch that has not seen it (see
     * `NodysseyRoot`), and it covers the app with a pointer-input node so that a tap on the empty
     * half of the guide cannot land on the feed underneath. A fresh install is exactly that launch:
     * every journey here then taps a tab that is on screen, visible in the semantics tree, and
     * unreachable — the tap appears to land and nothing happens.
     *
     * Marked seen before the activity starts rather than clicked through from inside the test: the
     * guide has its own tests (`OnboardingScreenTest`, `OnboardingOverlayTest`), and walking five
     * pages to reach the tab bar would make every journey in this file depend on the guide's layout.
     * A [RuleChain] rather than an `@Before`, because the compose rule launches [MainActivity] as it
     * is applied, which is earlier than any `@Before` runs.
     */
    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(OnboardingAlreadySeen(frostedGlass)).around(composeRule)

    @Test
    fun topLevelSelectionSurvivesRecreationAndBackReturnsHome() {
        navigationItem(Res.string.tab_home).assertIsSelected()

        navigationItem(Res.string.tab_notifications).performClick().assertIsSelected()
        composeRule.activityRule.scenario.recreate()
        navigationItem(Res.string.tab_notifications).assertIsSelected()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        navigationItem(Res.string.tab_home).assertIsSelected()
    }

    /** 搜索 occupies its restored bottom-bar slot and remains on 首页's stack. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun searchSurvivesGlassThemeChangeAndBackReturnsToTheFeed() {
        navigationItem(Res.string.tab_home).assertIsSelected()

        composeRule.onNode(searchAction()).performClick()
        searchInputField().performTextInput("搜索一下")
        searchInputField().assertTextContains("搜索一下")

        // A live theme change must keep the navigation entry and its in-progress input alive.
        val settings = ApplicationProvider.getApplicationContext<NodysseyApp>().container.settingsRepository
        runBlocking { settings.setFrostedGlass(!frostedGlass) }
        composeRule.waitForIdle()
        searchInputField().assertTextContains("搜索一下")

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        // The action returns with 首页, so finding it again confirms Back returned to the feed.
        composeRule.waitUntilExactlyOneExists(searchAction())
        navigationItem(Res.string.tab_home).assertIsSelected()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun createPostActionOpensTheComposerFromTheRestoredBottomBar() {
        navigationItem(Res.string.tab_home).assertIsSelected()
        composeRule.onNode(actionItem(Res.string.action_create_post)).performClick()
        val titleHint = hasText(runBlocking { getString(Res.string.composer_title_hint) })
        composeRule.waitUntilExactlyOneExists(titleHint)
        composeRule.onNode(titleHint).assertIsDisplayed()
    }

    private fun searchAction() = actionItem(Res.string.action_search)

    private fun actionItem(label: StringResource) =
        hasContentDescription(runBlocking { getString(label) }) and hasClickAction()

    /**
     * The search screen has one field and focuses it on arrival, so waiting for the focused one is
     * also waiting for the screen to be ready: matching on `hasSetTextAction()` alone can land on
     * the frame before the field exists, which surfaces as "Failed to perform text input" and names
     * the wrong cause.
     */
    @OptIn(ExperimentalTestApi::class)
    private fun searchInputField(): SemanticsNodeInteraction {
        composeRule.waitUntilExactlyOneExists(hasSetTextAction() and isFocused())
        return composeRule.onNode(hasSetTextAction() and isFocused())
    }

    // `runBlocking` around a `suspend` accessor, which is the only way to read a Compose Resource
    // outside a composition. The accessible name is the tab's content description in icon-only mode.
    private fun navigationItem(label: StringResource): SemanticsNodeInteraction =
        composeRule.onNode(
            hasContentDescription(runBlocking { getString(label) }) and hasClickAction(),
        )

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "glass={0}")
        fun modes() = listOf(false, true)
    }
}

/**
 * Writes 新手引导's "seen" flag through the app's own settings store, before anything is launched.
 *
 * The store rather than a test double: it is what `NodysseyRoot` reads, and the instrumentation runs
 * in the app's own process, so this is the same DataStore the guide would have written itself.
 */
private class OnboardingAlreadySeen(private val frostedGlass: Boolean) : ExternalResource() {
    private var previousGlass = false
    private var previousEink = false

    override fun before() {
        val settings = ApplicationProvider.getApplicationContext<NodysseyApp>().container.settingsRepository
        runBlocking {
            val previous = settings.settings.first()
            previousGlass = previous.frostedGlass
            previousEink = previous.einkMode
            settings.setOnboardingSeen(true)
            settings.setEinkMode(false)
            settings.setFrostedGlass(frostedGlass)
        }
    }

    override fun after() {
        val settings = ApplicationProvider.getApplicationContext<NodysseyApp>().container.settingsRepository
        runBlocking {
            settings.setFrostedGlass(previousGlass)
            settings.setEinkMode(previousEink)
        }
    }
}
