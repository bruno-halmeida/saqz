package br.com.saqz.groups.presentation.whatsappbinding

import br.com.saqz.groups.resources.whatsapp_binding_pending_help
import br.com.saqz.groups.resources.whatsapp_binding_check
import br.com.saqz.groups.resources.whatsapp_binding_list_sent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import br.com.saqz.groups.resources.whatsapp_binding_paste
import br.com.saqz.groups.resources.whatsapp_binding_paste_failed
import br.com.saqz.groups.resources.whatsapp_binding_copy_steps
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzButtonVariant
import br.com.saqz.designsystem.SaqzChipTone
import br.com.saqz.designsystem.SaqzInput
import br.com.saqz.designsystem.SaqzSpinner
import br.com.saqz.designsystem.SaqzTopAppBar
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.communication.GroupWhatsAppStatus
import br.com.saqz.groups.presentation.ui.components.GroupFormCard
import br.com.saqz.groups.presentation.ui.components.HowItWorksContent
import br.com.saqz.groups.presentation.ui.components.HowItWorksSheet
import br.com.saqz.groups.presentation.ui.components.HowItWorksStatus
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.how_it_works_link
import br.com.saqz.groups.resources.whatsapp_binding_confirmation
import br.com.saqz.groups.resources.whatsapp_binding_disable_action
import br.com.saqz.groups.resources.whatsapp_binding_empty_description
import br.com.saqz.groups.resources.whatsapp_binding_empty_title
import br.com.saqz.groups.resources.whatsapp_binding_enable_action
import br.com.saqz.groups.resources.whatsapp_binding_conflict
import br.com.saqz.groups.resources.whatsapp_binding_invalid_link
import br.com.saqz.groups.resources.whatsapp_binding_error
import br.com.saqz.groups.resources.whatsapp_binding_save_error
import br.com.saqz.groups.resources.whatsapp_binding_group_label
import br.com.saqz.groups.resources.whatsapp_binding_invite_label
import br.com.saqz.groups.resources.whatsapp_binding_invite_placeholder
import br.com.saqz.groups.resources.whatsapp_binding_link_action
import br.com.saqz.groups.resources.whatsapp_binding_retry
import br.com.saqz.groups.resources.whatsapp_binding_status_active
import br.com.saqz.groups.resources.whatsapp_binding_relink_description
import br.com.saqz.groups.resources.whatsapp_binding_relink_title
import br.com.saqz.groups.resources.whatsapp_binding_status_broken
import br.com.saqz.groups.resources.whatsapp_binding_status_disabled
import br.com.saqz.groups.resources.whatsapp_binding_title
import br.com.saqz.groups.resources.whatsapp_how_intro
import br.com.saqz.groups.resources.whatsapp_how_not
import br.com.saqz.groups.resources.whatsapp_how_not_label
import br.com.saqz.groups.resources.whatsapp_how_status_label
import br.com.saqz.groups.resources.whatsapp_how_status_pending
import br.com.saqz.groups.resources.whatsapp_how_step_1
import br.com.saqz.groups.resources.whatsapp_how_step_2
import br.com.saqz.groups.resources.whatsapp_how_step_3
import br.com.saqz.groups.resources.whatsapp_how_steps_label
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal object WhatsAppBindingTags {
    const val Loading = "whatsapp-binding-loading"
    const val Error = "whatsapp-binding-error"
    const val Retry = "whatsapp-binding-retry"
    const val Empty = "whatsapp-binding-empty"
    const val Relink = "whatsapp-binding-relink"
    const val Paste = "whatsapp-binding-paste"
    const val InviteLink = "whatsapp-binding-invite-link"
    const val Link = "whatsapp-binding-link"
    const val GroupName = "whatsapp-binding-group-name"
    const val Status = "whatsapp-binding-status"
    const val Toggle = "whatsapp-binding-toggle"
    const val Confirmation = "whatsapp-binding-confirmation"
    const val HowItWorks = "whatsapp-binding-how-it-works"
}

/**
 * Configurações avançadas do gestor: colar o link de convite, confirmar o nome do grupo
 * devolvido pelo backend e desabilitar/reabilitar o canal. Tela pura — recebe o estado e
 * devolve intents; quem fala com a rede é a ViewModel.
 */
@Composable
fun WhatsAppBindingScreen(
    state: WhatsAppBindingState,
    onIntent: (WhatsAppBindingIntent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = SaqzTheme.metrics
    // Box por causa da folha "Como funciona": overlay na mesma janela, por cima da coluna.
    Box(modifier = modifier.fillMaxSize().background(SaqzTheme.colors.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            SaqzTopAppBar(title = stringResource(Res.string.whatsapp_binding_title), onBack = onBack)
            if (state.loading) {
                Box(
                    modifier = Modifier.fillMaxSize().testTag(WhatsAppBindingTags.Loading),
                    contentAlignment = Alignment.Center,
                ) {
                    SaqzSpinner()
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = metrics.horizontalPadding, vertical = metrics.grid),
                    verticalArrangement = Arrangement.spacedBy(metrics.blockGap),
                ) {
                    if (state.error) WhatsAppBindingError(state, onRetry = { onIntent(WhatsAppBindingIntent.Load) })
                    state.confirmedGroupName?.let { WhatsAppBindingConfirmation(it) }
                    if (state.listSent) {
                        Text(stringResource(Res.string.whatsapp_binding_list_sent), color = SaqzTheme.colors.successForeground)
                    }
                    when {
                        state.status == GroupWhatsAppStatus.PENDING_APPROVAL -> WhatsAppBindingLinkForm(
                            state, onIntent,
                            stringResource(Res.string.whatsapp_how_status_pending),
                            stringResource(Res.string.whatsapp_binding_pending_help, state.groupName.orEmpty()),
                            WhatsAppBindingTags.Empty,
                        )
                        state.bound -> WhatsAppBindingBound(state, onIntent)
                        else -> WhatsAppBindingEmpty(state, onIntent)
                    }
                    // O número do Saqz saiu do grupo: reabilitar não traz de volta, colar o link sim.
                    if (state.bound && state.status == GroupWhatsAppStatus.BROKEN) WhatsAppBindingRelink(state, onIntent)
                    SaqzButton(
                        label = stringResource(Res.string.how_it_works_link),
                        onClick = { onIntent(WhatsAppBindingIntent.OpenHowItWorks) },
                        variant = SaqzButtonVariant.Ghost,
                        fullWidth = true,
                        modifier = Modifier.testTag(WhatsAppBindingTags.HowItWorks),
                    )
                }
            }
        }
        HowItWorksSheet(
            open = state.howItWorksOpen,
            content = whatsAppHowItWorks(),
            onClose = { onIntent(WhatsAppBindingIntent.CloseHowItWorks) },
        )
    }
}

/** O texto da folha do WhatsApp: onde pegar o link, que um número do Saqz entra no grupo, o que ele manda e os estados. */
@Composable
private fun whatsAppHowItWorks() = HowItWorksContent(
    intro = stringResource(Res.string.whatsapp_how_intro),
    stepsLabel = stringResource(Res.string.whatsapp_how_steps_label),
    steps = listOf(
        stringResource(Res.string.whatsapp_how_step_1),
        stringResource(Res.string.whatsapp_how_step_2),
        stringResource(Res.string.whatsapp_how_step_3),
    ),
    notLabel = stringResource(Res.string.whatsapp_how_not_label),
    notHappening = stringResource(Res.string.whatsapp_how_not),
    statusLabel = stringResource(Res.string.whatsapp_how_status_label),
    statuses = listOf(
        HowItWorksStatus(stringResource(Res.string.whatsapp_binding_status_active), SaqzChipTone.Success),
        HowItWorksStatus(stringResource(Res.string.whatsapp_how_status_pending), SaqzChipTone.Warning),
        HowItWorksStatus(stringResource(Res.string.whatsapp_binding_status_broken), SaqzChipTone.Error),
    ),
)

@Composable
private fun WhatsAppBindingError(state: WhatsAppBindingState, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().testTag(WhatsAppBindingTags.Error),
        verticalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.blockGap),
    ) {
        Text(
            text = stringResource(
                when {
                    state.conflict -> Res.string.whatsapp_binding_conflict
                    state.invalidLink -> Res.string.whatsapp_binding_invalid_link
                    state.saveFailed -> Res.string.whatsapp_binding_save_error
                    else -> Res.string.whatsapp_binding_error
                },
            ),
            style = SaqzTheme.typography.support,
            color = SaqzTheme.colors.errorForeground,
        )
        if (!state.conflict && !state.invalidLink) SaqzButton(
            label = stringResource(Res.string.whatsapp_binding_retry),
            onClick = onRetry,
            variant = SaqzButtonVariant.Secondary,
            modifier = Modifier.testTag(WhatsAppBindingTags.Retry),
        )
    }
}

@Composable
private fun WhatsAppBindingConfirmation(groupName: String) {
    Text(
        text = stringResource(Res.string.whatsapp_binding_confirmation, groupName),
        style = SaqzTheme.typography.support,
        color = SaqzTheme.colors.primary,
        modifier = Modifier.testTag(WhatsAppBindingTags.Confirmation),
    )
}

@Composable
private fun WhatsAppBindingEmpty(state: WhatsAppBindingState, onIntent: (WhatsAppBindingIntent) -> Unit) =
    WhatsAppBindingLinkForm(
        state = state,
        onIntent = onIntent,
        title = stringResource(Res.string.whatsapp_binding_empty_title),
        hint = stringResource(Res.string.whatsapp_binding_empty_description),
        tag = WhatsAppBindingTags.Empty,
    )

@Composable
private fun WhatsAppBindingRelink(state: WhatsAppBindingState, onIntent: (WhatsAppBindingIntent) -> Unit) =
    WhatsAppBindingLinkForm(
        state = state,
        onIntent = onIntent,
        title = stringResource(Res.string.whatsapp_binding_relink_title),
        hint = stringResource(Res.string.whatsapp_binding_relink_description),
        tag = WhatsAppBindingTags.Relink,
    )

@Suppress("DEPRECATION")
@Composable
private fun WhatsAppBindingLinkForm(
    state: WhatsAppBindingState,
    onIntent: (WhatsAppBindingIntent) -> Unit,
    title: String,
    hint: String,
    tag: String,
) {
    GroupFormCard(
        title = title,
        hint = hint,
        modifier = Modifier.testTag(tag),
    ) {
        if (state.status == GroupWhatsAppStatus.PENDING_APPROVAL && state.inviteLink.isNotBlank() && !state.invalidLink) {
            SaqzButton(
                label = stringResource(Res.string.whatsapp_binding_check),
                onClick = { onIntent(WhatsAppBindingIntent.Link) },
                enabled = !state.saving,
                loading = state.saving,
                fullWidth = true,
                modifier = Modifier.testTag(WhatsAppBindingTags.Link),
            )
            return@GroupFormCard
        }
        val clipboard = LocalClipboardManager.current
        var pasteFailed by remember(state.inviteLink) { mutableStateOf(false) }
        Text(
            stringResource(Res.string.whatsapp_binding_copy_steps),
            style = SaqzTheme.typography.support,
            color = SaqzTheme.colors.textSecondary,
        )
        SaqzButton(
            label = stringResource(Res.string.whatsapp_binding_paste),
            onClick = {
                val invite = runCatching { whatsAppInviteFromText(clipboard.getText()?.text.orEmpty()) }.getOrNull()
                pasteFailed = invite == null
                if (invite != null) onIntent(WhatsAppBindingIntent.ChangeInviteLink(invite))
            },
            enabled = !state.saving,
            fullWidth = true,
            variant = SaqzButtonVariant.Secondary,
            modifier = Modifier.testTag(WhatsAppBindingTags.Paste),
        )
        if (pasteFailed) {
            Text(
                stringResource(Res.string.whatsapp_binding_paste_failed),
                style = SaqzTheme.typography.support,
                color = SaqzTheme.colors.errorForeground,
            )
        }
        SaqzInput(
            value = state.inviteLink,
            onValueChange = { onIntent(WhatsAppBindingIntent.ChangeInviteLink(it)) },
            label = stringResource(Res.string.whatsapp_binding_invite_label),
            placeholder = stringResource(Res.string.whatsapp_binding_invite_placeholder),
            enabled = !state.saving,
            modifier = Modifier.testTag(WhatsAppBindingTags.InviteLink),
        )
        SaqzButton(
            label = stringResource(Res.string.whatsapp_binding_link_action),
            onClick = { onIntent(WhatsAppBindingIntent.Link) },
            enabled = state.inviteLink.isNotBlank() && !state.saving,
            loading = state.saving,
            fullWidth = true,
            modifier = Modifier.testTag(WhatsAppBindingTags.Link),
        )
    }
}

@Composable
private fun WhatsAppBindingBound(state: WhatsAppBindingState, onIntent: (WhatsAppBindingIntent) -> Unit) {
    GroupFormCard(title = stringResource(Res.string.whatsapp_binding_group_label)) {
        Text(
            text = state.groupName.orEmpty(),
            style = SaqzTheme.typography.body,
            color = SaqzTheme.colors.textPrimary,
            modifier = Modifier.testTag(WhatsAppBindingTags.GroupName),
        )
        Text(
            text = stringResource(state.status.label()),
            style = SaqzTheme.typography.support,
            color = SaqzTheme.colors.textSecondary,
            modifier = Modifier.testTag(WhatsAppBindingTags.Status),
        )
        val active = state.status == GroupWhatsAppStatus.ACTIVE
        if (state.canToggle) SaqzButton(
            label = stringResource(
                if (active) Res.string.whatsapp_binding_disable_action else Res.string.whatsapp_binding_enable_action,
            ),
            onClick = { onIntent(WhatsAppBindingIntent.SetEnabled(!active)) },
            variant = SaqzButtonVariant.Secondary,
            enabled = !state.saving,
            loading = state.saving,
            fullWidth = true,
            modifier = Modifier.testTag(WhatsAppBindingTags.Toggle),
        )
    }
}

private fun GroupWhatsAppStatus.label(): StringResource = when (this) {
    GroupWhatsAppStatus.PENDING_APPROVAL -> Res.string.whatsapp_how_status_pending
    GroupWhatsAppStatus.ACTIVE -> Res.string.whatsapp_binding_status_active
    GroupWhatsAppStatus.DISABLED -> Res.string.whatsapp_binding_status_disabled
    GroupWhatsAppStatus.BROKEN -> Res.string.whatsapp_binding_status_broken
    GroupWhatsAppStatus.NONE -> Res.string.whatsapp_binding_empty_title
}

@Preview
@Composable
private fun WhatsAppBindingNonePreview() = SaqzTheme {
    WhatsAppBindingScreen(
        state = WhatsAppBindingState(loading = false, inviteLink = "chat.whatsapp.com/abc123"),
        onIntent = {},
        onBack = {},
    )
}

@Preview
@Composable
private fun WhatsAppBindingActivePreview() = SaqzTheme {
    WhatsAppBindingScreen(
        state = WhatsAppBindingState(
            loading = false,
            bound = true,
            groupName = "Vôlei do CERET",
            status = GroupWhatsAppStatus.ACTIVE,
        ),
        onIntent = {},
        onBack = {},
    )
}

@Preview
@Composable
private fun WhatsAppBindingBrokenPreview() = SaqzTheme {
    WhatsAppBindingScreen(
        state = WhatsAppBindingState(
            loading = false,
            bound = true,
            groupName = "Vôlei do CERET",
            status = GroupWhatsAppStatus.BROKEN,
        ),
        onIntent = {},
        onBack = {},
    )
}
