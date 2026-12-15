package br.com.saqz.groups.application.communication

import br.com.saqz.groups.application.attendance.share.AttendanceLinkCode
import br.com.saqz.groups.application.attendance.share.AttendanceLinkFactory
import br.com.saqz.groups.application.read.GroupReadKey
import br.com.saqz.groups.application.read.GroupReadRepository
import br.com.saqz.groups.application.read.GroupReadSnapshot
import br.com.saqz.groups.domain.AccessName
import br.com.saqz.groups.domain.GroupRole
import br.com.saqz.groups.domain.IanaTimeZone
import org.junit.jupiter.api.Test
import java.net.URI
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * "Eu mando a lista" (onboarding na web, fatia 4): o texto pronto, na lista do WhatsApp, com o Vou, o Não vou e o Chamar
 * convidado como links, sem entregar nada.
 */
class ShareGameListTest {
    private val group = UUID.randomUUID()
    private val owner = UUID.randomUUID()
    private val game = UUID.randomUUID()
    private val request = UUID.randomUUID()
    private var role: GroupRole? = GroupRole.OWNER
    private val groups = object : GroupReadRepository {
        override fun find(key: GroupReadKey) = role?.takeIf { key.groupId == group }?.let {
            GroupReadSnapshot(group, AccessName.from("Vôlei de quinta"), IanaTimeZone.from("America/Sao_Paulo"), it, 1)
        }
    }
    private val links = object : AttendanceLinkFactory {
        override fun confirm(code: AttendanceLinkCode) = URI("https://links.saqz.app/attendance/${code.value}")
        override fun decline(code: AttendanceLinkCode) = URI("https://links.saqz.app/attendance/${code.value}?saqz_intent=decline")
        override fun guest(code: AttendanceLinkCode) = URI("https://saqz.app/criar/jogo/?convidado=${code.value}")
    }
    private val repository = MemoryCommunicationRepository().apply {
        gameForReminder = ReminderGame(LocalDate.of(2026, 12, 3), LocalTime.of(20, 0), "Arena Central", capacity = 12)
        roster = ReminderRoster(listOf("Ana Souza"), emptyList(), emptyList())
    }
    private val share = ShareGameList(CountingTransaction(), groups, repository, links)

    @Test fun `o texto é a lista do WhatsApp com os três botões do lembrete virando links`() {
        val result = share.execute(owner, group, game, request) as CommunicationResult.Success
        val code = repository.shared.getValue(request).second.code
        val confirm = "https://links.saqz.app/attendance/$code"
        val decline = "$confirm?saqz_intent=decline"
        val guest = "https://saqz.app/criar/jogo/?convidado=$code"
        val slots = (2..12).joinToString("\n") { "$it." }
        assertEquals(
            "*Lista do Vôlei de quinta*\n" +
                "📅 *Jogo:* quinta, 03/12 às 20:00\n📍 *Local:* Arena Central\n*Vagas:* 1/12\n\n" +
                "✅ *Confirmados:*\n1. Ana Souza\n$slots\n\n" +
                "😍 Vou, me confirma!\n$confirm\n\n😢 Não conseguirei ir!\n$decline\n\n👥 Chamar convidado\n$guest",
            result.value.text,
        )
        assertEquals(confirm, result.value.confirmUrl)
        assertEquals(decline, result.value.declineUrl)
        // Nada é entregue: o lembrete só existe para dar o código do Vou.
        assertTrue(repository.published.isEmpty())
        assertTrue(repository.whatsappOnly.isEmpty())
        assertEquals(1, repository.shared.size)
    }

    @Test fun `a lista leva endereço, quadra e a espera sem número, e o corpo gravado é o mesmo da lista`() {
        repository.gameForReminder = ReminderGame(
            LocalDate.of(2026, 12, 3), LocalTime.of(20, 0), "Arena Central", capacity = 2,
            address = "Rua das Acácias, 120", court = "Quadra 2",
        )
        repository.roster = ReminderRoster(listOf("Ana Souza", "Bia"), listOf("Caio", "Duda"), emptyList())
        val result = share.execute(owner, group, game, request) as CommunicationResult.Success
        val list = "📅 *Jogo:* quinta, 03/12 às 20:00\n📍 *Local:* Arena Central · Quadra 2\nRua das Acácias, 120\n*Vagas:* 2/2 · Lista completa\n\n" +
            "✅ *Confirmados:*\n1. Ana Souza\n2. Bia\n\n⏱️ *Lista de espera:*\nCaio\nDuda"
        assertTrue(result.value.text.startsWith("*Lista do Vôlei de quinta*\n$list\n\n😍 Vou, me confirma!"), result.value.text)
        assertEquals(list, repository.shared.getValue(request).first.body)
        assertFalse(result.value.text.contains("Observação"))
    }

    @Test fun `o mesmo toque repetido devolve o mesmo código, e outro toque ganha um código novo`() {
        val first = share.execute(owner, group, game, request) as CommunicationResult.Success
        val again = share.execute(owner, group, game, request) as CommunicationResult.Success
        assertEquals(first.value, again.value)
        assertEquals(1, repository.shared.size)
        val other = share.execute(owner, group, game, UUID.randomUUID()) as CommunicationResult.Success
        assertTrue(other.value.confirmUrl != first.value.confirmUrl)
        assertEquals(2, repository.shared.size)
    }

    @Test fun `o mesmo requestId para outro jogo é conflito`() {
        share.execute(owner, group, game, request)
        assertEquals(
            CommunicationResult.Failure(CommunicationError.CONFLICT),
            share.execute(owner, group, UUID.randomUUID(), request),
        )
    }

    @Test fun `só dono e admin, atleta é recusado e quem não é do grupo não acha o grupo`() {
        role = GroupRole.ADMIN
        assertTrue(share.execute(owner, group, game, request) is CommunicationResult.Success)
        role = GroupRole.ATHLETE
        assertEquals(CommunicationResult.Failure(CommunicationError.FORBIDDEN), share.execute(owner, group, game, UUID.randomUUID()))
        role = null
        assertEquals(CommunicationResult.Failure(CommunicationError.NOT_FOUND), share.execute(owner, group, game, UUID.randomUUID()))
        role = GroupRole.OWNER
        repository.groupExists = false
        assertEquals(CommunicationResult.Failure(CommunicationError.NOT_FOUND), share.execute(owner, group, game, UUID.randomUUID()))
    }

    @Test fun `jogo fechado (cancelado, rascunho ou já começou) não tem lista para mandar`() {
        repository.gameForReminder = null
        assertEquals(CommunicationResult.Failure(CommunicationError.INVALID), share.execute(owner, group, game, request))
        assertTrue(repository.shared.isEmpty())
    }
}
