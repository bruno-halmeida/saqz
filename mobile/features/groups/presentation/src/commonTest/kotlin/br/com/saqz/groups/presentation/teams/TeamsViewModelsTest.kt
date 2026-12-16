package br.com.saqz.groups.presentation.teams

import br.com.saqz.domain.SaqzResult
import br.com.saqz.groups.domain.athlete.AthleteGender
import br.com.saqz.groups.domain.attendance.share.AttendanceShareImage
import br.com.saqz.groups.domain.attendance.share.NativeAttendanceSharePort
import br.com.saqz.groups.domain.attendance.share.NativeAttendanceShareResult
import br.com.saqz.groups.domain.group.GroupComposition
import br.com.saqz.groups.domain.teams.FeedbackPlayer
import br.com.saqz.groups.domain.teams.FeedbackTeam
import br.com.saqz.groups.domain.teams.OutlierDirection
import br.com.saqz.groups.domain.teams.PlayerKey
import br.com.saqz.groups.domain.teams.TeamCardMember
import br.com.saqz.groups.domain.teams.TeamCards
import br.com.saqz.groups.domain.teams.TeamFeedbackForm
import br.com.saqz.groups.domain.teams.TeamFeedbackOutcome
import br.com.saqz.groups.domain.teams.TeamSkill
import br.com.saqz.groups.domain.teams.TeamSkills
import br.com.saqz.groups.domain.teams.TeamsError
import br.com.saqz.groups.presentation.FakeGameGateway
import br.com.saqz.groups.presentation.FakeGroupGateway
import br.com.saqz.groups.presentation.teams.FakeTeamsGateway.Companion.ANA
import br.com.saqz.groups.presentation.teams.FakeTeamsGateway.Companion.BRUNO
import br.com.saqz.groups.presentation.teams.FakeTeamsGateway.Companion.CARLA
import br.com.saqz.groups.presentation.teams.FakeTeamsGateway.Companion.DIEGO
import br.com.saqz.groups.presentation.teams.FakeTeamsGateway.Companion.LEO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SORT-001 a SORT-005 no app: sortear, ficha e pós-jogo. */
@OptIn(ExperimentalCoroutinesApi::class)
class TeamsViewModelsTest {
    private val dispatcher = UnconfinedTestDispatcher()
    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private object Share : NativeAttendanceSharePort {
        var shared: AttendanceShareImage? = null
        override fun shareLink(url: String, done: (NativeAttendanceShareResult) -> Unit) = done(NativeAttendanceShareResult.Success)
        override fun shareImage(image: AttendanceShareImage, done: (NativeAttendanceShareResult) -> Unit) {
            shared = image
            done(NativeAttendanceShareResult.Success)
        }
        override fun shareFile(fileName: String, mimeType: String, content: String, done: (NativeAttendanceShareResult) -> Unit) =
            done(NativeAttendanceShareResult.Success)
    }

    private fun drawVm(gateway: FakeTeamsGateway) =
        TeamDrawViewModel("group-1", "game-1", gateway, FakeGameGateway(), FakeGroupGateway(), Share)

    @Test
    fun `sem sorteio abre a conferencia com todos marcados e quem esta sem ficha`() = runTest {
        val vm = drawVm(FakeTeamsGateway())
        val state = vm.state.value
        assertEquals(TeamDrawPhase.Setup, state.phase)
        assertEquals(5, state.present.size)
        assertEquals(listOf(CARLA, LEO), state.unrated.map { it.key })
        assertEquals(2, state.teamCount)
        assertEquals(listOf(3, 2), state.sizes)
    }

    @Test
    fun `desmarcar tira da conta e o numero de times nao passa do limite`() = runTest {
        val vm = drawVm(FakeTeamsGateway())
        vm.onIntent(TeamDrawIntent.SetTeams(9))
        assertEquals(2, vm.state.value.teamCount)
        vm.onIntent(TeamDrawIntent.TogglePresent(LEO))
        vm.onIntent(TeamDrawIntent.TogglePresent(CARLA))
        assertEquals(3, vm.state.value.present.size)
        assertFalse(vm.state.value.canDraw)
        vm.onIntent(TeamDrawIntent.TogglePresent(CARLA))
        assertTrue(vm.state.value.canDraw)
    }

    @Test
    fun `sortear manda so quem esta aqui e abre os times`() = runTest {
        val gateway = FakeTeamsGateway()
        val vm = drawVm(gateway)
        vm.onIntent(TeamDrawIntent.TogglePresent(LEO))
        vm.onIntent(TeamDrawIntent.Draw)
        assertEquals(2 to listOf(ANA, BRUNO, CARLA, DIEGO), gateway.lastDraw)
        assertEquals(TeamDrawPhase.Result, vm.state.value.phase)
        assertEquals(listOf(LEO), vm.state.value.lateCandidates.map { it.key })
    }

    @Test
    fun `dois toques em times diferentes trocam com a versao do sorteio`() = runTest {
        val gateway = FakeTeamsGateway(teamsResult = SaqzResult.Success(FakeTeamsGateway.drawn(version = 4)))
        val vm = drawVm(gateway)
        vm.onIntent(TeamDrawIntent.Pick(ANA))
        assertEquals(ANA, vm.state.value.selected)
        vm.onIntent(TeamDrawIntent.Pick(BRUNO))
        assertEquals(BRUNO, vm.state.value.selected, "mesmo time só troca a seleção")
        vm.onIntent(TeamDrawIntent.Pick(DIEGO))
        assertEquals(Triple(4L, BRUNO, DIEGO), gateway.lastSwap)
        assertNull(vm.state.value.selected)
        assertEquals(TeamDrawNotice.Swapped("Bruno", "Diego"), vm.state.value.notice)
    }

    @Test
    fun `outra pessoa mexeu antes avisa e recarrega`() = runTest {
        val gateway = FakeTeamsGateway(
            teamsResult = SaqzResult.Success(FakeTeamsGateway.drawn(version = 2)),
            changeResult = SaqzResult.Failure(TeamsError.Conflict),
        )
        val vm = drawVm(gateway)
        vm.onIntent(TeamDrawIntent.Publish)
        assertEquals(TeamDrawNotice.Conflict, vm.state.value.notice)
        assertEquals(2, gateway.calls.count { it == "teams" })
        assertNull(vm.state.value.busy)
    }

    @Test
    fun `divulgar e enviar a imagem com os nomes de cada time`() = runTest {
        val gateway = FakeTeamsGateway(teamsResult = SaqzResult.Success(FakeTeamsGateway.drawn()))
        val vm = drawVm(gateway)
        vm.onIntent(TeamDrawIntent.Publish)
        assertTrue(vm.state.value.draw!!.published)
        assertEquals(TeamDrawNotice.Published, vm.state.value.notice)
        vm.onIntent(TeamDrawIntent.Share)
        val image = Share.shared!!
        assertEquals(listOf(listOf("Ana", "Bruno"), listOf("Carla", "Diego")), image.sections.map { it.entries })
    }

    @Test
    fun `incluir quem chegou mostra o time que o app indicou`() = runTest {
        val gateway = FakeTeamsGateway(teamsResult = SaqzResult.Success(FakeTeamsGateway.drawn()))
        val vm = drawVm(gateway)
        vm.onIntent(TeamDrawIntent.OpenLate)
        vm.onIntent(TeamDrawIntent.AddLate(LEO))
        assertEquals(TeamDrawNotice.Late("Léo", 2), vm.state.value.notice)
        assertFalse(vm.state.value.lateSheetOpen)
    }

    @Test
    fun `avaliar convidado abre a ficha pelo nome`() = runTest {
        val vm = drawVm(FakeTeamsGateway())
        val effects = mutableListOf<TeamDrawEffect>()
        val job = backgroundScope.launch(dispatcher) { vm.effects.collect { effects += it } }
        vm.onIntent(TeamDrawIntent.Rate(LEO))
        vm.onIntent(TeamDrawIntent.Rate(CARLA))
        assertEquals(
            listOf(TeamDrawEffect.RateGuest("Léo", "Bruno", null, true), TeamDrawEffect.RateMember("carla", true)),
            effects,
        )
        job.cancel()
    }

    private fun member(id: String, skills: TeamSkills? = null, gender: AthleteGender? = null) =
        TeamCardMember(id, id.replaceFirstChar { it.titlecase() }, gender, null, null, skills, 0.0, null, null)

    @Test
    fun `ficha em sequencia passa por quem esta sem ficha e comeca na media`() = runTest {
        val gateway = FakeTeamsGateway(
            cardsResult = SaqzResult.Success(TeamCards(GroupComposition.MIXED, listOf(member("ana", TeamSkills.Average), member("bia"), member("caio")))),
        )
        val vm = SkillCardViewModel(SkillCardTarget("group-1", mode = SkillCardMode.Sequence), gateway)
        assertEquals("Bia", vm.state.value.name)
        assertEquals(1, vm.state.value.position)
        assertEquals(2, vm.state.value.total)
        assertNull(vm.state.value.skills)
        vm.onIntent(SkillCardIntent.Rate(TeamSkill.Attack, 5))
        assertEquals(TeamSkills(5, 3, 3, 3, 3, 3), vm.state.value.skills)
        vm.onIntent(SkillCardIntent.SelectGender(AthleteGender.FEMALE))
        vm.onIntent(SkillCardIntent.Save)
        assertEquals(Triple("bia", TeamSkills(5, 3, 3, 3, 3, 3), AthleteGender.FEMALE), gateway.lastMemberCard)
        assertEquals("Caio", vm.state.value.name)
        assertEquals(2, vm.state.value.position)
    }

    @Test
    fun `nao conheco grava so o genero do convidado`() = runTest {
        val gateway = FakeTeamsGateway()
        val vm = SkillCardViewModel(SkillCardTarget("group-1", guestName = "Léo", hostName = "Bruno", mixed = true, mode = SkillCardMode.Quick), gateway)
        assertTrue(vm.state.value.guest)
        vm.onIntent(SkillCardIntent.SelectGender(AthleteGender.MALE))
        vm.onIntent(SkillCardIntent.Unknown)
        assertEquals(Triple("Léo", null, AthleteGender.MALE), gateway.lastGuestCard)
    }

    @Test
    fun `nao sei sem mudar nada volta sem gravar`() = runTest {
        val gateway = FakeTeamsGateway(cardsResult = SaqzResult.Success(TeamCards(GroupComposition.MEN, listOf(member("bia")))))
        val vm = SkillCardViewModel(SkillCardTarget("group-1", userId = "bia", mode = SkillCardMode.Quick), gateway)
        val effects = mutableListOf<SkillCardEffect>()
        val job = backgroundScope.launch(dispatcher) { vm.effects.collect { effects += it } }
        vm.onIntent(SkillCardIntent.Unknown)
        assertEquals(listOf<SkillCardEffect>(SkillCardEffect.Done), effects)
        assertNull(gateway.lastMemberCard)
        assertFalse(vm.state.value.showGender)
        job.cancel()
    }

    private fun form(answered: Boolean = false) = TeamFeedbackForm(
        "game-1", "2026-12-15T22:00:00Z", "America/Sao_Paulo", "2026-12-23T00:00:00Z",
        listOf(
            FeedbackTeam(1, listOf(FeedbackPlayer(ANA, "Ana", null, true), FeedbackPlayer(LEO, "Léo", "Bruno", false))),
            FeedbackTeam(2, listOf(FeedbackPlayer(BRUNO, "Bruno", null, true))),
        ),
        answered,
    )

    @Test
    fun `pos-jogo com dois times aponta o mais fraco sozinho e envia quem destoou`() = runTest {
        val gateway = FakeTeamsGateway(formResult = SaqzResult.Success(form()), feedbackResult = SaqzResult.Success(TeamFeedbackOutcome(0, 1)))
        val vm = TeamFeedbackViewModel("group-1", "game-1", gateway, FakeGameGateway(), FakeGroupGateway())
        assertEquals(listOf(LEO), vm.state.value.unknownPlayers.map { it.key })
        assertFalse(vm.state.value.canSend)
        vm.onIntent(TeamFeedbackIntent.Answer(balanced = false))
        vm.onIntent(TeamFeedbackIntent.Stronger(2))
        assertEquals(1, vm.state.value.weaker)
        vm.onIntent(TeamFeedbackIntent.Outlier(ANA, OutlierDirection.Below))
        vm.onIntent(TeamFeedbackIntent.Send)
        val answer = gateway.lastAnswer!!
        assertEquals(false, answer.balanced)
        assertEquals(2, answer.strongerTeam)
        assertEquals(1, answer.weakerTeam)
        assertEquals(mapOf(ANA to OutlierDirection.Below), answer.outliers)
        assertEquals(TeamFeedbackDone(balanced = false, adjusted = 0, outliers = 1), vm.state.value.done)
    }

    @Test
    fun `pos-jogo equilibrado nao manda times e pergunta ja respondida fecha`() = runTest {
        val gateway = FakeTeamsGateway(formResult = SaqzResult.Success(form()))
        val vm = TeamFeedbackViewModel("group-1", "game-1", gateway, FakeGameGateway(), FakeGroupGateway())
        vm.onIntent(TeamFeedbackIntent.Answer(balanced = false))
        vm.onIntent(TeamFeedbackIntent.Stronger(1))
        vm.onIntent(TeamFeedbackIntent.Answer(balanced = true))
        vm.onIntent(TeamFeedbackIntent.Send)
        assertNull(gateway.lastAnswer!!.strongerTeam)

        val closed = TeamFeedbackViewModel("group-1", "game-1", FakeTeamsGateway(formResult = SaqzResult.Success(form(answered = true))), FakeGameGateway(), FakeGroupGateway())
        assertTrue(closed.state.value.closed)
        val failing = FakeTeamsGateway(formResult = SaqzResult.Success(form()), feedbackResult = SaqzResult.Failure(TeamsError.Closed))
        val late = TeamFeedbackViewModel("group-1", "game-1", failing, FakeGameGateway(), FakeGroupGateway())
        late.onIntent(TeamFeedbackIntent.Answer(balanced = true))
        late.onIntent(TeamFeedbackIntent.Send)
        assertTrue(late.state.value.closed)
        assertIs<TeamFeedbackState>(late.state.value)
    }
}
