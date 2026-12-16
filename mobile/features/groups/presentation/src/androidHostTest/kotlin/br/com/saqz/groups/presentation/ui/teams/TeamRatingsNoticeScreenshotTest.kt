package br.com.saqz.groups.presentation.ui.teams

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import br.com.saqz.designsystem.SaqzBottomNav
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.attendance.AttendanceStatus
import br.com.saqz.groups.domain.group.GroupRole
import br.com.saqz.groups.presentation.details.GroupDetailsIntent
import br.com.saqz.groups.presentation.home.HomeAdminGroupUi
import br.com.saqz.groups.presentation.home.HomeAdminReadModelUi
import br.com.saqz.groups.presentation.home.HomeGroupUi
import br.com.saqz.groups.presentation.home.HomeIntent
import br.com.saqz.groups.presentation.home.HomeMemberUi
import br.com.saqz.groups.presentation.home.HomeNextGameUi
import br.com.saqz.groups.presentation.home.HomeState
import br.com.saqz.groups.presentation.list.GroupListIntent
import br.com.saqz.groups.presentation.ui.details.GroupDetailsPreviewData
import br.com.saqz.groups.presentation.ui.details.GroupDetailsScreen
import br.com.saqz.groups.presentation.ui.details.GroupDetailsTags
import br.com.saqz.groups.presentation.ui.home.HomeScreen
import br.com.saqz.groups.presentation.ui.list.GroupListSamples
import br.com.saqz.groups.presentation.ui.list.GroupListScreen
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7, application = Application::class)
class TeamRatingsNoticeScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private val notice get() = compose.onNodeWithTag("team-ratings-notice")
    private val game = GroupDetailsPreviewData.nextGame.copy(
        date = "Qui, 17/12 · 20h",
        display = "Quinta, 20h",
        meta = "17 de dezembro · CERET — Quadra 2",
        day = "17", month = "DEZ", weekday = "Quinta", time = "20h",
        deadlineShort = "Prioridade até 16/12 · 18h00",
    )
    private val attendance = GroupDetailsPreviewData.attendance.copy(notGoing = 2)

    @Test
    fun homePrioritizesNextGameThenFallsBackToFirstEligibleGroup() {
        val first = HomeGroupUi("pacaembu", "Vôlei Pacaembu", "14 pessoas · 6 jogos", isAdmin = true, unratedTeamMemberCount = 1)
        val ceret = HomeGroupUi("ceret", "Vôlei do CERET", "26 pessoas · 18 jogos", isAdmin = true, unratedTeamMemberCount = 3)
        var state by mutableStateOf(home(first, ceret))
        val intents = mutableListOf<HomeIntent>()
        compose.setContent {
            SaqzTheme {
                Column(Modifier.fillMaxSize().background(SaqzTheme.colors.background)) {
                    HomeScreen(state, onIntent = { intents += it }, modifier = Modifier.weight(1f))
                    SaqzBottomNav(items = GroupListSamples.navItems, activeId = "inicio", onSelect = {})
                }
            }
        }
        captureAndTap("home")
        assertEquals(HomeIntent.RateMembers("ceret"), intents.single())
        compose.onNodeWithText("Dividir times").performClick()
        assertEquals(HomeIntent.OpenTeamDraw("ceret", game.gameId), intents.last())

        compose.runOnIdle { state = home(first, ceret.copy(unratedTeamMemberCount = 0)) }
        compose.onNodeWithText("Avaliar 1 atleta").assertIsDisplayed()
        notice.performClick()
        assertEquals(HomeIntent.RateMembers("pacaembu"), intents.last())

        compose.runOnIdle { state = home(first.copy(unratedTeamMemberCount = 0), ceret.copy(isAdmin = false)) }
        notice.assertDoesNotExist()
    }

    @Test
    fun drawRemainsAvailableAfterRatingEveryoneAndConfirmingAttendance() {
        val group = HomeGroupUi("ceret", "Vôlei do CERET", "26 pessoas · 18 jogos", isAdmin = true, unratedTeamMemberCount = 0)
        val base = home(group)
        val member = requireNotNull(base.member)
        val next = requireNotNull(member.nextGame).copy(
            ownAttendance = AttendanceStatus.Confirmed, deadline = "", declinedCount = 0, pendingCount = 0,
        )
        val state = base.copy(member = member.copy(nextGame = next))
        val intents = mutableListOf<HomeIntent>()
        compose.setContent {
            SaqzTheme {
                Column(Modifier.fillMaxSize().background(SaqzTheme.colors.background)) {
                    HomeScreen(state, onIntent = intents::add, modifier = Modifier.weight(1f))
                    SaqzBottomNav(items = GroupListSamples.navItems, activeId = "inicio", onSelect = {})
                }
            }
        }
        notice.assertDoesNotExist()
        compose.onNodeWithText("0 na espera", useUnmergedTree = true).assertDoesNotExist()
        compose.onRoot().captureRoboImage("screenshots/teams/notice-ready.png")
        compose.onNodeWithText("Dividir times").assertIsDisplayed().performClick()
        assertEquals(listOf(HomeIntent.OpenTeamDraw("ceret", game.gameId)), intents)
    }

    @Test
    fun groupListOpensRatingsInsteadOfOpeningTheGroup() {
        val sample = GroupListSamples.filled
        val ceret = GroupListSamples.ceret.copy(
            photoUrl = null,
            memberCount = 26,
            nextGame = GroupListSamples.ceret.nextGame?.copy(
                weekday = "QUI", day = game.day, month = game.month, dayLabel = game.weekday, time = game.time,
                confirmedCount = game.confirmedCount, capacity = game.capacity,
            ),
            unratedTeamMemberCount = 3,
        )
        val ibira = sample.groups[1].let { it.copy(nextGame = it.nextGame?.copy(day = "19", month = "DEZ")) }
        var card by mutableStateOf(ceret)
        val intents = mutableListOf<GroupListIntent>()
        compose.setContent {
            SaqzTheme {
                Column(Modifier.fillMaxSize().background(SaqzTheme.colors.background)) {
                    GroupListScreen(
                        state = sample.copy(groups = listOf(card, ibira, sample.groups.last())),
                        onIntent = { intents += it },
                        modifier = Modifier.weight(1f),
                    )
                    SaqzBottomNav(items = GroupListSamples.navItems, activeId = "grupos", onSelect = {})
                }
            }
        }
        captureAndTap("groups")
        assertEquals(GroupListIntent.RateMembers("ceret"), intents.single())

        compose.runOnIdle { card = ceret.copy(role = GroupRole.ATHLETE) }
        notice.assertDoesNotExist()
        compose.runOnIdle { card = ceret.copy(unratedTeamMemberCount = 0) }
        notice.assertDoesNotExist()
    }

    @Test
    fun groupDetailsOffersRatingsOnlyToOrganizersWithPendingAthletes() {
        val admin = GroupDetailsPreviewData.admin.copy(nextGame = game, attendance = attendance)
        var state by mutableStateOf(admin.copy(unratedTeamMemberCount = 3))
        val intents = mutableListOf<GroupDetailsIntent>()
        compose.setContent {
            SaqzTheme {
                GroupDetailsScreen(state, onBack = {}, onIntent = { intents += it })
            }
        }
        captureAndTap("details")
        assertEquals(GroupDetailsIntent.RateMembers, intents.single())
        compose.onNodeWithText("0 na espera", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("9 vão", useUnmergedTree = true).assertDoesNotExist()
        compose.runOnIdle { state = state.copy(attendance = attendance.copy(waiting = 3)) }
        compose.onNodeWithText("3 na espera", useUnmergedTree = true).assertIsDisplayed()
        compose.onRoot().captureRoboImage("screenshots/teams/notice-waitlist.png")
        compose.onNodeWithText("3 na espera").performClick()
        assertEquals(GroupDetailsIntent.ViewGame, intents.last())

        compose.runOnIdle { state = GroupDetailsPreviewData.member.copy(unratedTeamMemberCount = 3) }
        notice.assertDoesNotExist()
        compose.runOnIdle { state = admin.copy(unratedTeamMemberCount = 0) }
        notice.assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "+w320dp-h660dp")
    fun narrowCardKeepsTheQueueInsideTheRosterWithTwoDigitCounts() {
        val fullGame = game.copy(confirmedCount = 12, capacity = 12, availableSpots = 0)
        val state = GroupDetailsPreviewData.admin.copy(
            nextGame = fullGame, attendance = attendance.copy(
                confirmedCount = 12, going = 12, waiting = 11, pending = 24, notGoing = 15, availableSpots = 0,
            ),
        )
        compose.setContent { SaqzTheme { GroupDetailsScreen(state, onBack = {}, onIntent = {}) } }
        compose.onNodeWithText("Jogo fechado! 12/12", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("11 na espera", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("15 não vão · 24 sem resposta", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag(GroupDetailsTags.ViewGame).assertIsDisplayed()
        compose.onRoot().captureRoboImage("screenshots/teams/notice-narrow.png")
    }

    private fun captureAndTap(screen: String) {
        notice.assertIsDisplayed()
        compose.onNodeWithText("Avaliar 3 atletas").assertIsDisplayed()
        compose.onRoot().captureRoboImage("screenshots/teams/notice-$screen.png")
        notice.performClick()
    }

    private fun home(vararg groups: HomeGroupUi): HomeState {
        val admins = groups.filter { it.isAdmin }.map { HomeAdminGroupUi(it.id, it.name, 0, null, null) }
        return HomeState(
            isLoading = false,
            displayName = "Bruna",
            member = HomeMemberUi(
                groups = groups.toList(),
                admin = HomeAdminReadModelUi(admins),
                nextGame = HomeNextGameUi(
                    groupId = "ceret", gameId = game.gameId, groupName = "Vôlei do CERET",
                    dateTime = game.date, local = game.venue, deadline = game.deadline,
                    confirmedSummary = "9 de 12 confirmados", confirmedCount = game.confirmedCount, capacity = game.capacity,
                    rosterNames = game.confirmedNames, ownAttendance = null, weekday = "quinta", time = game.time,
                    calendarDay = game.day, calendarMonth = game.month, dayLabel = game.weekday,
                    display = game.display, meta = game.meta,
                    declinedCount = attendance.notGoing, pendingCount = attendance.pending,
                    adminHeroDeadlineLabel = game.deadlineShort,
                ),
            ),
        )
    }
}
