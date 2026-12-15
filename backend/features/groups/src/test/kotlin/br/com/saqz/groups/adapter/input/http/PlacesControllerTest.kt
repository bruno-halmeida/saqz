package br.com.saqz.groups.adapter.input.http

import br.com.saqz.groups.application.places.PlaceDetails
import br.com.saqz.groups.application.places.PlaceSuggestion
import br.com.saqz.groups.application.places.PlacesLookup
import br.com.saqz.groups.application.places.PlacesProvider
import br.com.saqz.groups.application.places.PlacesRateLimitedException
import br.com.saqz.groups.application.places.PlacesRateLimiter
import br.com.saqz.groups.application.places.PlacesUnavailableException
import br.com.saqz.sharedkernel.RequestIdentity
import jakarta.servlet.http.HttpServletRequest
import java.lang.reflect.Proxy
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PlacesControllerTest {
    private class MutableClock(var now: Instant) : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?) = this
        override fun instant() = now
    }

    private val clock = MutableClock(Instant.parse("2026-10-13T12:00:10Z"))
    private val provider = object : PlacesProvider {
        override fun autocomplete(query: String, session: String, sportsOnly: Boolean) =
            listOf(PlaceSuggestion("p1", "Arena", "Rua A", "Arena, Rua A"))

        override fun details(placeId: String, session: String) = PlaceDetails(placeId, "Arena", "Rua A", -23.5, null)
    }
    private val identity = RequestIdentity("user-1")
    private val controller = PlacesController(
        PlacesLookup(
            provider,
            PlacesRateLimiter(clock),
            PlacesRateLimiter(clock, limitPerMinute = 20),
        ),
    )

    private fun request(ip: String = "203.0.113.10"): HttpServletRequest = Proxy.newProxyInstance(
        HttpServletRequest::class.java.classLoader,
        arrayOf(HttpServletRequest::class.java),
    ) { _, method, _ ->
        if (method.name == "getRemoteAddr") ip else null
    } as HttpServletRequest

    private fun fields(block: () -> Unit) = assertFailsWith<InvalidGroupRequestException> { block() }.fieldErrors.keys

    @Test
    fun `availability reflects whether a provider is configured`() {
        assertTrue(controller.availability().enabled)
        assertEquals(false, PlacesController(PlacesLookup(null, PlacesRateLimiter(clock))).availability().enabled)
    }

    @Test
    fun `autocomplete maps suggestions`() {
        val response = controller.autocomplete(identity, request(), " are ", "sess")

        assertEquals(PlaceSuggestionResponse("p1", "Arena", "Rua A", "Arena, Rua A"), response.suggestions.single())
    }

    @Test
    fun `autocomplete rejects short or missing query and bad session`() {
        assertEquals(setOf("q"), fields { controller.autocomplete(identity, request(), "ar ", "s") })
        assertEquals(setOf("q"), fields { controller.autocomplete(identity, request(), null, "s") })
        assertEquals(setOf("session"), fields { controller.autocomplete(identity, request(), "arena", null) })
        assertEquals(setOf("session"), fields { controller.autocomplete(identity, request(), "arena", "x".repeat(65)) })
        assertEquals(setOf("q", "session"), fields { controller.autocomplete(identity, request(), null, null) })
    }

    @Test
    fun `details validates place id and session`() {
        assertEquals("p_1-A", controller.details(identity, request(), "p_1-A", "s").placeId)
        assertEquals(setOf("placeId"), fields { controller.details(identity, request(), "a/b", "s") })
        assertEquals(setOf("placeId"), fields { controller.details(identity, request(), "a".repeat(257), "s") })
        assertEquals(setOf("placeId", "session"), fields { controller.details(identity, request(), null, "") })
    }

    @Test
    fun `lookups without a provider are unavailable`() {
        val off = PlacesController(PlacesLookup(null, PlacesRateLimiter(clock)))

        assertFailsWith<PlacesUnavailableException> { off.autocomplete(identity, request(), "arena", "s") }
        assertFailsWith<PlacesUnavailableException> { off.details(identity, request(), "p1", "s") }
        assertFailsWith<PlacesUnavailableException> { off.autocomplete(null, request(), "arena", "s") }
        assertFailsWith<PlacesUnavailableException> { off.details(null, request(), "p1", "s") }
    }

    @Test
    fun `sixty requests per minute are shared between autocomplete and details then 429`() {
        repeat(30) { controller.autocomplete(identity, request(), "arena", "s") }
        repeat(30) { controller.details(identity, request(), "p1", "s") }

        val limited = assertFailsWith<PlacesRateLimitedException> { controller.autocomplete(identity, request(), "arena", "s") }
        assertEquals(50, limited.retryAfterSeconds)
        assertFailsWith<PlacesRateLimitedException> { controller.details(identity, request(), "p1", "s") }
        // outro usuário não é afetado
        controller.autocomplete(RequestIdentity("user-2"), request(), "arena", "s")

        clock.now = clock.now.plus(Duration.ofSeconds(51))
        controller.autocomplete(identity, request(), "arena", "s")
    }

    @Test
    fun `anonymous web onboarding requests use a dedicated per-ip quota without affecting signed-in users`() {
        repeat(10) { controller.autocomplete(null, request("198.51.100.1"), "arena", "s") }
        repeat(10) { controller.details(null, request("198.51.100.1"), "p1", "s") }

        assertFailsWith<PlacesRateLimitedException> { controller.autocomplete(null, request("198.51.100.1"), "arena", "s") }
        assertFailsWith<PlacesRateLimitedException> { controller.details(null, request("198.51.100.1"), "p1", "s") }
        // outro IP e usuário autenticado no mesmo IP não são afetados
        controller.autocomplete(null, request("198.51.100.2"), "arena", "s")
        controller.autocomplete(identity, request("198.51.100.1"), "arena", "s")
    }

    @Test
    fun `invalid requests do not consume the quota`() {
        repeat(100) { fields { controller.autocomplete(identity, request(), "a", "s") } }

        controller.autocomplete(identity, request(), "arena", "s")
    }

    @Test
    fun `stale windows are swept`() {
        val limiter = PlacesRateLimiter(clock)
        repeat(5) { limiter.acquire("user-$it") }
        assertEquals(5, limiter.trackedUsers())

        clock.now = clock.now.plusSeconds(120)
        limiter.acquire("other")

        assertEquals(1, limiter.trackedUsers())
    }
}
