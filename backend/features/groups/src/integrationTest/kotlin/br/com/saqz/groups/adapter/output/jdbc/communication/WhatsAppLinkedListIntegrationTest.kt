package br.com.saqz.groups.adapter.output.jdbc.communication

import br.com.saqz.groups.adapter.output.jdbc.group.read.JdbcGroupReadRepository
import br.com.saqz.groups.adapter.output.jdbc.transaction.JdbcTransactionRunner
import br.com.saqz.groups.adapter.output.jdbc.whatsapp.JdbcGroupWhatsAppBindingRepository
import br.com.saqz.groups.adapter.output.link.PublicAttendanceLinkFactory
import br.com.saqz.groups.application.communication.CommunicationPage
import br.com.saqz.groups.application.communication.CommunicationResult
import br.com.saqz.groups.application.communication.GroupCommunicationService
import br.com.saqz.groups.application.communication.GroupNotification
import br.com.saqz.groups.application.communication.NotificationPush
import br.com.saqz.groups.application.communication.NotificationPushSender
import br.com.saqz.groups.application.communication.NotificationWhatsAppGroupSender
import br.com.saqz.groups.application.communication.PushDelivery
import br.com.saqz.groups.application.communication.WhatsAppDelivery
import br.com.saqz.groups.application.communication.WhatsAppGroupButton
import br.com.saqz.groups.application.communication.gameSchedule
import br.com.saqz.groups.application.whatsapp.DirectoryError
import br.com.saqz.groups.application.whatsapp.LinkGroupWhatsApp
import br.com.saqz.groups.application.whatsapp.LinkGroupWhatsAppResult
import br.com.saqz.groups.application.whatsapp.WhatsAppGroupDirectory
import br.com.saqz.groups.application.whatsapp.WhatsAppGroupInfo
import br.com.saqz.groups.application.whatsapp.WhatsAppLinkedList
import br.com.saqz.groups.testing.allGroupFeatureMigrationLocations
import br.com.saqz.postgrestesting.TestPostgres
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.simple.JdbcClient
import java.net.URI
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Onboarding na web, fatia 3, com banco de verdade: ao ligar o grupo do WhatsApp, a lista do próximo jogo sai na hora pela
 * fila do grupo, com o dono confirmado, a linha de quem ligou em cima e os botões de presença, sem push nem central; o
 * grupo que pede aprovação espera, e conferir de novo depois da aprovação conclui o vínculo e manda a lista.
 */
class WhatsAppLinkedListIntegrationTest {
    private val source = TestPostgres.migrated(*allGroupFeatureMigrationLocations(), owner = this).dataSource
    private val jdbc = JdbcClient.create(source)
    private val transaction = JdbcTransactionRunner(source)
    private val service = GroupCommunicationService(transaction, JdbcGroupReadRepository(source), JdbcGroupCommunicationRepository(source))
    private val queue = JdbcNotificationWhatsAppGroup(source, transaction, PublicAttendanceLinkFactory(URI("https://links.saqz.app")))
    private val push = JdbcNotificationPush(source, transaction)
    private val directory = FakeDirectory()
    private val link = LinkGroupWhatsApp(
        transaction, JdbcGroupReadRepository(source), JdbcGroupWhatsAppBindingRepository(source), directory,
        WhatsAppLinkedList { actor, group -> service.publishLinkedList(actor, group) != null },
    )

    private val owner = user("Ana Souza")
    private val athlete = user("Bia Lima")
    private val group = UUID.randomUUID()
    private val zone = ZoneId.of("America/Sao_Paulo")

    init {
        jdbc.sql(
            """INSERT INTO access_groups (id, owner_user_id, creation_key, name, time_zone, modality, created_at, updated_at)
            VALUES (:id, :owner, :key, 'Vôlei de quinta', 'America/Sao_Paulo', 'COURT_VOLLEYBALL', now(), now())""",
        ).param("id", group).param("owner", owner).param("key", UUID.randomUUID()).update()
        for ((member, role) in listOf(owner to "ADMIN", athlete to "ATHLETE")) jdbc.sql(
            """INSERT INTO group_memberships(group_id, user_id, role, membership_type, active, created_at, updated_at)
            VALUES (:g, :u, :role, 'AVULSO', true, now(), now())""",
        ).param("g", group).param("u", member).param("role", role, java.sql.Types.OTHER).update()
        // Quem receberia o push do "Avisar": aqui não pode receber nada.
        push.register(athlete, UUID.randomUUID(), "athlete-device", "ANDROID")
    }

    @Test fun `ao ligar o grupo, a lista do próximo jogo sai na hora com o dono confirmado, os botões e a linha de cima`() {
        val game = game(daysAhead = 2)
        confirm(game, owner, "Ana Souza")

        val linked = assertIs<LinkGroupWhatsAppResult.Linked>(link.execute(owner, group, INVITE))

        assertTrue(linked.listSent)
        val sent = drain()
        val (text, buttons) = sent.single()
        val date = LocalDate.now(zone).plusDays(2)
        val weekday = gameSchedule(date, LocalTime.of(20, 0)).substringBefore(",")
        val slots = (2..12).joinToString("\n") { "$it." }
        // A linha de quem ligou, o nome do grupo, o jogo, o local, o endereço, a prioridade (prazo 14h, antes do jogo) e a lista.
        assertEquals(
            "*Ana Souza colocou a lista do vôlei aqui. Toque em Vou para confirmar.*\n\n" +
                "Vôlei do CERET\n📅 *Jogo:* ${gameSchedule(date, LocalTime.of(20, 0))}\n📍 *Local:* Arena Central\nRua 100\n" +
                "*Prioridade dos Mensalistas* até *$weekday às 14:00*.\n*Vagas:* 1/12\n\n" +
                "✅ *Confirmados:*\n1. Ana Souza\n$slots",
            text,
        )
        assertFalse(text.contains("https://"), text)
        val code = jdbc.sql("SELECT code FROM notification_attendance_links").query(String::class.java).single()
        assertEquals(
            listOf("😍 Vou, me confirma!", "😢 Não conseguirei ir!", "👥 Chamar convidado"),
            buttons.map { it.label },
        )
        assertEquals(
            listOf(
                "https://links.saqz.app/attendance/$code",
                "https://links.saqz.app/attendance/$code?saqz_intent=decline",
                "https://saqz.app/criar/jogo/?convidado=$code",
            ),
            buttons.map { it.url },
        )
        assertEquals("ACCEPTED", queueStatus())
    }

    @Test fun `a lista do vínculo não manda push nem entra na central de ninguém`() {
        val game = game(daysAhead = 2)
        confirm(game, owner, "Ana Souza")

        link.execute(owner, group, INVITE)

        assertEquals(1, count("SELECT count(*) FROM group_messages WHERE channel = 'REMINDER'"))
        assertEquals(0, count("SELECT count(*) FROM group_notifications"))
        assertEquals(0, count("SELECT count(*) FROM notification_push_queue"))
        val pushed = mutableListOf<NotificationPush>()
        push.drain(NotificationPushSender { _, message -> pushed += message; PushDelivery.SENT })
        assertTrue(pushed.isEmpty())
        assertTrue(assertIs<CommunicationResult.Success<CommunicationPage<GroupNotification>>>(service.inbox(athlete, null)).value.items.isEmpty())
    }

    @Test fun `jogo da série a mais de 4 dias, a lista sai mesmo assim e o lembrete automático segue esperando a janela`() {
        val game = seriesGame(daysAhead = 6)
        confirm(game, owner, "Ana Souza")

        assertTrue(assertIs<LinkGroupWhatsAppResult.Linked>(link.execute(owner, group, INVITE)).listSent)

        assertEquals(game, jdbc.sql("SELECT game_id FROM group_messages WHERE channel = 'REMINDER'").query(UUID::class.java).single())
        assertEquals(1, drain().size)
        assertEquals(0, service.remindAutomatically())
        assertEquals(1, count("SELECT count(*) FROM group_messages"))
    }

    @Test fun `grupo sem jogo liga sem mensagem nenhuma`() {
        val linked = assertIs<LinkGroupWhatsAppResult.Linked>(link.execute(owner, group, INVITE))

        assertFalse(linked.listSent)
        assertEquals(0, count("SELECT count(*) FROM group_messages"))
        assertEquals(0, count("SELECT count(*) FROM notification_whatsapp_group_queue"))
    }

    @Test fun `ligar de novo o mesmo grupo não repete a lista, e os lembretes seguintes são mensagens novas`() {
        val game = game(daysAhead = 2)
        confirm(game, owner, "Ana Souza")

        link.execute(owner, group, INVITE)
        assertFalse(assertIs<LinkGroupWhatsAppResult.Linked>(link.execute(owner, group, INVITE)).listSent)
        assertEquals(1, count("SELECT count(*) FROM group_messages"))

        assertEquals(1, service.remindAutomatically())
        assertEquals(2, drain().size)
        assertEquals(2, count("SELECT count(*) FROM group_messages WHERE channel = 'REMINDER'"))
    }

    @Test fun `no modo a cada mudança, a passada seguinte não repete a mesma lista`() {
        jdbc.sql("UPDATE access_groups SET attendance_updates_mode = 'ON_CHANGE' WHERE id = :g").param("g", group).update()
        val game = game(daysAhead = 2)
        confirm(game, owner, "Ana Souza")

        link.execute(owner, group, INVITE)

        assertEquals("ON_CHANGE", jdbc.sql("SELECT reminder_origin FROM group_messages").query(String::class.java).single())
        // Sem o silêncio da noite: a qualquer hora do teste, só a assinatura e o freio seguram a lista repetida.
        val anyHour = GroupCommunicationService(
            transaction, JdbcGroupReadRepository(source), JdbcGroupCommunicationRepository(source), quietHours = false,
        )
        assertEquals(0, anyHour.remindOnChanges())
        assertEquals(1, drain().size)
    }

    @Test fun `grupo que pede aprovação espera, e conferir de novo depois da aprovação conclui o vínculo e manda a lista`() {
        val game = game(daysAhead = 2)
        confirm(game, owner, "Ana Souza")
        directory.member = false

        val waiting = assertIs<LinkGroupWhatsAppResult.AwaitingApproval>(link.execute(owner, group, INVITE))

        assertEquals(GROUP_JID, waiting.request.whatsappJid)
        assertEquals(0, count("SELECT count(*) FROM group_whatsapp_bindings"))
        assertEquals(0, count("SELECT count(*) FROM group_messages"))
        assertEquals(1, count("SELECT count(*) FROM group_whatsapp_join_requests"))

        // Ainda sem aprovação, e pedir de novo falha: continua esperando, com a hora do primeiro pedido.
        directory.joinFailure = DirectoryError.Unavailable("HTTP 500: already requested")
        val again = assertIs<LinkGroupWhatsAppResult.AwaitingApproval>(link.execute(owner, group, INVITE))
        assertEquals(waiting.request.requestedAt, again.request.requestedAt)
        assertEquals(0, count("SELECT count(*) FROM group_messages"))

        directory.member = true
        val linked = assertIs<LinkGroupWhatsAppResult.Linked>(link.execute(owner, group, INVITE))

        assertTrue(linked.listSent)
        assertEquals(0, count("SELECT count(*) FROM group_whatsapp_join_requests"))
        assertEquals(1, count("SELECT count(*) FROM group_whatsapp_bindings WHERE enabled AND broken_at IS NULL"))
        assertEquals(1, drain().size)
    }

    @Test fun `o pedido de entrada de outro grupo do WhatsApp é substituído`() {
        directory.member = false
        link.execute(owner, group, INVITE)
        directory.invite = WhatsAppGroupInfo(OTHER_JID, "Outro grupo", emptyList())

        val request = assertIs<LinkGroupWhatsAppResult.AwaitingApproval>(link.execute(owner, group, "OtherInvite01")).request

        assertEquals(OTHER_JID, request.whatsappJid)
        assertEquals("OtherInvite01", request.inviteCode)
        assertEquals(1, count("SELECT count(*) FROM group_whatsapp_join_requests"))
        assertNull(jdbc.sql("SELECT group_id FROM group_whatsapp_join_requests WHERE whatsapp_jid = :jid")
            .param("jid", GROUP_JID).query(UUID::class.java).optional().orElse(null))
    }

    private fun drain(): List<Pair<String, List<WhatsAppGroupButton>>> {
        val sent = mutableListOf<Pair<String, List<WhatsAppGroupButton>>>()
        queue.drain(NotificationWhatsAppGroupSender { _, _, text, buttons -> sent += text to buttons; WhatsAppDelivery.Accepted }, directory)
        return sent
    }

    /** Jogo avulso às 20h de São Paulo, [daysAhead] dias depois de hoje, com prazo 6 h antes, como o grupo novo da web. */
    private fun game(daysAhead: Long, series: Triple<UUID, UUID, UUID>? = null): UUID {
        val id = UUID.randomUUID()
        jdbc.sql(
            """
            INSERT INTO games(id, group_id, title, local_date, local_time, zone_id, starts_at, duration_minutes,
                confirmation_deadline, venue_name, venue_address, capacity, status, series_id, series_revision_id, slot_key,
                created_at, updated_at)
            VALUES (:id, :g, 'Vôlei de quinta', CAST(now() AT TIME ZONE 'America/Sao_Paulo' AS date) + :days, '20:00',
                'America/Sao_Paulo',
                ((CAST(now() AT TIME ZONE 'America/Sao_Paulo' AS date) + :days) + TIME '20:00') AT TIME ZONE 'America/Sao_Paulo',
                120,
                ((CAST(now() AT TIME ZONE 'America/Sao_Paulo' AS date) + :days) + TIME '14:00') AT TIME ZONE 'America/Sao_Paulo',
                'Arena Central', 'Rua 100', 12, 'PUBLISHED', :series, :revision, :slot, now(), now())
            """.trimIndent(),
        ).param("id", id).param("g", group).param("days", daysAhead.toInt())
            .param("series", series?.first, java.sql.Types.OTHER).param("revision", series?.second, java.sql.Types.OTHER)
            .param("slot", series?.third, java.sql.Types.OTHER).update()
        return id
    }

    /** O mesmo jogo, mas da série semanal (o caso do onboarding, que a série adota depois de gravar). */
    private fun seriesGame(daysAhead: Long): UUID {
        val lineage = UUID.randomUUID()
        val revision = UUID.randomUUID()
        val slot = UUID.randomUUID()
        val weekday = LocalDate.now(zone).plusDays(daysAhead).dayOfWeek.value
        jdbc.sql(
            """INSERT INTO game_series (id, lineage_id, group_id, revision_number, zone_id, local_start_date, created_at, updated_at)
            VALUES (:id, :lineage, :g, 1, 'America/Sao_Paulo', CAST(now() AT TIME ZONE 'America/Sao_Paulo' AS date), now(), now())""",
        ).param("id", revision).param("lineage", lineage).param("g", group).update()
        jdbc.sql(
            """INSERT INTO game_series_slots (series_revision_id, group_id, slot_key, title, weekday, local_time, duration_minutes,
                venue_name, venue_address, capacity, confirmation_lead_minutes, created_at)
            VALUES (:revision, :g, :slot, 'Vôlei de quinta', :weekday, '20:00', 120, 'Arena Central', 'Rua 100', 12, 360, now())""",
        ).param("revision", revision).param("g", group).param("slot", slot).param("weekday", weekday).update()
        return game(daysAhead, Triple(lineage, revision, slot))
    }

    private fun confirm(game: UUID, member: UUID, name: String) {
        jdbc.sql(
            """INSERT INTO game_attendance(game_id, group_id, member_user_id, status, responded_at, updated_at, member_display_name)
            VALUES (:game, :g, :u, 'CONFIRMED', now(), now(), :name)""",
        ).param("game", game).param("g", group).param("u", member).param("name", name).update()
    }

    private fun queueStatus() = jdbc.sql("SELECT status FROM notification_whatsapp_group_queue").query(String::class.java).single()
    private fun count(sql: String) = jdbc.sql(sql).query(Int::class.java).single()

    private fun user(name: String): UUID = UUID.randomUUID().also { id ->
        jdbc.sql(
            """INSERT INTO access_users(id, firebase_subject, email_verified, display_name, phone, created_at, updated_at)
            VALUES (:id, :subject, true, :name, '+5511999999999', now(), now())""",
        ).param("id", id).param("subject", id.toString()).param("name", name).update()
    }

    /** O WhatsApp do jeito que o vínculo e a fila enxergam: a entrada confirma ou não, e o `join` pode falhar. */
    private class FakeDirectory : WhatsAppGroupDirectory {
        var member = true
        var joinFailure: DirectoryError? = null
        var invite = WhatsAppGroupInfo(GROUP_JID, "Vôlei do CERET", emptyList())

        override fun instanceStatus(): String = "5511999990000"
        override fun inviteInfo(inviteCode: String): WhatsAppGroupInfo = invite
        override fun join(inviteCode: String) {
            joinFailure?.let { throw it }
        }
        override fun groupInfo(jid: String): WhatsAppGroupInfo {
            if (!member) throw DirectoryError.NotInGroup
            return WhatsAppGroupInfo(jid, invite.name, emptyList())
        }
        override fun isMember(jid: String): Boolean = member
    }

    private companion object {
        const val GROUP_JID = "120363000000000000@g.us"
        const val OTHER_JID = "120363111111111111@g.us"
        const val INVITE = "https://chat.whatsapp.com/AbCdEf123456"
    }
}
