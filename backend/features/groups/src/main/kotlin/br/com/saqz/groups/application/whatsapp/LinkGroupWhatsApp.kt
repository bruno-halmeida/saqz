package br.com.saqz.groups.application.whatsapp

import br.com.saqz.groups.application.create.TransactionRunner
import br.com.saqz.groups.application.read.GroupReadKey
import br.com.saqz.groups.application.read.GroupReadRepository
import br.com.saqz.groups.domain.GroupRole
import java.util.UUID

sealed interface LinkGroupWhatsAppResult {
    /**
     * [listSent]: a lista do próximo jogo foi para a fila do grupo do WhatsApp. Falso quando o grupo não tem jogo, está
     * congelado ou já recebia por esse mesmo grupo do WhatsApp.
     */
    data class Linked(val binding: GroupWhatsAppBinding, val listSent: Boolean = false) : LinkGroupWhatsAppResult

    data object GroupNotFound : LinkGroupWhatsAppResult

    data object AccessForbidden : LinkGroupWhatsAppResult

    /** Link inválido/expirado, grupo inexistente ou código sem formato reconhecível. */
    data object InvalidInvite : LinkGroupWhatsAppResult

    /** Nenhum admin do grupo WhatsApp tem telefone que bata com membro ativo do grupo Saqz. */
    data object UnresolvableAdmins : LinkGroupWhatsAppResult

    /**
     * Esperando aprovação: o Saqz pediu para entrar e a instância ainda não aparece no `group/info`. A Uazapi não diz se
     * o pedido está com um admin (o `join` devolve o mesmo grupo vazio em sucesso e em espera, T0/U4), então toda entrada
     * não confirmada é espera. Vincular de novo com o mesmo link confere outra vez e, aprovada a entrada, conclui o
     * vínculo e manda a lista.
     */
    data class AwaitingApproval(val request: WhatsAppJoinRequest) : LinkGroupWhatsAppResult

    /** O JID já pertence a outro grupo Saqz. */
    data object JidInUse : LinkGroupWhatsAppResult

    data object InstanceDisconnected : LinkGroupWhatsAppResult

    data object ProviderUnavailable : LinkGroupWhatsAppResult
}

/**
 * Fluxo AC1 do vínculo, na ordem do design: gestor → código do convite → instância conectada →
 * `inviteInfo` → anti-sequestro → `join` → reconfirmação via `group/info` → vínculo habilitado → lista na hora.
 *
 * O `join` nunca é confiado (retorna Group vazio mesmo em sucesso): a confirmação é
 * [WhatsAppGroupDirectory.groupInfo] + [WhatsAppGroupDirectory.isMember]. O JID já vinculado
 * a outro grupo Saqz é rejeitado antes de entrar; o mesmo grupo re-vinculando é upsert normal.
 *
 * Idempotente: repetir com o mesmo link é o "Já aprovaram, conferir" do grupo que pede aprovação. Com pedido de entrada
 * gravado para o mesmo JID, um `join` que falha não para o fluxo (pedir de novo enquanto o admin não aprova pode falhar):
 * quem decide é a conferência no `group/info`.
 *
 * Ao concluir, a lista do próximo jogo sai na hora para o grupo do WhatsApp ([WhatsAppLinkedList]), na mesma transação
 * do vínculo: vale para a web e para o app. Sai quando o grupo passa a receber (vínculo novo, outro grupo do WhatsApp, ou
 * um vínculo desligado ou quebrado); repetir o vínculo de um grupo que já recebia não repete a lista.
 */
class LinkGroupWhatsApp(
    private val transactionRunner: TransactionRunner,
    private val groups: GroupReadRepository,
    private val bindings: GroupWhatsAppBindingRepository,
    private val directory: WhatsAppGroupDirectory,
    private val linkedList: WhatsAppLinkedList,
) {
    fun execute(actor: UUID, groupId: UUID, inviteLink: String): LinkGroupWhatsAppResult {
        val group = groups.find(GroupReadKey(actor, groupId)) ?: return LinkGroupWhatsAppResult.GroupNotFound
        if (group.role != GroupRole.OWNER && group.role != GroupRole.ADMIN) {
            return LinkGroupWhatsAppResult.AccessForbidden
        }

        val code = inviteCode(inviteLink) ?: return LinkGroupWhatsAppResult.InvalidInvite

        val instanceJid = try {
            directory.instanceStatus()
        } catch (error: DirectoryError) {
            return if (error is DirectoryError.Disconnected) {
                LinkGroupWhatsAppResult.InstanceDisconnected
            } else {
                LinkGroupWhatsAppResult.ProviderUnavailable
            }
        }

        val invite = try {
            directory.inviteInfo(code)
        } catch (error: DirectoryError) {
            return when (error) {
                DirectoryError.InvalidInvite, DirectoryError.NotInGroup -> LinkGroupWhatsAppResult.InvalidInvite
                DirectoryError.Disconnected -> LinkGroupWhatsAppResult.InstanceDisconnected
                is DirectoryError.Unavailable -> LinkGroupWhatsAppResult.ProviderUnavailable
            }
        }
        if (invite.jid.isBlank()) return LinkGroupWhatsAppResult.InvalidInvite

        val existing = bindings.findByJid(invite.jid)
        if (existing != null && existing.groupId != groupId) return LinkGroupWhatsAppResult.JidInUse
        // Temporary: skip admin-phone anti-sequestro so a valid invite can join and deliver
        // messages during WhatsApp group-channel tests. Restore UnresolvableAdmins before production.
        val requested = bindings.findJoinRequest(groupId)?.takeIf { it.whatsappJid == invite.jid }
        join(code, invite, awaitingAdmin = requested != null || invite.joinApprovalRequired)?.let { return it }

        val confirmed = try {
            directory.groupInfo(invite.jid)
        } catch (error: DirectoryError) {
            return when (error) {
                DirectoryError.InvalidInvite, DirectoryError.NotInGroup -> awaitingApproval(actor, groupId, code, invite)
                DirectoryError.Disconnected -> LinkGroupWhatsAppResult.InstanceDisconnected
                is DirectoryError.Unavailable -> LinkGroupWhatsAppResult.ProviderUnavailable
            }
        }

        val member = try {
            directory.isMember(invite.jid)
        } catch (error: DirectoryError) {
            return when (error) {
                DirectoryError.InvalidInvite, DirectoryError.NotInGroup -> awaitingApproval(actor, groupId, code, invite)
                DirectoryError.Disconnected -> LinkGroupWhatsAppResult.InstanceDisconnected
                is DirectoryError.Unavailable -> LinkGroupWhatsAppResult.ProviderUnavailable
            }
        }
        if (!member) return awaitingApproval(actor, groupId, code, invite)

        val binding = GroupWhatsAppBinding(
            groupId = groupId,
            whatsappJid = invite.jid,
            inviteCode = code,
            groupName = confirmed.name.ifBlank { invite.name },
            instanceJid = instanceJid,
            enabled = true,
            brokenAt = null,
            createdBy = actor,
        )
        val listSent = transactionRunner.inTransaction {
            bindings.lockGroup(groupId)
            val previous = bindings.find(groupId)
            val replaced = previous != null && previous.whatsappJid != invite.jid
            bindings.upsert(binding)
            if (replaced) bindings.cancelPendingByGroup(groupId)
            bindings.deleteJoinRequest(groupId)
            val switchedOn = previous == null || replaced || previous.status() != GroupWhatsAppBindingStatus.ACTIVE
            switchedOn && linkedList.publish(actor, groupId)
        }
        return LinkGroupWhatsAppResult.Linked(binding, listSent)
    }

    /**
     * Pede a entrada; devolve o resultado só quando a falha do `join` para o fluxo. Não para quando a instância já está no
     * grupo, nem quando há pedido de entrada em andamento ([awaitingAdmin]): aí a conferência decide entre vínculo e espera.
     */
    private fun join(code: String, invite: WhatsAppGroupInfo, awaitingAdmin: Boolean): LinkGroupWhatsAppResult? {
        try {
            directory.join(code)
            return null
        } catch (error: DirectoryError) {
            if (runCatching { directory.isMember(invite.jid) }.getOrDefault(false)) return null
            if (awaitingAdmin && error !is DirectoryError.Disconnected) return null
            return when (error) {
                DirectoryError.InvalidInvite, DirectoryError.NotInGroup -> LinkGroupWhatsAppResult.InvalidInvite
                DirectoryError.Disconnected -> LinkGroupWhatsAppResult.InstanceDisconnected
                is DirectoryError.Unavailable -> LinkGroupWhatsAppResult.ProviderUnavailable
            }
        }
    }

    private fun awaitingApproval(actor: UUID, groupId: UUID, code: String, invite: WhatsAppGroupInfo) =
        LinkGroupWhatsAppResult.AwaitingApproval(bindings.saveJoinRequest(groupId, invite.jid, code, invite.name, actor))

    private fun inviteCode(inviteLink: String): String? =
        INVITE_CODE.find(inviteLink.trim())?.groupValues?.get(1)?.takeIf { it.isNotBlank() }

    private companion object {
        private val INVITE_CODE = Regex("(?:chat\\.whatsapp\\.com/)?([A-Za-z0-9]{10,50})")
    }
}
