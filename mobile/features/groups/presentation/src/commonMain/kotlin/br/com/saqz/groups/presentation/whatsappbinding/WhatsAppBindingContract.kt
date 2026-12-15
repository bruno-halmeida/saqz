package br.com.saqz.groups.presentation.whatsappbinding

import androidx.compose.runtime.Immutable
import br.com.saqz.groups.domain.communication.GroupWhatsAppStatus

/**
 * O vínculo do grupo Saqz com o grupo do WhatsApp. `loading` cobre só a leitura inicial;
 * `saving` cobre vincular/reabilitar/desabilitar. `confirmedGroupName` é o nome devolvido
 * pelo backend no vínculo, exibido como confirmação do grupo que entrou.
 */
@Immutable
data class WhatsAppBindingState(
    val loading: Boolean = true,
    val saving: Boolean = false,
    val error: Boolean = false,
    /** O erro veio de gravar (vincular/ligar), não de carregar: o texto muda. */
    val saveFailed: Boolean = false,
    /** 409: o grupo do WhatsApp já está vinculado a outro grupo do Saqz. */
    val conflict: Boolean = false,
    /** 422 ao vincular: o link colado não é um convite de grupo do WhatsApp; repetir não adianta. */
    val invalidLink: Boolean = false,
    val bound: Boolean = false,
    val groupName: String? = null,
    val status: GroupWhatsAppStatus = GroupWhatsAppStatus.NONE,
    val inviteLink: String = "",
    val confirmedGroupName: String? = null,
    val listSent: Boolean = false,
    /** Folha "Como funciona": abre pelo link da tela. */
    val howItWorksOpen: Boolean = false,
) {
    // Quebrado não volta pelo toggle (o servidor nunca limpa a quebra): só colando o link de novo.
    val canToggle: Boolean = bound && (status == GroupWhatsAppStatus.ACTIVE || status == GroupWhatsAppStatus.DISABLED)
}

sealed interface WhatsAppBindingIntent {
    data object Load : WhatsAppBindingIntent

    data class ChangeInviteLink(val value: String) : WhatsAppBindingIntent

    data object Link : WhatsAppBindingIntent

    data class SetEnabled(val enabled: Boolean) : WhatsAppBindingIntent

    data object OpenHowItWorks : WhatsAppBindingIntent

    data object CloseHowItWorks : WhatsAppBindingIntent
}

sealed interface WhatsAppBindingEffect {
    /** Confirmação transitória de que o vínculo ou o estado foi persistido. */
    data object Saved : WhatsAppBindingEffect
}

// Extrai apenas o convite, mesmo que o WhatsApp tenha copiado uma mensagem inteira.
private val invitePattern = Regex(
    """(?:^|[^A-Za-z0-9_.-])(?:https?://)?chat\.whatsapp\.com/(?:invite/)?([A-Za-z0-9]{10,50})(?![A-Za-z0-9])""",
    RegexOption.IGNORE_CASE,
)

internal fun whatsAppInviteFromText(text: String): String? =
    invitePattern.find(text)?.groupValues?.get(1)?.let { "https://chat.whatsapp.com/$it" }
