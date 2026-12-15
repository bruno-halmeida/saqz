package br.com.saqz.groups.application.communication

import br.com.saqz.groups.application.attendance.share.AttendanceLinkCode
import br.com.saqz.groups.application.attendance.share.AttendanceLinkFactory
import br.com.saqz.groups.application.create.TransactionRunner
import br.com.saqz.groups.application.read.GroupReadKey
import br.com.saqz.groups.application.read.GroupReadRepository
import br.com.saqz.groups.domain.GroupRole
import java.util.UUID

/** O texto pronto do "Eu mando a lista" e os links do Vou e do Não vou que vão nele (o do convidado só no texto). */
data class SharedGameList(val text: String, val confirmUrl: String, val declineUrl: String)

/**
 * "Eu mando a lista" (onboarding na web, fatia 4, quadro Nova-lista-eu-mando): o organizador que não é admin do grupo do
 * WhatsApp, ou que prefere, manda ele mesmo a lista e o convite pelo WhatsApp dele. O código do Vou é um por lembrete, e o
 * jogo recém-criado ainda não teve nenhum: aqui nasce um lembrete do jogo (o corpo do "Avisar") com o código, sem entregar a
 * ninguém, e volta o texto com os botões do lembrete (Vou, Não vou e Chamar convidado) como links. O mesmo código também vale como convite para quem ainda não
 * está no grupo, como o Vou da lista que o Saqz manda.
 *
 * Só dono e admin, como o "Avisar"; o jogo precisa estar publicado e ainda não ter começado. O mesmo [requestId] devolve o
 * mesmo código (dois toques não criam dois lembretes); um [requestId] já usado para outro jogo é conflito.
 */
class ShareGameList(
    private val transaction: TransactionRunner,
    private val groups: GroupReadRepository,
    private val repository: GroupCommunicationRepository,
    private val links: AttendanceLinkFactory,
) {
    fun execute(actor: UUID, groupId: UUID, gameId: UUID, requestId: UUID): CommunicationResult<SharedGameList> =
        transaction.inTransaction {
            if (!repository.lockGroup(groupId)) return@inTransaction CommunicationResult.Failure(CommunicationError.NOT_FOUND)
            val group = groups.find(GroupReadKey(actor, groupId))
            val role = group?.role ?: return@inTransaction CommunicationResult.Failure(CommunicationError.NOT_FOUND)
            if (role == GroupRole.ATHLETE) return@inTransaction CommunicationResult.Failure(CommunicationError.FORBIDDEN)
            val game = repository.reminderGame(groupId, gameId)
                ?: return@inTransaction CommunicationResult.Failure(CommunicationError.INVALID)
            val existing = repository.findSharedReminder(groupId, actor, requestId)
            if (existing != null && existing.gameId != gameId) {
                return@inTransaction CommunicationResult.Failure(CommunicationError.CONFLICT)
            }
            val body = whatsAppRoster(game, repository.reminderRoster(groupId, gameId))
            val reminder = existing ?: repository.publishForSharing(groupId, actor, gameId, requestId, body)
            val code = AttendanceLinkCode.from(reminder.code)
            val confirm = links.confirm(code).toString()
            val decline = links.decline(code).toString()
            CommunicationResult.Success(SharedGameList(sharedListText(group.name.value, body, confirm, decline, links.guest(code).toString()), confirm, decline))
        }
}
