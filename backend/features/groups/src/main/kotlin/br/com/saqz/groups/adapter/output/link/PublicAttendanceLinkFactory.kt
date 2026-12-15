package br.com.saqz.groups.adapter.output.link

import br.com.saqz.groups.application.attendance.share.AttendanceLinkCode
import br.com.saqz.groups.application.attendance.share.AttendanceLinkFactory
import org.springframework.web.util.UriComponentsBuilder
import java.net.URI

class PublicAttendanceLinkFactory(
    private val linksDomain: URI,
    private val webDomain: URI = URI("https://saqz.app"),
) : AttendanceLinkFactory {
    init {
        require(webDomain.scheme == "https" && !webDomain.host.isNullOrBlank() && webDomain.userInfo == null)
        require(linksDomain.scheme.equals("https", ignoreCase = true)) { "Links domain must use HTTPS" }
        require(!linksDomain.host.isNullOrBlank()) { "Links domain must have a host" }
        require(linksDomain.port == -1) { "Links domain must not specify a port" }
        require(linksDomain.userInfo == null) { "Links domain must not contain user info" }
        require(linksDomain.path.isNullOrEmpty() || linksDomain.path == "/") {
            "Links domain must not contain a path"
        }
        require(linksDomain.query == null) { "Links domain must not contain a query" }
        require(linksDomain.fragment == null) { "Links domain must not contain a fragment" }
    }

    override fun confirm(code: AttendanceLinkCode): URI =
        UriComponentsBuilder
            .fromUri(linksDomain)
            .pathSegment("attendance", code.value)
            .build()
            .toUri()

    override fun decline(code: AttendanceLinkCode): URI =
        UriComponentsBuilder
            .fromUri(confirm(code))
            .queryParam(INTENT_PARAMETER, DECLINE_INTENT)
            .build()
            .toUri()

    override fun guest(code: AttendanceLinkCode): URI =
        webDomain.resolve("/criar/jogo/?convidado=${code.value}")

    companion object {
        const val INTENT_PARAMETER = "saqz_intent"
        const val DECLINE_INTENT = "decline"
    }
}
