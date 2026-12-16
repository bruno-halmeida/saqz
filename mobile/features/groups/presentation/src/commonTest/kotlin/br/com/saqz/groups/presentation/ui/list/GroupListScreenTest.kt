package br.com.saqz.groups.presentation.ui.list

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.group.GroupRole
import br.com.saqz.groups.domain.attendance.AttendanceIntent
import br.com.saqz.groups.presentation.list.GroupCardAttendance
import br.com.saqz.groups.presentation.list.GroupCardGameUi
import br.com.saqz.groups.presentation.list.GroupCardUi
import br.com.saqz.groups.presentation.list.GroupListIntent
import br.com.saqz.groups.presentation.list.GroupListState
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class GroupListScreenTest {
    private fun card(id: String, attendance: GroupCardAttendance, admin: Boolean = false) = GroupCardUi(
        id = id, name = "Grupo $id", role = if (admin) GroupRole.OWNER else GroupRole.ATHLETE, place = "CERET — Quadra 2",
        memberCount = 20,
        nextGame = GroupCardGameUi(
            gameId = "g-$id", weekday = "QUI", day = "29", time = "19h30", month = "OUT", dayLabel = "Hoje", live = false,
            confirmedCount = 14, capacity = 18, attendance = attendance, startsAtEpochSeconds = 1,
        ),
    )

    @Test
    fun `athlete first access pastes the invite and offers creating a group`() = runComposeUiTest {
        val intents = mutableListOf<GroupListIntent>()
        setContent { SaqzTheme { GroupListScreen(state = GroupListState(isLoading = false), onIntent = intents::add) } }

        onNodeWithTag(GroupListTags.Empty).assertIsDisplayed()
        onNodeWithText("Entre no seu grupo").assertIsDisplayed()
        onNodeWithText("Recebeu o link do grupo no WhatsApp? Toque nele ou cole aqui.").assertIsDisplayed()
        onNodeWithText("Colar o convite").performClick()
        onNodeWithTag(GroupListTags.EmptyCreate).performClick()

        assertEquals(listOf(GroupListIntent.OpenInviteSheet, GroupListIntent.CreateGroup), intents)
    }

    @Test
    fun `owner first access creates the group and keeps the invite as the dashed line`() = runComposeUiTest {
        val intents = mutableListOf<GroupListIntent>()
        setContent {
            SaqzTheme { GroupListScreen(state = GroupListState(isLoading = false), onIntent = intents::add, isPlanOwner = true) }
        }

        onNodeWithText("Crie o seu primeiro grupo").assertIsDisplayed()
        onNodeWithText("Cole o link que mandaram no WhatsApp", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithTag(GroupListTags.EmptyCreate).performClick()
        onNodeWithTag(GroupListTags.EmptyInvite).performClick()

        assertEquals(listOf(GroupListIntent.CreateGroup, GroupListIntent.OpenInviteSheet), intents)
    }

    @Test
    fun `invite sheet submits the pasted link`() = runComposeUiTest {
        val intents = mutableListOf<GroupListIntent>()
        setContent {
            SaqzTheme {
                GroupListScreen(
                    state = GroupListState(isLoading = false, inviteSheetOpen = true, inviteLink = "https://saqz.app/"),
                    onIntent = intents::add,
                )
            }
        }

        onNodeWithText("Recebeu um convite?").assertIsDisplayed()
        onNodeWithTag(GroupListTags.InviteSheetSubmit).performClick()

        assertEquals(listOf<GroupListIntent>(GroupListIntent.SubmitInviteLink), intents)
    }

    @Test
    fun `header counts groups waiting for an answer and the pending card asks for an answer`() = runComposeUiTest {
        val state = GroupListState(
            isLoading = false,
            groups = listOf(
                card("a", GroupCardAttendance.Pending, admin = true),
                card("b", GroupCardAttendance.Going),
                card("c", GroupCardAttendance.Waitlisted),
                card("d", GroupCardAttendance.Out),
            ),
        )
        setContent { SaqzTheme { GroupListScreen(state = state, onIntent = {}) } }

        onNodeWithTag(GroupListTags.Summary).assertExists()
        onNodeWithText("4 grupos · 1 esperando sua resposta", useUnmergedTree = true).assertExists()
        onNodeWithTag(GroupListTags.confirm("a"), useUnmergedTree = true).assertExists()
        onNodeWithText("Responder", useUnmergedTree = true).assertExists()
        onNodeWithTag(GroupListTags.admin("a"), useUnmergedTree = true).assertTextEquals("Organizador · 20 pessoas")
        onAllNodesWithTag(GroupListTags.admin("b"), useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `manager can divide teams from the group next game when all evaluations are complete`() = runComposeUiTest {
        val intents = mutableListOf<GroupListIntent>()
        val admin = card("a", GroupCardAttendance.Going, admin = true).copy(unratedTeamMemberCount = 0)
        setContent { SaqzTheme { GroupListScreen(state = GroupListState(isLoading = false, groups = listOf(admin)), onIntent = intents::add) } }

        onNodeWithTag(GroupListTags.teamDraw("a")).performScrollTo().performClick()

        assertEquals(listOf<GroupListIntent>(GroupListIntent.OpenTeamDraw("a", "g-a")), intents)
    }

    @Test
    fun `team draw button is hidden for an athlete`() = runComposeUiTest {
        val athlete = card("a", GroupCardAttendance.Going).copy(unratedTeamMemberCount = 4)
        setContent { SaqzTheme { GroupListScreen(state = GroupListState(isLoading = false, groups = listOf(athlete)), onIntent = {}) } }

        onAllNodesWithTag(GroupListTags.teamDraw("a")).assertCountEquals(0)
    }

    // Dois cartões por cena: o cartão novo é mais alto e a grade só compõe o que cabe na janela.
    @Test
    fun `each answered card shows the answer as a label`() = runComposeUiTest {
        val state = GroupListState(
            isLoading = false,
            groups = listOf(card("b", GroupCardAttendance.Going), card("c", GroupCardAttendance.Waitlisted)),
        )
        setContent { SaqzTheme { GroupListScreen(state = state, onIntent = {}) } }

        onNodeWithTag(GroupListTags.status("b"), useUnmergedTree = true).assertExists()
        onNodeWithText("Você vai", useUnmergedTree = true).assertExists()
        onNodeWithText("Na espera", useUnmergedTree = true).assertExists()
        onAllNodesWithTag(GroupListTags.confirm("b"), useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `a declined card says not going`() = runComposeUiTest {
        val state = GroupListState(isLoading = false, groups = listOf(card("d", GroupCardAttendance.Out)))
        setContent { SaqzTheme { GroupListScreen(state = state, onIntent = {}) } }

        onNodeWithTag(GroupListTags.status("d"), useUnmergedTree = true).assertExists()
        onNodeWithText("Não vou", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `summary without anyone waiting is only the group count`() = runComposeUiTest {
        val state = GroupListState(isLoading = false, groups = listOf(card("b", GroupCardAttendance.Going)))
        setContent { SaqzTheme { GroupListScreen(state = state, onIntent = {}) } }

        onNodeWithText("1 grupo", useUnmergedTree = true).assertExists()
        onAllNodesWithText("1 grupo · ", substring = true, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `the card reads confirmed of total and open spots - or a closed game`() = runComposeUiTest {
        val full = card("f", GroupCardAttendance.Going).let { it.copy(nextGame = it.nextGame!!.copy(confirmedCount = 18)) }
        val state = GroupListState(isLoading = false, groups = listOf(card("a", GroupCardAttendance.Going), full))
        setContent { SaqzTheme { GroupListScreen(state = state, onIntent = {}) } }

        onNodeWithText("14 de 18 confirmados", useUnmergedTree = true).assertExists()
        onNodeWithText("4 vagas abertas", useUnmergedTree = true).assertExists()
        onNodeWithText("Jogo fechado!", useUnmergedTree = true).assertExists()
        onAllNodesWithText("Hoje · 19h30", useUnmergedTree = true).assertCountEquals(2)
        onAllNodesWithText("OUT", useUnmergedTree = true).assertCountEquals(2)
    }

    @Test
    fun `above capacity the card says only the over capacity line`() = runComposeUiTest {
        val over = card("o", GroupCardAttendance.Going).let {
            it.copy(nextGame = it.nextGame!!.copy(confirmedCount = 13, capacity = 12, overCapacityLabel = "13 confirmados para 12 vagas"))
        }
        setContent { SaqzTheme { GroupListScreen(state = GroupListState(isLoading = false, groups = listOf(over)), onIntent = {}) } }

        onNodeWithText("13 confirmados para 12 vagas", useUnmergedTree = true).assertExists()
        onAllNodesWithText("Jogo fechado!", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `a card without game says so and only managers can schedule from it`() = runComposeUiTest {
        val intents = mutableListOf<GroupListIntent>()
        val state = GroupListState(
            isLoading = false,
            groups = listOf(
                GroupCardUi(id = "m", name = "Saque de Quinta", role = GroupRole.ADMIN, memberCount = 14),
                GroupCardUi(id = "a", name = "Areia", role = GroupRole.ATHLETE),
            ),
        )
        setContent { SaqzTheme { GroupListScreen(state = state, onIntent = intents::add) } }

        onAllNodesWithText("Sem jogo marcado", useUnmergedTree = true).assertCountEquals(2)
        onNodeWithText("Administrador · 14 pessoas", useUnmergedTree = true).assertExists()
        onNodeWithText("Atleta", useUnmergedTree = true).assertExists()
        onAllNodesWithTag(GroupListTags.schedule("a")).assertCountEquals(0)
        onNodeWithTag(GroupListTags.schedule("m")).performClick()

        assertEquals(listOf<GroupListIntent>(GroupListIntent.CreateGame("m")), intents)
    }

    @Test
    fun `new group in the header and the invite link below the cards`() = runComposeUiTest {
        val intents = mutableListOf<GroupListIntent>()
        val state = GroupListState(isLoading = false, groups = listOf(card("a", GroupCardAttendance.Going)))
        setContent { SaqzTheme { GroupListScreen(state = state, onIntent = intents::add) } }

        onNodeWithTag(GroupListTags.Create).performClick()
        onNodeWithTag(GroupListTags.Invite).performScrollTo().performClick()

        assertEquals(listOf(GroupListIntent.CreateGroup, GroupListIntent.OpenInviteSheet), intents)
    }

    @Test
    fun `first access has no new group action in the header`() = runComposeUiTest {
        setContent { SaqzTheme { GroupListScreen(state = GroupListState(isLoading = false), onIntent = {}) } }

        onAllNodesWithTag(GroupListTags.Create).assertCountEquals(0)
        onAllNodesWithTag(GroupListTags.Invite).assertCountEquals(0)
    }

    @Test
    fun `confirm on the photo opens the sheet and the row opens the group`() = runComposeUiTest {
        val intents = mutableListOf<GroupListIntent>()
        val state = GroupListState(isLoading = false, groups = listOf(card("a", GroupCardAttendance.Pending)))
        setContent { SaqzTheme { GroupListScreen(state = state, onIntent = intents::add) } }

        onNodeWithTag(GroupListTags.confirm("a"), useUnmergedTree = true).performClick()
        onNodeWithTag(GroupListTags.group("a")).performClick()

        assertEquals(listOf(GroupListIntent.OpenConfirm("a"), GroupListIntent.OpenGroup("a")), intents)
    }

    @Test
    fun `the sheet asks and answers going or not going`() = runComposeUiTest {
        val intents = mutableListOf<GroupListIntent>()
        val state = GroupListState(
            isLoading = false,
            groups = listOf(card("a", GroupCardAttendance.Pending)),
            confirmGroupId = "a",
        )
        setContent { SaqzTheme { GroupListScreen(state = state, onIntent = intents::add) } }

        onNodeWithText("Você vai nesse jogo?").assertIsDisplayed()
        onNodeWithTag(GroupListTags.ConfirmYes).performClick()
        onNodeWithTag(GroupListTags.ConfirmNo).performClick()

        assertEquals(
            listOf<GroupListIntent>(
                GroupListIntent.Respond(AttendanceIntent.Confirm),
                GroupListIntent.Respond(AttendanceIntent.Decline),
            ),
            intents,
        )
    }

    @Test
    fun `the sheet shows the offline warning and locks the buttons while answering`() = runComposeUiTest {
        val state = GroupListState(
            isLoading = false,
            groups = listOf(card("a", GroupCardAttendance.Pending)),
            confirmGroupId = "a",
            responding = true,
            responseFailed = true,
            responseOffline = true,
        )
        setContent { SaqzTheme { GroupListScreen(state = state, onIntent = {}) } }

        onNodeWithTag(GroupListTags.ConfirmError).assertTextEquals("Sem conexão. Sua resposta não foi enviada.")
        onNodeWithTag(GroupListTags.ConfirmYes).assertIsNotEnabled()
    }

    @Test
    fun `game in progress says in game instead of the answer`() = runComposeUiTest {
        val live = card("a", GroupCardAttendance.Out).let { it.copy(nextGame = it.nextGame!!.copy(live = true)) }
        setContent { SaqzTheme { GroupListScreen(state = GroupListState(isLoading = false, groups = listOf(live)), onIntent = {}) } }

        onNodeWithTag(GroupListTags.status("a"), useUnmergedTree = true).assertExists()
        onNodeWithText("Em jogo", useUnmergedTree = true).assertExists()
        onAllNodesWithText("Não vou", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `the confirm sheet keeps one tick per spot up to 24 and a continuous bar above`() = runComposeUiTest {
        val big = card("big", GroupCardAttendance.Pending).let {
            it.copy(nextGame = it.nextGame!!.copy(confirmedCount = 30, capacity = 40))
        }
        val state = GroupListState(isLoading = false, groups = listOf(big), confirmGroupId = "big")
        setContent { SaqzTheme { GroupListScreen(state = state, onIntent = {}) } }

        onNodeWithTag(GroupListTags.SpotsTrack, useUnmergedTree = true).assertExists()
        onNodeWithText("30 de 40 vão", useUnmergedTree = true).assertExists()
    }
}
