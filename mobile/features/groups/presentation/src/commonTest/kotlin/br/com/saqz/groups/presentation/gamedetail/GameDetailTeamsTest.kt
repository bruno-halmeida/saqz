package br.com.saqz.groups.presentation.gamedetail

import br.com.saqz.domain.SaqzResult
import br.com.saqz.groups.domain.teams.GameTeams
import br.com.saqz.groups.presentation.FakeAthleteGateway
import br.com.saqz.groups.presentation.FakeGameGateway
import br.com.saqz.groups.presentation.FakeGroupGateway
import br.com.saqz.groups.presentation.sampleVersionedGame
import br.com.saqz.groups.presentation.teams.FakeTeamsGateway
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** SORT-004: o que a tela do jogo mostra dos times para quem organiza. */
@OptIn(ExperimentalCoroutinesApi::class)
class GameDetailTeamsTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun teamsOnScreen(teams: GameTeams): GameTeamsUi = assertNotNull(
        GameDetailViewModel(
            "group-1",
            "game-1",
            FakeGameGateway(readResult = SaqzResult.Success(sampleVersionedGame())),
            FakeGroupGateway(),
            FakeAttendanceGateway(),
            FakeAthleteGateway(),
            teamsGateway = FakeTeamsGateway(teamsResult = SaqzResult.Success(teams)),
        ).state.value.teams,
    )

    @Test
    fun `rascunho sem nada divulgado diz que so a organizacao ve`() = runTest {
        val teams = teamsOnScreen(FakeTeamsGateway.drawn(published = false))

        assertEquals(GameTeamsStatus.Draft, teams.status)
        assertFalse(teams.groupSeesPublished)
        assertTrue(teams.teams.isEmpty())
    }

    @Test
    fun `novo sorteio em rascunho avisa que o grupo ainda ve os times divulgados antes`() = runTest {
        val teams = teamsOnScreen(FakeTeamsGateway.drawn(published = false).copy(groupSeesPublished = true))

        assertEquals(GameTeamsStatus.Draft, teams.status)
        assertTrue(teams.groupSeesPublished)
    }

    @Test
    fun `times divulgados aparecem so com os nomes`() = runTest {
        val teams = teamsOnScreen(FakeTeamsGateway.drawn(published = true))

        assertEquals(GameTeamsStatus.Published, teams.status)
        assertEquals(listOf(listOf("Ana", "Bruno"), listOf("Carla", "Diego")), teams.teams.map { team -> team.players.map { it.name } })
        assertFalse(teams.groupSeesPublished)
    }
}
