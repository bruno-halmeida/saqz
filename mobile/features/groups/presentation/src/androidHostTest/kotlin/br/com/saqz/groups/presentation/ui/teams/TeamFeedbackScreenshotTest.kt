package br.com.saqz.groups.presentation.ui.teams

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.presentation.teams.TeamFeedbackDone
import br.com.saqz.groups.presentation.teams.TeamFeedbackState
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7, application = Application::class)
class TeamFeedbackScreenshotTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun doneCardIsCenteredAboveTheBackButton() {
        val state = TeamFeedbackState(
            isLoading = false,
            header = "Jogo de quinta, 17/12",
            done = TeamFeedbackDone(balanced = false, adjusted = 11, outliers = 0),
        )
        var returned = false
        compose.setContent { SaqzTheme { TeamFeedbackScreen(state, {}, { returned = true }) } }
        val space = compose.onNode(hasScrollAction()).fetchSemanticsNode().boundsInRoot
        val card = compose.onNodeWithTag(TeamFeedbackTags.DoneCard).fetchSemanticsNode().boundsInRoot
        val title = compose.onNodeWithText("Valeu!").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val back = compose.onNodeWithTag(TeamFeedbackTags.Back).assertIsDisplayed()
        assertEquals(space.center.x, card.center.x, 1f)
        assertEquals(space.center.y, card.center.y, 1f)
        assertEquals(card.center.x, title.center.x, 1f)
        assertTrue(card.bottom < back.fetchSemanticsNode().boundsInRoot.top)
        compose.onNodeWithText(state.header).assertDoesNotExist()
        compose.onNodeWithText("11 atletas", substring = true).assertIsDisplayed()
        compose.onRoot().captureRoboImage("screenshots/teams/feedback-done.png")
        back.performClick()
        assertTrue(returned)
    }
}
