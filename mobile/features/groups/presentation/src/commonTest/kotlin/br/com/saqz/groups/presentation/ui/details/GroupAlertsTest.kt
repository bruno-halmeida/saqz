package br.com.saqz.groups.presentation.ui.details

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import br.com.saqz.groups.domain.communication.GroupWhatsAppStatus
import br.com.saqz.groups.presentation.details.GroupDetailsIntent
import br.com.saqz.groups.presentation.ui.finance.PixKeyNoticeTags
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class GroupAlertsTest {
    @Test
    fun unlinkedGroupPutsWhatsAppRightAfterTheGameAndBeforePixEvenForAnExistingGroup() = runComposeUiTest {
        val intents = mutableListOf<GroupDetailsIntent>()
        setDetailsScreen(
            GroupDetailsPreviewData.admin.copy(whatsApp = GroupWhatsAppStatus.NONE, pixKeyNotice = true),
            onIntent = intents::add,
        )

        val alert = onNodeWithTag(GroupDetailsTags.WhatsAppAlert).performScrollTo().assertIsDisplayed().fetchSemanticsNode()
        val game = onNodeWithTag(GroupDetailsTags.Hero).fetchSemanticsNode()
        // Redesenho do organizador: o cartão do jogo começa onde a barra azul termina e o alerta vem logo abaixo dele.
        assertTrue(game.boundsInRoot.bottom <= alert.boundsInRoot.top)
        val pix = onNodeWithTag(GroupDetailsTags.PixKeyNotice).fetchSemanticsNode()
        assertTrue(alert.boundsInRoot.bottom <= pix.boundsInRoot.top)
        onNodeWithText("Conectar WhatsApp").performScrollTo().performClick()
        onNodeWithTag(PixKeyNoticeTags.Action).performScrollTo().performClick()
        assertEquals(listOf(GroupDetailsIntent.OpenWhatsApp, GroupDetailsIntent.OpenPixSetup), intents)
        onAllNodesWithText("Deixe o grupo redondo").assertCountEquals(0)
    }

    @Test
    fun brokenLinkOffersReconnection() = checkAction(GroupWhatsAppStatus.BROKEN, "Reconectar WhatsApp")

    @Test
    fun pendingApprovalDoesNotAskForAnotherInvite() = checkAction(GroupWhatsAppStatus.PENDING_APPROVAL, "Conferir aprovação")

    @Test
    fun pausedMessagesOfferReactivation() = checkAction(GroupWhatsAppStatus.DISABLED, "Ver como reativar")

    private fun checkAction(status: GroupWhatsAppStatus, label: String) = runComposeUiTest {
        val intents = mutableListOf<GroupDetailsIntent>()
        setDetailsScreen(GroupDetailsPreviewData.admin.copy(whatsApp = status), onlyOwnedGroup = true, onIntent = intents::add)
        onNodeWithText(label).performScrollTo().assertIsDisplayed().performClick()
        assertEquals(GroupDetailsIntent.OpenWhatsApp, intents.single())
    }

    @Test
    fun activeGroupKeepsManagementWithoutSetupPrompts() = runComposeUiTest {
        setDetailsScreen(GroupDetailsPreviewData.admin.copy(whatsApp = GroupWhatsAppStatus.ACTIVE), onlyOwnedGroup = true)
        onNodeWithTag(GroupDetailsTags.WhatsAppAlert).assertDoesNotExist()
        onNodeWithTag(GroupDetailsTags.ManageWhatsApp).assertExists()
        onNodeWithTag(GroupDetailsTags.PixKeyNotice).assertDoesNotExist()
        onAllNodesWithText("Deixe o grupo redondo").assertCountEquals(0)
    }

    @Test
    fun unknownOrUnavailableBindingDoesNotPromptConnection() = runComposeUiTest {
        setDetailsScreen(GroupDetailsPreviewData.admin.copy(whatsApp = null))
        onNodeWithTag(GroupDetailsTags.WhatsAppAlert).assertDoesNotExist()
    }

    @Test
    fun athletesNeverSeeAdminAlerts() = runComposeUiTest {
        setDetailsScreen(GroupDetailsPreviewData.member.copy(whatsApp = GroupWhatsAppStatus.NONE, pixKeyNotice = true))
        onNodeWithTag(GroupDetailsTags.WhatsAppAlert).assertDoesNotExist()
        onNodeWithTag(GroupDetailsTags.PixKeyNotice).assertDoesNotExist()
    }
}
