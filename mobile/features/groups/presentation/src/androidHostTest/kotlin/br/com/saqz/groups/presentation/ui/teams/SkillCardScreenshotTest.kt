package br.com.saqz.groups.presentation.ui.teams

import android.app.Application
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.athlete.AthleteGender
import br.com.saqz.groups.domain.teams.TeamSkill
import br.com.saqz.groups.domain.teams.TeamSkills
import br.com.saqz.groups.presentation.teams.SkillCardIntent
import br.com.saqz.groups.presentation.teams.SkillCardMode
import br.com.saqz.groups.presentation.teams.SkillCardState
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
class SkillCardScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val state = SkillCardState(
        isLoading = false, mode = SkillCardMode.Quick, name = "Duda", guest = true,
        hostName = "Bruno", showGender = true, gender = AthleteGender.FEMALE,
    )

    @Test
    fun referenceIsNotASavedScoreAndGenderStaysInsideTheCard() {
        val intents = mutableListOf<SkillCardIntent>()
        compose.setContent { SaqzTheme { SkillCardScreen(state, intents::add, {}) } }
        compose.onNodeWithText("Avaliar atleta").assertIsDisplayed()
        compose.onNodeWithText("Só a organização vê as notas.").assertIsDisplayed()
        compose.onNodeWithText("Notas por fundamento").assertIsDisplayed()
        compose.onNodeWithText("Sem ficha").assertIsDisplayed()
        compose.onNodeWithTag(SkillCardTags.Figurine).assertIsDisplayed()
        for (skill in TeamSkill.entries) {
            for (score in TeamSkills.MIN..TeamSkills.MAX) {
                compose.onNodeWithTag(SkillCardTags.score(skill, score)).assertIsNotSelected()
                    .assertWidthIsAtLeast(44.dp).assertHeightIsAtLeast(44.dp)
            }
        }
        compose.onRoot().captureRoboImage("screenshots/teams/skill-card-new.png")
        val gender = compose.onNodeWithTag(SkillCardTags.Male).performScrollTo().assertIsDisplayed()
        val bounds = compose.onNodeWithTag(SkillCardTags.Ratings).fetchSemanticsNode().boundsInRoot
        assertTrue(bounds.contains(gender.fetchSemanticsNode().boundsInRoot.center))
        gender.performClick()
        compose.onNodeWithTag(SkillCardTags.score(TeamSkill.Defense, 4)).performScrollTo().performClick()
        compose.onNodeWithTag(SkillCardTags.Save).performClick()
        assertEquals(
            listOf(SkillCardIntent.SelectGender(AthleteGender.MALE), SkillCardIntent.Rate(TeamSkill.Defense, 4), SkillCardIntent.Save),
            intents,
        )
    }

    @Test
    fun sequenceFromNoticeShowsProgressAndSkip() {
        val intents = mutableListOf<SkillCardIntent>()
        val first = state.copy(
            mode = SkillCardMode.Sequence, guest = false, hostName = null, position = 1, total = 3,
            skills = TeamSkills(4, 3, 3, 3, 4, 3),
        )
        compose.setContent { SaqzTheme { SkillCardScreen(first, intents::add, {}) } }
        compose.onNodeWithText("1 de 3").assertIsDisplayed()
        compose.onNodeWithText("Salvar e ir para a próxima").assertIsDisplayed()
        compose.onNodeWithTag(SkillCardTags.Female).assertIsDisplayed()
        compose.onNodeWithTag(SkillCardTags.score(TeamSkill.Attack, 4)).assertIsSelected()
        compose.onRoot().captureRoboImage("screenshots/teams/skill-card-sequence.png")
        compose.onNodeWithTag(SkillCardTags.Skip).performClick()
        assertEquals(listOf(SkillCardIntent.Skip), intents)
    }

    @Test
    fun existingCardShowsTheSavedScores() {
        val filled = SkillCardState(
            isLoading = false, name = "Ana Lima", hadCard = true, skills = TeamSkills(2, 4, 2, 5, 4, 3),
        )
        compose.setContent { SaqzTheme { SkillCardScreen(filled, {}, {}) } }
        compose.onNodeWithTag(SkillCardTags.score(TeamSkill.Setting, 5)).assertIsSelected()
        compose.onNodeWithTag(SkillCardTags.score(TeamSkill.Setting, 3)).assertIsNotSelected()
        compose.onNodeWithText("Gênero").assertDoesNotExist()
        compose.onNodeWithTag(SkillCardTags.Clear).assertExists()
        compose.onRoot().captureRoboImage("screenshots/teams/skill-card-rated.png")
    }

    @Test
    @Config(qualifiers = "+w320dp-h660dp")
    fun smallPhoneShowsTheLabelAboveTheRatings() {
        compose.setContent { SaqzTheme { SkillCardScreen(state, {}, {}) } }
        val label = compose.onNodeWithText("Levantamento").performScrollTo()
        val score = compose.onNodeWithTag(SkillCardTags.score(TeamSkill.Setting, 5)).performScrollTo()
        assertTrue(label.fetchSemanticsNode().boundsInRoot.bottom <= score.fetchSemanticsNode().boundsInRoot.top)
        score.assertWidthIsAtLeast(44.dp).assertHeightIsAtLeast(44.dp)
        compose.onRoot().captureRoboImage("screenshots/teams/skill-card-small.png")
    }
}
