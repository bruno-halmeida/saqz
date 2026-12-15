package br.com.saqz.groups.presentation.ui.home

import android.app.Application
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.attendance.AttendanceStatus
import br.com.saqz.groups.presentation.home.HomeGroupUi
import br.com.saqz.groups.presentation.home.HomeAdminGroupUi
import br.com.saqz.groups.presentation.home.HomeAdminReadModelUi
import br.com.saqz.groups.presentation.home.HomeGameToSettleUi
import br.com.saqz.groups.presentation.home.HomeMonthlyChargesUi
import br.com.saqz.groups.presentation.home.HomeMemberUi
import br.com.saqz.groups.presentation.home.HomeNextGameUi
import br.com.saqz.groups.presentation.home.HomeOwnChargesUi
import br.com.saqz.groups.presentation.home.HomeState
import br.com.saqz.groups.presentation.home.HomeWaitlistKind
import br.com.saqz.groups.presentation.home.HomeWaitlistRowUi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = RobolectricDeviceQualifiers.Pixel7,
    application = Application::class,
)
@Suppress("TooManyFunctions")
class HomeScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun loading() = capture("home-loading", HomeState())

    // Primeiro acesso: sem grupo, a Início guia (onboarding) até o primeiro grupo existir.
    @Test
    fun firstAccess() = capture("home-first-access", firstAccessState(), "onboarding")

    @Test
    fun firstAccessInviteSheet() = capture(
        "home-first-access-invite-sheet",
        firstAccessState().copy(inviteSheetOpen = true, inviteLink = "https://saqz.app/", inviteLinkInvalid = true),
        "onboarding",
    )

    private fun firstAccessState() = HomeState(
        isLoading = false,
        displayName = "Bruna",
        member = HomeMemberUi(nextGame = null, groups = emptyList()),
    )

    @Test
    fun failure() = capture("home-failure", HomeState(isLoading = false, loadFailed = true))

    @Test
    fun content() = capture(
        "home-content",
        state(),
    )

    @Test
    fun confirmed() = capture("home-content-confirmed", state(AttendanceStatus.Confirmed))

    @Test
    fun declined() = capture("home-content-declined", state(AttendanceStatus.Declined))

    /** Depois do "Alterar": os botões reaparecem com a escolha atual marcada. */
    @Test
    fun changingConfirmedResponse() = captureChanging("home-content-trocando-resposta", AttendanceStatus.Confirmed)

    @Test
    fun waitlisted() = capture("home-content-waitlisted", state(AttendanceStatus.Waitlisted))

    @Test
    fun reserva() = capture("home-reserva", state(AttendanceStatus.Waitlisted, reservaGame()))

    @Test
    fun avulsoList() = capture("home-avulso-list", state(AttendanceStatus.Waitlisted, avulsoListGame()))

    @Test
    fun empty() = capture("home-empty", state(nextGame = null))

    /** Prazo encerrado sem resposta: botões desabilitados e a linha "Confirmações encerradas." */
    @Test
    fun closedDeadline() = capture(
        "home-content-encerradas",
        state(nextGame = nextGame().copy(confirmationOpen = false, deadline = "Confirmações encerradas.")),
    )

    /** Falha ao responder: o aviso branco com o ícone de alerta dentro do hero. */
    @Test
    fun responseFailed() = capture("home-content-erro-resposta", state().copy(responseFailed = true))

    @Test
    fun adminWithPendingItems() = captureAdmin("home-admin-pending", adminState())

    @Test
    fun adminWithoutPendingItems() = captureAdmin("home-admin-empty", adminState(withPendingItems = false))

    /** Gestor sem jogo marcado: "Marcar jogo" e "Convidar" dentro do hero. */
    @Test
    fun adminWithoutNextGame() = captureAdmin(
        "home-admin-no-game",
        adminState().let { it.copy(member = checkNotNull(it.member).copy(nextGame = null)) },
    )

    @Test
    fun adminAndMemberMixed() = captureAdmin("home-admin-member-mixed", mixedAdminState())

    // VUL-202: os quatro estados do aviso de cobrança em aberto. "Sem pendência" é a mesma
    // Home de sempre e entra na pasta do ticket de propósito — é a foto do que precisa
    // continuar igual quando o admin baixa a cobrança.
    @Test
    fun withoutOwnCharges() = captureOwnCharges("home-sem-cobranca", state())

    @Test
    fun ownChargesOnTime() = captureOwnCharges(
        "home-cobranca-no-prazo",
        state().copy(ownCharges = previewOwnCharges()),
    )

    @Test
    fun ownChargesOverdue() = captureOwnCharges(
        "home-cobranca-vencida",
        state().copy(ownCharges = previewOwnChargesOverdue()),
    )

    /** Chave copiada: botão secundário com check e o toast da baixa manual. */
    @Test
    fun ownChargesCopied() = captureOwnCharges(
        "home-cobranca-copiada",
        state().copy(
            ownCharges = previewOwnChargesOverdue(),
            pixCopiedGroupId = "ceret",
            toast = br.com.saqz.groups.presentation.home.HomeToast.PixCopied,
        ),
    )

    /** O caso que a nomenclatura precisa resolver: quem recebe (Esperando você) e deve (cobrança vencida) na mesma tela. */
    @Test
    fun ownChargesForAnAdminWhoAlsoOwes() = captureOwnCharges(
        "home-cobranca-admin-que-deve",
        adminState().copy(ownCharges = previewOwnChargesOverdue()),
    )

    @Test
    fun ownChargesBannerOnTime() = captureBanner("aviso-no-prazo", previewOwnCharges())

    @Test
    fun ownChargesBannerOverdue() = captureBanner("aviso-vencido", previewOwnChargesOverdue())

    private fun captureBanner(name: String, charges: HomeOwnChargesUi) {
        compose.setContent {
            SaqzTheme {
                HomeOwnChargesBanner(charges = charges, onClick = {})
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("screenshots/vul-202/$name.png")
    }

    private fun captureOwnCharges(name: String, state: HomeState) {
        capture(name, state, "vul-202")
    }

    private fun capture(name: String, state: HomeState) {
        capture(name, state, "vul-191")
    }

    private fun captureAdmin(name: String, state: HomeState) {
        capture(name, state, "vul-192")
    }

    private fun capture(name: String, state: HomeState, directory: String) {
        compose.setContent {
            SaqzTheme {
                HomeScreen(state = state, onIntent = {})
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("screenshots/$directory/$name.png")
    }

    private fun captureChanging(name: String, attendance: AttendanceStatus) {
        compose.setContent {
            SaqzTheme {
                HomeScreen(state = state(attendance), onIntent = {})
            }
        }
        compose.onNodeWithTag(HomeTags.ResponseChange).performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("screenshots/vul-191/$name.png")
    }

    private fun state(
        attendance: AttendanceStatus? = null,
        nextGame: HomeNextGameUi? = nextGame(attendance),
    ) = HomeState(
        isLoading = false,
        displayName = "Bruna",
        member = HomeMemberUi(
            nextGame = nextGame,
            groups = listOf(
                HomeGroupUi("ceret", "Vôlei do CERET", "26 pessoas · 18 jogos"),
                HomeGroupUi("pacaembu", "Vôlei Pacaembu", "14 pessoas · 6 jogos"),
            ),
        ),
    )

    private fun nextGame(status: AttendanceStatus? = null) = HomeNextGameUi(
        groupId = "ceret",
        gameId = "game-1",
        groupName = "Vôlei do CERET",
        dateTime = "Ter, 28/07 · 19h30",
        local = "CERET — Quadra 2 · Tatuapé",
        deadline = "Prioridade dos mensalistas até hoje às 18h.",
        confirmedSummary = "9 de 12 confirmados",
        confirmedCount = 9,
        capacity = 12,
        rosterNames = listOf("Ana Souza", "Bruna Lima", "Caio", "Duda"),
        ownAttendance = status,
        weekday = "terça",
        time = "19h30",
        calendarDay = "28",
        calendarMonth = "JUL",
        dayLabel = "Terça",
        display = "Terça, 19h30",
        meta = "28 de julho · CERET — Quadra 2 · Tatuapé",
    )

    private fun reservaGame() = nextGame(AttendanceStatus.Waitlisted).copy(
        confirmedSummary = "12 de 12 confirmados",
        confirmedCount = 12,
        waitlistKind = HomeWaitlistKind.Reserva,
        waitlistPosition = 1,
        confirmedRoster = listOf("Ana Souza", "Bruna Lima", "Caio", "Duda", "Eva Lima", "Tiago Moraes"),
        deadlineBellLabel = "Se você subir, sua presença aparece aqui. Confira antes do jogo.",
    )

    private fun avulsoListGame() = nextGame(AttendanceStatus.Waitlisted).copy(
        waitlistKind = HomeWaitlistKind.AvulsoList,
        waitlistPosition = 2,
        confirmedRoster = listOf("Ana Souza", "Bruna Lima", "Caio"),
        waitlistedRoster = listOf(
            HomeWaitlistRowUi(name = "Lucas Pereira", position = 1, isSelf = false),
            HomeWaitlistRowUi(name = "Bruna Silva", position = 2, isSelf = true),
            HomeWaitlistRowUi(name = "Tiago Moraes", position = 3, isSelf = false),
        ),
        confirmedCountTotal = 9,
    )

    private fun adminState(withPendingItems: Boolean = true): HomeState {
        val admin = HomeAdminGroupUi(
            id = "ceret",
            name = "Vôlei do CERET",
            entryRequestCount = if (withPendingItems) 3 else 0,
            monthlyCharges = if (withPendingItems) {
                HomeMonthlyChargesUi(count = 2, formattedTotal = "R$ 640,00", month = "JUL")
            } else {
                null
            },
            gameToSettle = if (withPendingItems) {
                HomeGameToSettleUi(
                    gameId = "game-1",
                    formattedDate = "28/07",
                    diaristCount = 4,
                    formattedTotal = "R$ 320,00",
                )
            } else {
                null
            },
        )
        val memberState = state().copy(
            member = checkNotNull(state().member).copy(
                nextGame = checkNotNull(state().member).nextGame?.copy(
                    declinedCount = 1,
                    pendingCount = 2,
                    adminHeroDeadlineLabel = "Prioridade até 28/07 · 18h",
                ),
            ),
        )
        return memberState.copy(
            member = checkNotNull(memberState.member).copy(
                groups = checkNotNull(memberState.member).groups.map { group ->
                    if (group.id == "ceret") group.copy(isAdmin = true) else group
                },
                adminSubtitle = if (withPendingItems) "2 grupos · 3 coisas esperando você" else null,
                admin = HomeAdminReadModelUi(listOf(admin)),
            ),
        )
    }

    private fun mixedAdminState() = state().copy(
        member = checkNotNull(state().member).copy(
            adminSubtitle = "2 grupos · 1 coisas esperando você",
            groups = checkNotNull(state().member).groups.map { group ->
                if (group.id == "pacaembu") group.copy(isAdmin = true) else group
            },
            admin = HomeAdminReadModelUi(
                listOf(
                    HomeAdminGroupUi(
                        id = "pacaembu",
                        name = "Vôlei Pacaembu",
                        entryRequestCount = 1,
                        monthlyCharges = null,
                        gameToSettle = null,
                    ),
                ),
            ),
        ),
    )
}
