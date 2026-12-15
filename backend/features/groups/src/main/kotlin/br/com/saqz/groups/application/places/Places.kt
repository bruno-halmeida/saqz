package br.com.saqz.groups.application.places

import br.com.saqz.groups.application.ratelimit.PerUserRateLimiter
import br.com.saqz.groups.application.ratelimit.UserRateLimitedException
import java.time.Clock

data class PlaceSuggestion(
    val placeId: String,
    val name: String,
    val address: String,
    val description: String,
    val types: List<String> = emptyList(),
)

data class PlaceDetails(
    val placeId: String,
    val name: String,
    val address: String,
    val latitude: Double?,
    val longitude: Double?,
)

/** Porta de saída para o provedor de lugares (Google Places API). Nada é guardado em cache. */
interface PlacesProvider {
    /** @throws PlacesUpstreamException quando o provedor falha, estoura o tempo ou responde algo inválido. */
    fun autocomplete(query: String, session: String, sportsOnly: Boolean = false): List<PlaceSuggestion>

    /** @throws PlacesUpstreamException quando o provedor falha, estoura o tempo ou responde algo inválido. */
    fun details(placeId: String, session: String): PlaceDetails
}

/** Sem chave configurada: o recurso fica desligado neste servidor. */
class PlacesUnavailableException : RuntimeException("places unavailable")

class PlacesUpstreamException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

typealias PlacesRateLimitedException = UserRateLimitedException

/** Sessenta chamadas por minuto por usuário (ver [PerUserRateLimiter]). */
class PlacesRateLimiter(clock: Clock, limitPerMinute: Int = 60) : PerUserRateLimiter(clock, limitPerMinute)

class PlacesLookup(
    private val provider: PlacesProvider?,
    private val limiter: PlacesRateLimiter,
    private val anonymousLimiter: PlacesRateLimiter = limiter,
) {
    val enabled: Boolean get() = provider != null

    fun autocomplete(userKey: String, query: String, session: String, sportsOnly: Boolean = false): List<PlaceSuggestion> =
        guarded(limiter, userKey) { it.autocomplete(query, session, sportsOnly) }

    fun details(userKey: String, placeId: String, session: String): PlaceDetails =
        guarded(limiter, userKey) { it.details(placeId, session) }

    /**
     * Busca anônima do passo 1 do onboarding web (`/criar/`), antes do login: cota própria por IP
     * para não dividir nem esgotar o limite de quem já tem conta.
     */
    fun autocompleteAnonymous(ipKey: String, query: String, session: String, sportsOnly: Boolean = false): List<PlaceSuggestion> =
        guarded(anonymousLimiter, anonymousBucket(ipKey)) { it.autocomplete(query, session, sportsOnly) }

    fun detailsAnonymous(ipKey: String, placeId: String, session: String): PlaceDetails =
        guarded(anonymousLimiter, anonymousBucket(ipKey)) { it.details(placeId, session) }

    private fun anonymousBucket(ipKey: String): String = "ip:${ipKey.trim().ifEmpty { "unknown" }}"

    private fun <T> guarded(activeLimiter: PlacesRateLimiter, key: String, call: (PlacesProvider) -> T): T {
        val active = provider ?: throw PlacesUnavailableException()
        activeLimiter.acquire(key)
        return call(active)
    }
}
