package br.com.saqz.groups.adapter.input.http

import br.com.saqz.groups.application.communication.CommunicationError
import br.com.saqz.groups.application.communication.CommunicationResult
import br.com.saqz.groups.application.communication.ShareGameList
import br.com.saqz.groups.application.communication.SharedGameList
import br.com.saqz.sharedkernel.RequestIdentity
import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

data class ShareGameListRequest @JsonCreator constructor(@JsonProperty("requestId") val requestId: String?)

/**
 * "Eu mando a lista" (onboarding na web, fatia 4): o texto pronto da lista do jogo, com o Vou e o Não vou como links, para o
 * organizador mandar pelo WhatsApp dele. 200 com `text`, `confirmUrl` e `declineUrl`; 404 grupo ou jogo de fora; 403
 * atleta; 422 jogo que não está aberto (cancelado, rascunho ou já começou) ou `requestId` inválido; 409 `requestId` já usado
 * para outro jogo.
 */
@RestController
class GameListShareController(
    private val actors: VerifiedGroupActorResolver,
    private val shareGameList: ShareGameList,
) {
    @PostMapping("/api/groups/{groupId}/games/{gameId}/whatsapp-share")
    fun share(
        @AuthenticationPrincipal identity: RequestIdentity,
        @PathVariable groupId: UUID,
        @PathVariable gameId: UUID,
        @RequestBody request: ShareGameListRequest,
    ): SharedGameList {
        val requestId = request.requestId?.let { runCatching { UUID.fromString(it) }.getOrNull() }
            ?: throw InvalidGroupRequestException(mapOf("requestId" to listOf("must be a valid UUID")), 422)
        return when (val result = shareGameList.execute(actors.resolve(identity), groupId, gameId, requestId)) {
            is CommunicationResult.Success -> result.value
            is CommunicationResult.Failure -> when (result.reason) {
                CommunicationError.NOT_FOUND -> throw GroupNotFoundException()
                CommunicationError.FORBIDDEN -> throw AccessForbiddenException()
                CommunicationError.CONFLICT -> throw VersionConflictException()
                else -> throw InvalidGroupRequestException(mapOf("gameId" to listOf("is not open")), 422)
            }
        }
    }
}
