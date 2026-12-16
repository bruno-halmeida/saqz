package br.com.saqz.groups.adapter.input.http

import br.com.saqz.groups.application.teams.TeamImageResult
import br.com.saqz.groups.application.teams.TeamLineupImages
import br.com.saqz.sharedkernel.RequestIdentity
import org.springframework.http.CacheControl
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
class TeamLineupImageController(
    private val actors: VerifiedGroupActorResolver,
    private val images: TeamLineupImages,
) {
    @GetMapping("/api/groups/{groupId}/games/{gameId}/teams/image")
    fun image(
        @AuthenticationPrincipal identity: RequestIdentity,
        @PathVariable groupId: UUID,
        @PathVariable gameId: UUID,
        @RequestParam drawId: UUID,
        @RequestParam version: Long,
    ): ResponseEntity<ByteArray> = when (val result = images.read(actors.resolve(identity), groupId, gameId, drawId, version)) {
        is TeamImageResult.Image -> ResponseEntity.ok()
            .cacheControl(CacheControl.noStore().cachePrivate())
            .contentType(MediaType.IMAGE_JPEG)
            .contentLength(result.bytes.size.toLong())
            .body(result.bytes)
        TeamImageResult.Hidden -> throw GameNotFoundException()
        TeamImageResult.Forbidden -> throw AccessForbiddenException()
        TeamImageResult.Conflict -> throw VersionConflictException()
    }
}
