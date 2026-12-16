package br.com.saqz.groups.presentation.ui.teams

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.athlete.AthleteGender
import br.com.saqz.groups.domain.teams.DrawParticipant
import br.com.saqz.groups.domain.teams.FeedbackPlayer
import br.com.saqz.groups.domain.teams.FeedbackTeam
import br.com.saqz.groups.domain.teams.PlayerKey
import br.com.saqz.groups.domain.teams.Team
import br.com.saqz.groups.domain.teams.TeamDraw
import br.com.saqz.groups.domain.teams.TeamPlayer
import br.com.saqz.groups.presentation.teams.TeamDrawIntent
import br.com.saqz.groups.presentation.teams.TeamDrawPhase
import br.com.saqz.groups.presentation.teams.TeamDrawState
import br.com.saqz.groups.presentation.teams.TeamFeedbackIntent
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
class TeamHeaderScreenshotTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun setupShowsTheGroupAboveAttendance() {
        val state = drawState()
        checkHeader("setup") { onBack -> TeamDrawScreen(state, {}, onBack) }
        compose.onNodeWithTag(TeamHeaderTags.Title).assertTextEquals(state.groupName)
        compose.onNodeWithText(gameSummary).assertIsDisplayed()
        compose.onNodeWithText("Quem vai jogar?").assertIsDisplayed()
        compose.onNodeWithTag(TeamDrawTags.Draw).assertIsDisplayed()
    }

    @Test
    fun resultShowsThreeTeamsBeforePublishing() {
        val state = drawState(published = false)
        checkHeader("result") { onBack -> TeamDrawScreen(state, {}, onBack) }
        compose.onNodeWithTag(TeamHeaderTags.Title).assertTextEquals("Resultado do sorteio")
        compose.onNodeWithText("Times prontos!").assertIsDisplayed()
        compose.onAllNodesWithText("Força média", useUnmergedTree = true).assertCountEquals(3)
        compose.onNodeWithTag(TeamDrawTags.Publish).assertIsDisplayed()
    }

    @Test
    fun publishedResultOffersSharing() {
        val state = drawState(published = true)
        checkHeader("published") { onBack -> TeamDrawScreen(state, {}, onBack) }
        compose.onNodeWithText("Times divulgados!").assertIsDisplayed()
        compose.onNodeWithTag(TeamDrawTags.Share).assertIsDisplayed()
    }

    @Test
    fun scoreAndGenderBelongToTheRightPlayerAndKeepTheMenuSeparate() {
        val state = drawState(published = false)
        val actions = mutableListOf<TeamDrawIntent>()
        compose.setContent { SaqzTheme { TeamDrawScreen(state, actions::add, {}) } }
        val first = teams.first()
        val (bia, bruno) = first.players
        val team = compose.onNodeWithTag(TeamDrawTags.team(first.number))
        team.performScrollTo().assertIsDisplayed()
        team.captureRoboImage("screenshots/teams/rated-team.png")

        genderIcon(bia, "Feminino").assertIsDisplayed()
        genderIcon(bruno, "Masculino").assertIsDisplayed()
        compose.onNodeWithText("Feminino", substring = true, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Masculino", substring = true, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag(TeamDrawTags.score(bia.key), useUnmergedTree = true)
            .assertIsDisplayed().assertContentDescriptionEquals("Nota 4,0 de 5")
        compose.onNodeWithTag(TeamDrawTags.player(bia.key))
            .assertContentDescriptionEquals("Bia Souza", "Feminino", "Nota 4,0 de 5")
            .performClick()
        compose.onNodeWithTag(TeamDrawTags.actions(bruno.key)).performClick()
        assertEquals(listOf(TeamDrawIntent.Pick(bia.key), TeamDrawIntent.OpenPlayer(bruno.key)), actions)
    }

    @Test
    fun absentGenderAndStrengthHaveNoPlaceholder() {
        val player = teams.first().players.first().copy(gender = null, strength = null)
        val state = resultWithFirstPlayer(player)
        compose.setContent { SaqzTheme { TeamDrawScreen(state, {}, {}) } }
        compose.onNodeWithTag(TeamDrawTags.player(player.key)).assertIsDisplayed()
        genderIcon(player, "Feminino").assertDoesNotExist()
        genderIcon(player, "Masculino").assertDoesNotExist()
        compose.onNodeWithTag(TeamDrawTags.score(player.key), useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "+w320dp-h660dp")
    fun largeTextOnSmallPhoneLeavesRoomForScoreAndMenu() {
        val player = teams.first().players.first().copy(displayName = "Beatriz Souza Albuquerque")
        val state = resultWithFirstPlayer(player)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                SaqzTheme { TeamDrawScreen(state, {}, {}) }
            }
        }
        compose.onNodeWithTag(TeamDrawTags.player(player.key)).performScrollTo()
        compose.onNodeWithText(player.displayName, useUnmergedTree = true).assertIsDisplayed()
        genderIcon(player, "Feminino").assertIsDisplayed()
        val score = compose.onNodeWithTag(TeamDrawTags.score(player.key), useUnmergedTree = true).assertIsDisplayed()
        val menu = compose.onNodeWithTag(TeamDrawTags.actions(player.key)).assertIsDisplayed()
        assertTrue(score.fetchSemanticsNode().boundsInRoot.right <= menu.fetchSemanticsNode().boundsInRoot.left)
        compose.onRoot().captureRoboImage("screenshots/teams/rated-team-small.png")
    }

    private fun genderIcon(player: TeamPlayer, label: String) = compose.onNode(
        hasContentDescription(label) and hasAnyAncestor(hasTestTag(TeamDrawTags.player(player.key))),
        useUnmergedTree = true,
    )

    private fun resultWithFirstPlayer(player: TeamPlayer): TeamDrawState {
        val state = drawState(published = true)
        val draw = requireNotNull(state.draw)
        val first = teams.first().copy(players = listOf(player) + teams.first().players.drop(1))
        return state.copy(draw = draw.copy(teams = listOf(first) + teams.drop(1)))
    }

    @Test
    fun feedbackShowsTheQuestionBeforeAnswering() {
        val state = TeamFeedbackState(
            isLoading = false,
            gameSummary = gameSummary,
            teams = teams.map { team ->
                FeedbackTeam(team.number, team.players.map { player ->
                    FeedbackPlayer(player.key, player.displayName, player.hostName, player.rated == true)
                })
            },
        )
        val actions = mutableListOf<TeamFeedbackIntent>()
        checkHeader("feedback") { onBack -> TeamFeedbackScreen(state, actions::add, onBack) }
        compose.onNodeWithTag(TeamHeaderTags.Title).assertTextEquals("Pós-jogo")
        compose.onNodeWithText(gameSummary).assertIsDisplayed()
        compose.onNodeWithText("Os times ficaram equilibrados?").assertIsDisplayed()
        compose.onNodeWithText("Conferir os times").performClick()
        compose.onNodeWithText("Bia Souza", substring = true).assertIsDisplayed()
        compose.onNodeWithTag(TeamFeedbackTags.Yes).assertIsDisplayed().performClick()
        compose.onNodeWithTag(TeamFeedbackTags.No).assertIsDisplayed().performClick()
        assertEquals(listOf(TeamFeedbackIntent.Answer(true), TeamFeedbackIntent.Answer(false)), actions)
    }

    @Test
    @Config(qualifiers = "+w320dp-h660dp")
    fun longGroupNameKeepsBothActionsReachableWithLargeText() {
        val state = drawState().copy(groupName = "Vôlei de quinta dos amigos do CERET no Tatuapé")
        checkHeader(fontScale = 1.5f) { onBack -> TeamDrawScreen(state, {}, onBack) }
    }

    private fun checkHeader(
        screenshot: String? = null,
        fontScale: Float = 1f,
        content: @Composable (onBack: () -> Unit) -> Unit,
    ) {
        var backClicks = 0
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                SaqzTheme { content { backClicks++ } }
            }
        }
        val title = compose.onNodeWithTag(TeamHeaderTags.Title).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val back = compose.onNodeWithTag(TeamHeaderTags.Back).assertIsDisplayed()
        val help = compose.onNodeWithTag(TeamHeaderTags.Help).assertIsDisplayed()
        val left = back.fetchSemanticsNode().boundsInRoot
        val right = help.fetchSemanticsNode().boundsInRoot
        assertEquals(compose.onRoot().fetchSemanticsNode().boundsInRoot.center.x, title.center.x, 1f)
        assertEquals(left.center.y, right.center.y, 1f)
        assertTrue(left.right <= title.left && title.right <= right.left)
        if (screenshot != null) compose.onRoot().captureRoboImage("screenshots/teams/ui-$screenshot.png")

        val close = compose.onNodeWithTag(TeamHeaderTags.CloseHelp)
        close.assertDoesNotExist()
        help.performClick()
        close.assertIsDisplayed()
        if (screenshot == "setup") compose.onRoot().captureRoboImage("screenshots/teams/ui-help.png")
        close.performClick()
        close.assertDoesNotExist()
        assertEquals(0, backClicks)
        back.performClick()
        assertEquals(1, backClicks)
    }

    private val gameSummary = "Qui, 17 dez · 20h · Quadra 2"
    private val teams = listOf(
        Team(
            1, 3.19, listOf(
                player("Bia Souza", 4.0, female = true), player("Bruno Prado", 4.0), player("Igor Santos", 3.0),
                player("Júlia Rocha", 2.5, female = true), player("Léo", 3.0), player("Rafa Dias", 2.67),
            ),
        ),
        Team(
            2, 3.19, listOf(
                player("Caio Lima", 2.67), player("Carla Mendes", 2.67, female = true), player("Felipe Nunes", 3.83),
                player("Gabi Torres", 3.17, female = true), player("Lucas Prado", 3.33), player("Vitor Alves", 3.5),
            ),
        ),
        Team(
            3, 3.17, listOf(
                player("Ana Lima", 3.33, female = true), player("Diego Ramos", 3.67),
                player("Duda", 3.0, female = true, rated = false), player("Marina Costa", 3.17, female = true),
                player("Pedro Henrique", 2.67), player("Thiago Melo", 3.17),
            ),
        ),
    )

    private fun player(name: String, score: Double, female: Boolean = false, rated: Boolean = true) = TeamPlayer(
        key = PlayerKey(name, 0), displayName = name, hostName = null,
        gender = if (female) AthleteGender.FEMALE else AthleteGender.MALE,
        rated = rated, strength = score,
    )

    private fun drawState(published: Boolean? = null) = TeamDrawState(
        isLoading = false,
        groupName = "Vôlei do CERET",
        gameSummary = gameSummary,
        phase = if (published == null) TeamDrawPhase.Setup else TeamDrawPhase.Result,
        teamCount = teams.size,
        mixed = true,
        participants = teams.flatMap { it.players }.sortedBy { it.displayName }.map { player ->
            DrawParticipant(
                key = player.key, displayName = player.displayName, hostName = player.hostName,
                gender = player.gender, position = null, level = null,
                rated = player.rated == true, inDraw = published != null,
            )
        },
        draw = published?.let {
            TeamDraw(
                id = "ceret-17", published = it, version = 1L, teamCount = teams.size,
                createdAt = "2026-12-17T22:55:00Z",
                publishedAt = if (it) "2026-12-17T22:56:00Z" else null,
                candidates = 100, teams = teams,
            )
        },
    )
}
