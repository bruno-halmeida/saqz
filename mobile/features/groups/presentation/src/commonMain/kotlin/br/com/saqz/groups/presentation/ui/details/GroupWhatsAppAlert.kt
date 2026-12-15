package br.com.saqz.groups.presentation.ui.details

import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import br.com.saqz.designsystem.SaqzTextLink
import br.com.saqz.designsystem.SaqzIcon
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.communication.GroupWhatsAppStatus
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.group_whatsapp_broken
import br.com.saqz.groups.resources.group_whatsapp_broken_body
import br.com.saqz.groups.resources.group_whatsapp_check
import br.com.saqz.groups.resources.group_whatsapp_connect
import br.com.saqz.groups.resources.group_whatsapp_disabled
import br.com.saqz.groups.resources.group_whatsapp_disabled_body
import br.com.saqz.groups.resources.group_whatsapp_enable
import br.com.saqz.groups.resources.group_whatsapp_none
import br.com.saqz.groups.resources.group_whatsapp_none_body
import br.com.saqz.groups.resources.group_whatsapp_pending
import br.com.saqz.groups.resources.group_whatsapp_pending_body
import br.com.saqz.groups.resources.group_whatsapp_reconnect
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private data class AlertCopy(val title: StringResource, val body: StringResource, val action: StringResource)

/**
 * O WhatsApp do grupo que ainda não está ativo, numa nota compacta logo abaixo do cartão do jogo (só gestor): o porquê
 * e a ação certa ("Conectar", "Reconectar", "Verificar", "Ativar"). Ativo não tem alerta — vira a linha "WhatsApp ·
 * Conectado" de "Gerenciar grupo".
 */
@Composable
internal fun GroupWhatsAppAlert(status: GroupWhatsAppStatus?, onOpen: () -> Unit) {
    val copy = when (status) {
        null, GroupWhatsAppStatus.ACTIVE -> return
        GroupWhatsAppStatus.NONE -> AlertCopy(
            Res.string.group_whatsapp_none, Res.string.group_whatsapp_none_body, Res.string.group_whatsapp_connect,
        )
        GroupWhatsAppStatus.BROKEN -> AlertCopy(
            Res.string.group_whatsapp_broken, Res.string.group_whatsapp_broken_body, Res.string.group_whatsapp_reconnect,
        )
        GroupWhatsAppStatus.PENDING_APPROVAL -> AlertCopy(
            Res.string.group_whatsapp_pending, Res.string.group_whatsapp_pending_body, Res.string.group_whatsapp_check,
        )
        GroupWhatsAppStatus.DISABLED -> AlertCopy(
            Res.string.group_whatsapp_disabled, Res.string.group_whatsapp_disabled_body, Res.string.group_whatsapp_enable,
        )
    }
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    // Sem grupo ligado é convite (nota azul suave, como no protótipo); vínculo quebrado, pendente ou desligado é aviso.
    val suggestion = status == GroupWhatsAppStatus.NONE
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(GroupDetailsTags.WhatsAppAlert)
            .background(
                if (suggestion) colors.surfaceSoft else colors.warning.copy(alpha = WarningAlpha),
                RoundedCornerShape(metrics.cardRadius),
            )
            .padding(start = metrics.horizontalPadding, end = metrics.subGrid, top = metrics.grid, bottom = metrics.grid),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(metrics.blockGap),
    ) {
        Row(
            modifier = Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(metrics.grid),
        ) {
            SaqzIcon(
                if (suggestion) SaqzIcons.MessageSquare else SaqzIcons.CircleAlert,
                tint = if (suggestion) colors.primary else colors.warningForeground,
            )
            Column(verticalArrangement = Arrangement.spacedBy(metrics.subGrid / 2)) {
                Text(
                    stringResource(copy.title),
                    style = SaqzTheme.typography.support.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                )
                Text(stringResource(copy.body), style = SaqzTheme.typography.support, color = colors.textSecondary)
            }
        }
        SaqzTextLink(
            label = stringResource(copy.action),
            onClick = onOpen,
            style = SaqzTheme.typography.support.copy(fontWeight = FontWeight.Bold),
            touchTarget = true,
            modifier = Modifier.testTag(GroupDetailsTags.WhatsAppAlertAction),
        )
    }
}

private const val WarningAlpha = 0.16f
