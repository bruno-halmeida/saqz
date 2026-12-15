package br.com.saqz.groups.presentation.whatsappbinding

import br.com.saqz.domain.DataError
import br.com.saqz.domain.GroupId
import br.com.saqz.domain.SaqzResult
import br.com.saqz.domain.ValidationDetails
import br.com.saqz.groups.domain.communication.CommunicationError
import br.com.saqz.groups.domain.communication.GroupWhatsAppBinding
import br.com.saqz.groups.domain.communication.GroupWhatsAppGateway
import br.com.saqz.groups.domain.communication.GroupWhatsAppStatus
import br.com.saqz.groups.presentation.FakeGroupWhatsAppGateway
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class WhatsAppBindingViewModelTest {
    @Test
    fun pastedMessageKeepsOnlyTheWhatsAppInvite() {
        val url = "https://chat.whatsapp.com/AbCd123456"
        assertEquals(url, whatsAppInviteFromText("Entre no vôlei $url?mode=abc"))
        assertEquals(url, whatsAppInviteFromText("chat.whatsapp.com/invite/AbCd123456"))
        assertEquals(null, whatsAppInviteFromText("https://fakechat.whatsapp.com/AbCd123456"))
        assertEquals(null, whatsAppInviteFromText("12345678901234"))
    }

    @Test
    fun resumeWebApprovalThenConfirmTheActualListSend() = runTest {
        val link = "https://chat.whatsapp.com/AbCd123456"
        val pending = GroupWhatsAppBinding(false, "123@g.us", "Quadra", GroupWhatsAppStatus.PENDING_APPROVAL, link)
        val gateway = FakeGroupWhatsAppGateway(binding = pending)
        val active = gateway.linked.copy(listSent = true)
        gateway.linked = pending.copy(pendingInviteLink = null)
        val vm = WhatsAppBindingViewModel("group-1", gateway)
        vm.onIntent(WhatsAppBindingIntent.Link)
        assertFalse(vm.state.value.bound)
        assertEquals(link, vm.state.value.inviteLink)
        assertEquals(null, vm.state.value.confirmedGroupName)
        gateway.linked = active
        vm.onIntent(WhatsAppBindingIntent.Link)
        assertTrue(vm.state.value.listSent)
        assertEquals(listOf(link, link), gateway.linkCalls.map { it.second })
        assertEquals("", vm.state.value.inviteLink)
    }

    @BeforeTest fun setup() { Dispatchers.setMain(UnconfinedTestDispatcher()) }

    @AfterTest fun close() { Dispatchers.resetMain() }

    @Test fun loadShowsActiveBindingFromGateway() = runTest {
        val gateway = FakeGroupWhatsAppGateway(
            binding = GroupWhatsAppBinding(true, "123@g.us", "Vôlei do CERET", GroupWhatsAppStatus.ACTIVE),
        )
        val viewModel = WhatsAppBindingViewModel("group-1", gateway)
        assertEquals(listOf(GroupId("group-1")), gateway.bindingCalls)
        val state = viewModel.state.value
        assertFalse(state.loading)
        assertFalse(state.error)
        assertTrue(state.bound)
        assertEquals("Vôlei do CERET", state.groupName)
        assertEquals(GroupWhatsAppStatus.ACTIVE, state.status)
    }

    @Test fun conflictOnLinkExplainsTheGroupIsAlreadyLinked() = runTest {
        val gateway = FakeGroupWhatsAppGateway(shouldFail = false)
        val viewModel = WhatsAppBindingViewModel("group-1", gateway)
        gateway.shouldFail = true
        gateway.failureCause = DataError.Conflict
        viewModel.onIntent(WhatsAppBindingIntent.ChangeInviteLink("https://chat.whatsapp.com/ABC"))
        viewModel.onIntent(WhatsAppBindingIntent.Link)

        val state = viewModel.state.value
        assertTrue(state.error)
        assertTrue(state.saveFailed)
        assertTrue(state.conflict)
    }

    @Test fun validationOnLinkSaysTheLinkIsInvalid() = runTest {
        val gateway = FakeGroupWhatsAppGateway(shouldFail = false)
        val viewModel = WhatsAppBindingViewModel("group-1", gateway)
        gateway.shouldFail = true
        gateway.failureCause = DataError.Validation(ValidationDetails(emptyList(), emptyMap()))
        viewModel.onIntent(WhatsAppBindingIntent.ChangeInviteLink("htt"))
        viewModel.onIntent(WhatsAppBindingIntent.Link)

        val state = viewModel.state.value
        assertTrue(state.invalidLink)
        assertFalse(state.conflict)
    }

    @Test fun helpOpensOnlyOnRequestEvenOnFirstVisit() = runTest {
        val viewModel = WhatsAppBindingViewModel("group-1", FakeGroupWhatsAppGateway())
        assertFalse(viewModel.state.value.howItWorksOpen)
        viewModel.onIntent(WhatsAppBindingIntent.OpenHowItWorks)
        assertTrue(viewModel.state.value.howItWorksOpen)
        viewModel.onIntent(WhatsAppBindingIntent.CloseHowItWorks)
        assertFalse(viewModel.state.value.howItWorksOpen)
    }

    @Test fun unboundGroupLoadsAsNoneWithEmptyInvite() = runTest {
        val viewModel = WhatsAppBindingViewModel("group-1", FakeGroupWhatsAppGateway())
        val state = viewModel.state.value
        assertFalse(state.loading)
        assertFalse(state.bound)
        assertEquals(GroupWhatsAppStatus.NONE, state.status)
        assertEquals("", state.inviteLink)
    }

    @Test fun loadFailureShowsErrorAndStaysUnbound() = runTest {
        val viewModel = WhatsAppBindingViewModel("group-1", FakeGroupWhatsAppGateway(shouldFail = true))
        val state = viewModel.state.value
        assertFalse(state.loading)
        assertTrue(state.error)
        assertFalse(state.bound)
    }

    @Test fun blankLinkIsIgnoredWithoutCallingGatewayOrEmitting() = runTest {
        val gateway = FakeGroupWhatsAppGateway()
        val viewModel = WhatsAppBindingViewModel("group-1", gateway)
        viewModel.onIntent(WhatsAppBindingIntent.ChangeInviteLink("   "))
        viewModel.onIntent(WhatsAppBindingIntent.Link)
        assertTrue(gateway.linkCalls.isEmpty())
        assertFalse(viewModel.state.value.saving)
        assertFalse(viewModel.state.value.error)
    }

    @Test fun linkSendsInviteAndConfirmsReturnedGroupName() = runTest {
        val gateway = FakeGroupWhatsAppGateway(
            linked = GroupWhatsAppBinding(true, "123@g.us", "Vôlei do CERET", GroupWhatsAppStatus.ACTIVE),
        )
        val viewModel = WhatsAppBindingViewModel("group-1", gateway)
        viewModel.onIntent(WhatsAppBindingIntent.ChangeInviteLink("https://chat.whatsapp.com/abc"))
        viewModel.onIntent(WhatsAppBindingIntent.Link)
        assertEquals(listOf(GroupId("group-1") to "https://chat.whatsapp.com/abc"), gateway.linkCalls)
        val state = viewModel.state.value
        assertTrue(state.bound)
        assertEquals(GroupWhatsAppStatus.ACTIVE, state.status)
        assertEquals("Vôlei do CERET", state.confirmedGroupName)
        assertEquals("", state.inviteLink)
        assertFalse(state.saving)
        assertEquals(WhatsAppBindingEffect.Saved, viewModel.effects.first())
    }

    @Test fun linkFailureShowsErrorAndKeepsTypedInvite() = runTest {
        val gateway = FakeGroupWhatsAppGateway(shouldFail = true)
        val viewModel = WhatsAppBindingViewModel("group-1", gateway)
        viewModel.onIntent(WhatsAppBindingIntent.ChangeInviteLink("chat.whatsapp.com/abc"))
        viewModel.onIntent(WhatsAppBindingIntent.Link)
        val state = viewModel.state.value
        assertTrue(state.error)
        assertFalse(state.saving)
        assertEquals("chat.whatsapp.com/abc", state.inviteLink)
    }

    @Test fun disablingActiveBindingPersistsDisabledState() = runTest {
        val gateway = FakeGroupWhatsAppGateway(
            binding = GroupWhatsAppBinding(true, "123@g.us", "Vôlei do CERET", GroupWhatsAppStatus.ACTIVE),
        )
        val viewModel = WhatsAppBindingViewModel("group-1", gateway)
        viewModel.onIntent(WhatsAppBindingIntent.SetEnabled(false))
        assertEquals(listOf(GroupId("group-1") to false), gateway.enabledCalls)
        assertEquals(GroupWhatsAppStatus.DISABLED, viewModel.state.value.status)
        assertTrue(viewModel.state.value.bound)
        assertEquals(WhatsAppBindingEffect.Saved, viewModel.effects.first())
    }

    @Test fun enablingDisabledBindingRetakesActiveState() = runTest {
        val gateway = FakeGroupWhatsAppGateway(
            binding = GroupWhatsAppBinding(true, "123@g.us", "Vôlei do CERET", GroupWhatsAppStatus.DISABLED),
        )
        val viewModel = WhatsAppBindingViewModel("group-1", gateway)
        viewModel.onIntent(WhatsAppBindingIntent.SetEnabled(true))
        assertEquals(listOf(GroupId("group-1") to true), gateway.enabledCalls)
        assertEquals(GroupWhatsAppStatus.ACTIVE, viewModel.state.value.status)
    }

    @Test fun enableIntentIsIgnoredWhenThereIsNoBinding() = runTest {
        val gateway = FakeGroupWhatsAppGateway()
        val viewModel = WhatsAppBindingViewModel("group-1", gateway)
        viewModel.onIntent(WhatsAppBindingIntent.SetEnabled(true))
        assertTrue(gateway.enabledCalls.isEmpty())
        assertEquals(GroupWhatsAppStatus.NONE, viewModel.state.value.status)
    }

    // O servidor nunca limpa a quebra ao reabilitar: o vínculo quebrado volta colando o link de novo.
    @Test fun brokenBindingIsRetakenByLinkingAgainNotByToggling() = runTest {
        val gateway = FakeGroupWhatsAppGateway(
            binding = GroupWhatsAppBinding(true, "123@g.us", "Vôlei do CERET", GroupWhatsAppStatus.BROKEN),
        )
        val viewModel = WhatsAppBindingViewModel("group-1", gateway)
        assertEquals(false, viewModel.state.value.canToggle)
        viewModel.onIntent(WhatsAppBindingIntent.SetEnabled(true))
        assertTrue(gateway.enabledCalls.isEmpty())

        viewModel.onIntent(WhatsAppBindingIntent.ChangeInviteLink("https://chat.whatsapp.com/AbCdEf123456"))
        viewModel.onIntent(WhatsAppBindingIntent.Link)

        assertEquals(listOf(GroupId("group-1") to "https://chat.whatsapp.com/AbCdEf123456"), gateway.linkCalls)
        assertEquals(GroupWhatsAppStatus.ACTIVE, viewModel.state.value.status)
    }
}
