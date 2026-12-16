package br.com.saqz.groups.data.teams

import br.com.saqz.domain.DataError
import br.com.saqz.domain.GroupId
import br.com.saqz.domain.SaqzResult
import br.com.saqz.groups.domain.athlete.AthleteGender
import br.com.saqz.groups.domain.teams.GameTeams
import br.com.saqz.groups.domain.teams.OutlierDirection
import br.com.saqz.groups.domain.teams.PlayerKey
import br.com.saqz.groups.domain.teams.TeamFeedbackAnswer
import br.com.saqz.groups.domain.teams.TeamSkills
import br.com.saqz.groups.domain.teams.TeamsError
import br.com.saqz.network.AuthenticatedNetworkClient
import br.com.saqz.network.IdTokenProvider
import br.com.saqz.network.NetworkClient
import br.com.saqz.network.NetworkConfig
import br.com.saqz.network.NetworkEnvironment
import br.com.saqz.network.SessionInvalidator
import br.com.saqz.network.TokenResult
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.assertContentEquals
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** SORT-001 a SORT-005: rotas, versão no `If-Match` e tradução de erro do sorteio. */
class KtorTeamsGatewayTest {
    @Test
    fun `arte jpeg usa draw publicado versao e resposta binaria original`() = runTest {
        var seen: HttpRequestData? = null
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x01, 0x02, 0xFF.toByte(), 0xD9.toByte())
        val gateway = gateway { request ->
            seen = request
            respond(jpeg, headers = headersOf(HttpHeaders.ContentType, "image/jpeg"))
        }

        assertContentEquals(jpeg, assertIs<SaqzResult.Success<ByteArray>>(
            gateway.publishedImage(GROUP, "game-1", "draw-uuid", 7),
        ).value)
        assertEquals("/api/groups/group-1/games/game-1/teams/image", seen?.url?.encodedPath)
        assertEquals("draw-uuid", seen?.url?.parameters?.get("drawId"))
        assertEquals("7", seen?.url?.parameters?.get("version"))
        assertEquals(HttpMethod.Get, seen?.method)
    }

    @Test
    fun `arte rejeita tipo inesperado e mapeia conflitos e acesso negado`() = runTest {
        val invalid = gateway { respond(byteArrayOf(1), headers = headersOf(HttpHeaders.ContentType, "image/png")) }
        assertEquals(
            TeamsError.Data(DataError.InvalidResponse),
            assertIs<SaqzResult.Failure<TeamsError>>(invalid.publishedImage(GROUP, "game-1", "draw-1", 4)).error,
        )

        val missing = gateway {
            respond("""{"status":404,"code":"NO_PUBLISHED_DRAW","correlationId":"c"}""", HttpStatusCode.NotFound, json())
        }
        assertEquals(TeamsError.Hidden, assertIs<SaqzResult.Failure<TeamsError>>(
            missing.publishedImage(GROUP, "game-1", "draw-1", 4),
        ).error)

        val forbidden = gateway {
            respond("""{"status":403,"code":"ACCESS_FORBIDDEN","correlationId":"c"}""", HttpStatusCode.Forbidden, json())
        }
        assertEquals(TeamsError.Forbidden, assertIs<SaqzResult.Failure<TeamsError>>(
            forbidden.publishedImage(GROUP, "game-1", "draw-1", 4),
        ).error)

        val conflict = gateway {
            respond("""{"status":409,"code":"VERSION_CONFLICT","correlationId":"c"}""", HttpStatusCode.Conflict, json())
        }
        assertEquals(TeamsError.Conflict, assertIs<SaqzResult.Failure<TeamsError>>(
            conflict.publishedImage(GROUP, "game-1", "draw-1", 4),
        ).error)
    }

    @Test
    fun `times do gestor trazem rascunho forca conferencia e a pergunta pendente`() = runTest {
        var seen: HttpRequestData? = null
        val gateway = gateway { request ->
            seen = request
            respond(TEAMS_JSON, headers = json())
        }
        val teams = assertIs<SaqzResult.Success<GameTeams>>(gateway.teams(GROUP, "game-1")).value
        assertEquals("/api/groups/group-1/games/game-1/teams", seen?.url?.encodedPath)
        assertEquals(HttpMethod.Get, seen?.method)
        val draw = teams.draw!!
        assertFalse(draw.published)
        assertEquals(3L, draw.version)
        assertEquals(3.42, draw.teams.first().strength)
        assertEquals(AthleteGender.FEMALE, draw.teams.first().players.first().gender)
        assertTrue(draw.teams.first().players.first().setter)
        assertEquals(PlayerKey("m2", 1), teams.setup!!.participants.last().key)
        assertFalse(teams.setup!!.participants.last().rated)
        assertTrue(teams.feedbackPending)
        assertEquals(1, draw.teamOf(PlayerKey("m1", 0)))
    }

    @Test
    fun `troca leva a versao no If-Match e os dois jogadores no corpo`() = runTest {
        var seen: HttpRequestData? = null
        val gateway = gateway { request ->
            seen = request
            respond(TEAMS_JSON, headers = json())
        }
        assertIs<SaqzResult.Success<GameTeams>>(gateway.swap(GROUP, "game-1", 3, PlayerKey("m1", 0), PlayerKey("m2", 1)))
        assertEquals("/api/groups/group-1/games/game-1/teams/swap", seen?.url?.encodedPath)
        assertEquals("\"3\"", seen?.headers?.get(HttpHeaders.IfMatch))
        val body = (seen?.body as TextContent).text
        assertTrue(body.contains(""""a":{"memberId":"m1","guestSeq":0}"""), body)
        assertTrue(body.contains(""""b":{"memberId":"m2","guestSeq":1}"""), body)
    }

    @Test
    fun `conflito de versao jogo fechado e atleta viram erros do sorteio`() = runTest {
        val conflict = gateway { respond("""{"status":409,"code":"VERSION_CONFLICT","correlationId":"c"}""", HttpStatusCode.Conflict, json()) }
        assertEquals(TeamsError.Conflict, assertIs<SaqzResult.Failure<TeamsError>>(conflict.publish(GROUP, "game-1", 2)).error)
        val closed = gateway { respond("""{"status":409,"code":"ATTENDANCE_FROZEN","correlationId":"c"}""", HttpStatusCode.Conflict, json()) }
        assertEquals(TeamsError.Closed, assertIs<SaqzResult.Failure<TeamsError>>(closed.draw(GROUP, "game-1", "r", 2, null)).error)
        val forbidden = cards { respond("""{"status":403,"code":"ACCESS_FORBIDDEN","correlationId":"c"}""", HttpStatusCode.Forbidden, json()) }
        assertEquals(TeamsError.Forbidden, assertIs<SaqzResult.Failure<TeamsError>>(forbidden.cards(GROUP)).error)
        val hidden = gateway { respond("""{"status":404,"code":"GAME_NOT_FOUND","correlationId":"c"}""", HttpStatusCode.NotFound, json()) }
        assertEquals(TeamsError.Hidden, assertIs<SaqzResult.Failure<TeamsError>>(hidden.teams(GROUP, "game-1")).error)
    }

    @Test
    fun `ficha manda as seis notas e o genero sem campos vazios`() = runTest {
        var seen: HttpRequestData? = null
        val gateway = cards { request ->
            seen = request
            respond(
                """{"userId":"m1","displayName":"Ana","gender":"FEMALE","skills":{"attack":4,"defense":3,"block":2,"setting":5,"pass":4,"serve":3},"adjustment":0.0}""",
                headers = json(),
            )
        }
        val saved = assertIs<SaqzResult.Success<*>>(gateway.saveMemberCard(GROUP, "m1", TeamSkills(4, 3, 2, 5, 4, 3), false, AthleteGender.FEMALE))
        assertEquals(HttpMethod.Put, seen?.method)
        assertEquals("/api/groups/group-1/teams/cards/members/m1", seen?.url?.encodedPath)
        val body = (seen?.body as TextContent).text
        assertEquals("""{"skills":{"attack":4,"defense":3,"block":2,"setting":5,"pass":4,"serve":3},"gender":"FEMALE"}""", body)
        assertTrue(saved.value.toString().contains("Ana"))
    }

    @Test
    fun `lista de fichas mantem a foto real do membro e aceita ausencia de foto`() = runTest {
        val gateway = cards { _ ->
            respond(
                """{"composition":"MIXED","average":[],"members":[
                    {"userId":"m1","displayName":"Ana","photoTag":"abc123"},
                    {"userId":"m2","displayName":"Bia","photoTag":" "},
                    {"userId":"m3","displayName":"Caio"}]}""",
                headers = json(),
            )
        }
        val members = assertIs<SaqzResult.Success<br.com.saqz.groups.domain.teams.TeamCards>>(gateway.cards(GROUP)).value.members
        assertEquals(listOf("abc123", null, null), members.map { it.photoTag })
    }

    @Test
    fun `resposta do pos-jogo leva os times e quem destoou`() = runTest {
        var seen: HttpRequestData? = null
        val gateway = gateway { request ->
            seen = request
            respond("""{"adjustedCount":0,"outlierCount":1}""", headers = json())
        }
        val outcome = gateway.sendFeedback(
            GROUP, "game-1", "req-1", TeamFeedbackAnswer(false, 2, 1, mapOf(PlayerKey("m1", 0) to OutlierDirection.Above)),
        )
        assertEquals(1, assertIs<SaqzResult.Success<br.com.saqz.groups.domain.teams.TeamFeedbackOutcome>>(outcome).value.outlierCount)
        val body = (seen?.body as TextContent).text
        assertTrue(body.contains(""""strongerTeam":2"""), body)
        assertTrue(body.contains(""""direction":"ABOVE""""), body)
    }

    private fun gateway(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): KtorTeamsGateway {
        val network = NetworkClient(MockEngine { request -> handler(request) }, NetworkConfig(NetworkEnvironment.Test, "https://api.example.test/"))
        return KtorTeamsGateway(AuthenticatedNetworkClient(network, Tokens(), NoopInvalidator()))
    }

    private fun cards(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): KtorTeamCardsGateway {
        val network = NetworkClient(MockEngine { request -> handler(request) }, NetworkConfig(NetworkEnvironment.Test, "https://api.example.test/"))
        return KtorTeamCardsGateway(AuthenticatedNetworkClient(network, Tokens(), NoopInvalidator()))
    }

    private fun json() = headersOf(HttpHeaders.ContentType, "application/json")

    private class Tokens : IdTokenProvider {
        override fun token(forceRefresh: Boolean, completion: (TokenResult) -> Unit) = completion(TokenResult.Available("token"))
    }

    private class NoopInvalidator : SessionInvalidator {
        override fun invalidate() = Unit
    }

    private companion object {
        val GROUP = GroupId("group-1")
        const val TEAMS_JSON = """{"canManage":true,"groupSeesPublished":false,"lateTeam":null,"feedbackPending":true,
            "draw":{"id":"d1","status":"DRAFT","version":3,"teamCount":2,"createdAt":"2026-12-15T22:00:00Z","publishedAt":null,"candidates":31,
              "teams":[{"number":1,"strength":3.42,"players":[{"memberId":"m1","guestSeq":0,"displayName":"Ana","hostName":null,"gender":"FEMALE","position":null,"rated":true,"strength":3.5,"late":false,"setter":true}]},
                       {"number":2,"strength":3.4,"players":[{"memberId":"m2","guestSeq":1,"displayName":"Léo","hostName":"Bruno","gender":"MALE","rated":false,"strength":3.0,"late":true,"setter":false}]}]},
            "setup":{"fiveOne":false,"mixed":true,"suggestedTeams":2,"open":true,"participants":[
              {"memberId":"m1","guestSeq":0,"displayName":"Ana","gender":"FEMALE","level":"AVANCADO","rated":true,"inDraw":true},
              {"memberId":"m2","guestSeq":1,"displayName":"Léo","hostName":"Bruno","rated":false,"inDraw":true}]}}"""
    }
}
