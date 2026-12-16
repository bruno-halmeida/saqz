package br.com.saqz.groups.adapter.output.jdbc.teams

import br.com.saqz.groups.adapter.input.http.TeamLineupImageController
import br.com.saqz.groups.adapter.input.http.TeamsController
import br.com.saqz.groups.adapter.input.http.MemberCardRequest
import br.com.saqz.groups.adapter.output.jdbc.photo.JdbcMemberPhotoDirectory
import br.com.saqz.groups.adapter.output.whatsapp.TeamLineupImage
import br.com.saqz.groups.application.teams.TeamImageResult
import br.com.saqz.groups.application.teams.TeamLineupImages
import br.com.saqz.sharedkernel.RequestIdentity
import br.com.saqz.groups.adapter.output.jdbc.communication.JdbcGroupCommunicationRepository
import br.com.saqz.groups.adapter.output.jdbc.communication.JdbcNotificationWhatsAppGroup
import br.com.saqz.groups.adapter.output.jdbc.transaction.JdbcTransactionRunner
import br.com.saqz.groups.adapter.output.link.PublicAttendanceLinkFactory
import br.com.saqz.groups.application.communication.MessageChannel
import br.com.saqz.groups.application.communication.NotificationWhatsAppGroupSender
import br.com.saqz.groups.application.communication.WhatsAppDelivery
import br.com.saqz.groups.application.communication.WhatsAppGroupButton
import br.com.saqz.groups.application.communication.WhatsAppTeamLineup
import br.com.saqz.groups.application.teams.CardRatingsUpdate
import br.com.saqz.groups.application.teams.OutlierDirection
import br.com.saqz.groups.application.teams.PlayerRef
import br.com.saqz.groups.application.teams.TeamCards
import br.com.saqz.groups.application.teams.TeamCardsResult
import br.com.saqz.groups.application.teams.TeamDrawResult
import br.com.saqz.groups.application.teams.TeamDraws
import br.com.saqz.groups.application.teams.TeamFeedback
import br.com.saqz.groups.application.teams.TeamFeedbackAnswer
import br.com.saqz.groups.application.teams.TeamFeedbackNotices
import br.com.saqz.groups.application.teams.TeamFeedbackResult
import br.com.saqz.groups.application.teams.TeamsView
import br.com.saqz.groups.application.whatsapp.WhatsAppGroupDirectory
import br.com.saqz.groups.application.whatsapp.WhatsAppGroupInfo
import br.com.saqz.groups.domain.teams.PlayerGender
import br.com.saqz.groups.domain.teams.SkillRatings
import br.com.saqz.groups.domain.teams.TeamLearningSettings
import br.com.saqz.groups.testing.allGroupFeatureMigrationLocations
import br.com.saqz.postgrestesting.TestPostgres
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.springframework.jdbc.datasource.DriverManagerDataSource
import java.net.URI
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SORT-001 a SORT-005 contra o banco: ficha, sorteio, mudanças à mão, divulgação, pós-jogo, Início e aviso ao dono. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SorteioDeTimesIntegrationTest {
    private lateinit var dataSource: DriverManagerDataSource
    private lateinit var repository: JdbcTeamsRepository
    private lateinit var cards: TeamCards
    private lateinit var draws: TeamDraws
    private lateinit var feedback: TeamFeedback
    private lateinit var notices: TeamFeedbackNotices
    private var now: Instant = Instant.now().truncatedTo(ChronoUnit.MICROS)
    private var seed = 7L

    private lateinit var owner: UUID
    private lateinit var admin: UUID
    private lateinit var athlete: UUID
    private lateinit var group: UUID
    private lateinit var game: UUID
    private val players = mutableListOf<UUID>()

    @BeforeAll
    fun startDatabase() {
        dataSource = TestPostgres.migrated(*allGroupFeatureMigrationLocations()).dataSource
        val transactions = JdbcTransactionRunner(dataSource)
        repository = JdbcTeamsRepository(dataSource)
        cards = TeamCards(transactions, repository) { now }
        draws = TeamDraws(transactions, repository, { now }, { seed++ })
        feedback = TeamFeedback(transactions, repository, { now }, TeamLearningSettings())
        notices = TeamFeedbackNotices(transactions, JdbcTeamFeedbackNotices(dataSource)) { now }
    }

    @BeforeEach
    fun seed() {
        execute(
            "TRUNCATE team_draw_feedback_outliers, team_draw_feedback, team_draw_players, team_draws, team_skill_card_events, " +
                "team_skill_cards, group_notifications, group_messages, game_attendance, games, group_memberships, access_groups, " +
                "access_users CASCADE",
        )
        now = Instant.now().truncatedTo(ChronoUnit.MICROS)
        players.clear()
        owner = user("Dono")
        admin = user("Admin")
        athlete = user("Atleta")
        group = UUID.randomUUID()
        execute(
            "INSERT INTO access_groups (id, owner_user_id, creation_key, name, time_zone, modality, composition, created_at, updated_at) " +
                "VALUES ('$group', '$owner', '${UUID.randomUUID()}', 'Vôlei do CERET', 'America/Sao_Paulo', 'COURT_VOLLEYBALL', 'MIXED', now(), now())",
        )
        membership(owner, "ADMIN")
        membership(admin, "ADMIN")
        membership(athlete, "ATHLETE")
        game = game(hoursFromNow = 30, status = "PUBLISHED")
        players += listOf(owner, admin, athlete)
        repeat(9) { players += user("Jogador $it").also { membership(it, "ATHLETE") } }
        players.forEachIndexed { index, id ->
            confirm(game, id)
            if (index % 3 == 0) execute("UPDATE group_memberships SET gender = 'FEMALE' WHERE user_id = '$id'")
            else execute("UPDATE group_memberships SET gender = 'MALE' WHERE user_id = '$id'")
        }
        confirm(game, admin, guestSeq = 1, name = "Léo")
    }

    @Test
    fun `ficha e so de dono e admins, edita e zera o ajuste, e convidado tem ficha pelo nome`() {
        assertEquals(TeamCardsResult.Forbidden, cards.list(athlete, group))
        assertEquals(TeamCardsResult.Hidden, cards.list(user("Estranho"), group))
        val saved = assertIs<TeamCardsResult.Success<*>>(
            cards.saveMember(admin, group, athlete, CardRatingsUpdate.Rate(SkillRatings(4, 3, 2, 5, 4, 3)), PlayerGender.FEMALE),
        )
        assertNotNull(saved)
        execute("UPDATE team_skill_cards SET adjustment = 0.4 WHERE user_id = '$athlete'")
        cards.saveMember(owner, group, athlete, CardRatingsUpdate.Rate(SkillRatings(4, 4, 2, 5, 4, 3)), null)
        val list = assertIs<TeamCardsResult.Success<br.com.saqz.groups.application.teams.TeamCardsList>>(cards.list(owner, group)).value
        val card = list.members.first { it.userId == athlete }
        assertEquals(listOf(4, 4, 2, 5, 4, 3), card.card?.ratings?.values())
        assertEquals(0.0, card.card?.adjustment)
        assertEquals(PlayerGender.FEMALE, card.gender)
        assertEquals("Dono", card.card?.ratedByName)

        cards.saveGuest(owner, group, "  Léo ", CardRatingsUpdate.Keep, PlayerGender.MALE)
        cards.saveGuest(owner, group, "leo", CardRatingsUpdate.Rate(SkillRatings(3, 3, 3, 3, 3, 3)), null)
        val guest = repository.guestCard(group, "leo")
        assertEquals(PlayerGender.MALE, guest?.guestGender)
        assertEquals(listOf(3, 3, 3, 3, 3, 3), guest?.ratings?.values())
        assertEquals(PlayerGender.MALE, repository.participants(group, game).first { it.ref.guest }.gender)
        assertEquals(2, count("SELECT count(*) FROM team_skill_card_events e JOIN team_skill_cards c ON c.id = e.card_id WHERE c.user_id = '$athlete'"))
    }

    @Test
    fun `foto na ficha e na imagem respeita bloqueios e nao identifica o convidado pelo anfitriao`() {
        val identity = RequestIdentity(subject = "owner")
        val controller = TeamsController({ owner }, cards, draws, feedback, JdbcMemberPhotoDirectory(dataSource))
        execute(
            "INSERT INTO access_user_photos (user_id, photo_bytes, byte_size, width, height, sha256_digest, created_at, updated_at) " +
                "VALUES ('$admin', decode('ff00','hex'), 2, 1, 1, decode(repeat('ab',32),'hex'), now(), now())",
        )
        fun tag() = controller.listCards(identity, group.toString()).members.single { it.userId == admin }.photoTag
        assertEquals("ab".repeat(32), tag())
        val request = MemberCardRequest(gender = "MALE")
        val saved = controller.saveMember(identity, group.toString(), admin.toString(), request)
        assertEquals(tag(), saved.photoTag)

        val draft = success(draws.draw(owner, group, game, UUID.randomUUID(), 2, null)).draw!!
        success(draws.publish(owner, group, game, draft.version))
        val reader = JdbcPublishedLineups(dataSource)
        fun photos() = reader.latest(group, game, owner)!!.lineup.teams.values.flatten().filter { it.photo != null }
        assertEquals("Admin", photos().single().name)
        execute("INSERT INTO user_blocks (blocker_id, blocked_id, created_at) VALUES ('$owner', '$admin', now())")
        assertNull(tag())
        assertTrue(photos().isEmpty())
    }

    @Test
    fun `sorteio fica com dono e admins ate divulgar e o grupo ve so os nomes`() {
        rateEveryone()
        val first = success(draws.draw(owner, group, game, UUID.randomUUID(), 2, null))
        val draw = assertNotNull(first.draw)
        assertFalse(draw.published)
        assertEquals(listOf(7, 6), draw.teams.map { it.players.size }.sortedDescending())
        assertTrue(draw.teams.all { it.strength != null })
        val women = draw.teams.map { team -> team.players.count { it.gender == PlayerGender.FEMALE } }
        assertTrue(women.max() - women.min() <= 1, "mulheres $women")

        val athleteView = success(draws.view(athlete, group, game))
        assertFalse(athleteView.canManage)
        assertNull(athleteView.draw)

        val published = success(draws.publish(admin, group, game, draw.version))
        assertTrue(published.draw!!.published)
        val seen = success(draws.view(athlete, group, game)).draw!!
        assertEquals(13, seen.teams.sumOf { it.players.size })
        assertTrue(seen.teams.all { team -> team.strength == null && team.players.all { it.rated == null && it.gender == null } })

        // Sortear de novo: rascunho novo, o grupo segue vendo o divulgado.
        val again = success(draws.draw(owner, group, game, UUID.randomUUID(), 2, null))
        assertFalse(again.draw!!.published)
        assertTrue(again.groupSeesPublished)
        assertEquals(published.draw!!.id, success(draws.view(athlete, group, game)).draw!!.id)
        assertNotEquals(
            published.draw!!.teams.map { t -> t.players.map { it.ref }.toSet() }.toSet(),
            again.draw!!.teams.map { t -> t.players.map { it.ref }.toSet() }.toSet(),
        )
        assertEquals(TeamDrawResult.Forbidden, draws.draw(athlete, group, game, UUID.randomUUID(), 2, null))
    }

    @Test
    fun `divulgar manda uma mensagem so ao WhatsApp com a escalacao publica mesmo durante o jogo`() {
        bindWhatsApp()
        rateEveryone()
        val draw = success(draws.draw(owner, group, game, UUID.randomUUID(), 2, null)).draw!!
        val removed = success(draws.remove(owner, group, game, draw.version, PlayerRef(athlete, 0))).draw!!
        assertEquals(TeamDrawResult.Conflict, draws.publish(admin, group, game, draw.version))
        assertEquals(TeamDrawResult.Forbidden, draws.publish(athlete, group, game, removed.version))
        assertEquals(0, count("SELECT count(*) FROM notification_whatsapp_group_queue"))

        val published = success(draws.publish(admin, group, game, removed.version)).draw!!
        success(draws.publish(admin, group, game, published.version))
        success(draws.draw(owner, group, game, UUID.randomUUID(), 3, null))
        assertEquals(1, count("SELECT count(*) FROM notification_whatsapp_group_queue"))
        assertEquals(0, count("SELECT count(*) FROM group_notifications"))
        assertTrue(JdbcGroupCommunicationRepository(dataSource).messages(athlete, group, MessageChannel.NOTICE, null).isEmpty())

        execute("UPDATE games SET starts_at = now() - interval '5 minutes', confirmation_deadline = now() - interval '1 hour' WHERE id = '$game'")
        val seen = success(draws.view(athlete, group, game)).draw!!
        execute(
            "INSERT INTO access_user_photos (user_id, photo_bytes, byte_size, width, height, sha256_digest, created_at, updated_at) " +
                "VALUES ('$admin', decode('ff00','hex'), 2, 1, 1, decode(repeat('00',32),'hex'), now(), now())",
        )
        val lineup = drainWhatsApp().single()
        assertEquals("Vôlei do CERET", lineup.groupName)
        assertEquals("Ter, 15 dez · 19h30", lineup.schedule)
        assertEquals("Arena", lineup.venue)
        assertEquals(seen.teams.associate { team -> team.number to team.players.map { it.displayName } }, lineup.teams.mapValues { it.value.map { player -> player.name } })
        val roster = lineup.teams.values.flatten()
        assertTrue(roster.single { it.name == "Léo" }.photo == null)
        assertEquals(1, roster.count { it.photo != null })
        assertTrue(drainWhatsApp().isEmpty())
    }

    @Test
    fun `imagem manual requer gestao e publicacao e confere o sorteio e a versao mesmo sem WhatsApp`() {
        val images = TeamLineupImages(repository, JdbcPublishedLineups(dataSource), TeamLineupImage)
        val draft = success(draws.draw(admin, group, game, UUID.randomUUID(), 2, null)).draw!!
        assertEquals(TeamImageResult.Hidden, images.read(owner, group, game, draft.id, draft.version))
        val draw = success(draws.publish(admin, group, game, draft.version)).draw!!
        assertEquals(TeamImageResult.Forbidden, images.read(athlete, group, game, draw.id, draw.version))
        assertEquals(TeamImageResult.Hidden, images.read(user("Fora"), group, game, draw.id, draw.version))
        assertEquals(TeamImageResult.Hidden, images.read(admin, group, UUID.randomUUID(), draw.id, draw.version))
        assertEquals(TeamImageResult.Conflict, images.read(owner, group, game, draft.id, draft.version))
        assertEquals(TeamImageResult.Conflict, images.read(owner, group, game, UUID.randomUUID(), draw.version))
        val image = assertIs<TeamImageResult.Image>(images.read(owner, group, game, draw.id, draw.version))
        val response = TeamLineupImageController({ admin }, images).image(
            RequestIdentity(subject = "admin"), group, game, draw.id, draw.version,
        )
        assertEquals("image/jpeg", response.headers.contentType.toString())
        assertTrue(response.headers.cacheControl.orEmpty().contains("no-store"))
        assertTrue(image.bytes.contentEquals(response.body))
        assertEquals(0, count("SELECT count(*) FROM notification_whatsapp_group_queue"))
    }

    @Test
    fun `compartilhar entrega o mesmo JPEG do WhatsApp e nao dispara um novo envio`() {
        bindWhatsApp()
        val draft = success(draws.draw(owner, group, game, UUID.randomUUID(), 3, null)).draw!!
        val draw = success(draws.publish(owner, group, game, draft.version)).draw!!
        val expected = TeamLineupImage.jpeg(drainWhatsApp().single())
        val images = TeamLineupImages(repository, JdbcPublishedLineups(dataSource), TeamLineupImage)
        val manual = assertIs<TeamImageResult.Image>(images.read(owner, group, game, draw.id, draw.version))
        assertTrue(expected.contentEquals(manual.bytes))
        assertTrue(drainWhatsApp().isEmpty())
    }

    @Test
    fun `sem vinculo ativo divulga so no app`() {
        fun publish() {
            val draw = success(draws.draw(owner, group, game, UUID.randomUUID(), 2, null)).draw!!
            assertTrue(success(draws.publish(owner, group, game, draw.version)).draw!!.published)
        }
        publish()
        bindWhatsApp()
        execute("UPDATE group_whatsapp_bindings SET enabled = false")
        publish()
        execute("UPDATE group_whatsapp_bindings SET enabled = true, broken_at = now()")
        publish()
        assertEquals(0, count("SELECT count(*) FROM notification_whatsapp_group_queue"))
        assertEquals(0, count("SELECT count(*) FROM group_messages WHERE event_kind = 'TEAMS_PUBLISHED'"))
    }

    @Test
    fun `fila ignora divulgacao superada e jogo encerrado`() {
        bindWhatsApp()
        fun publish(teams: Int) {
            now = now.plusSeconds(1)
            val draw = success(draws.draw(owner, group, game, UUID.randomUUID(), teams, null)).draw!!
            success(draws.publish(owner, group, game, draw.version))
        }
        publish(2)
        publish(3)
        assertEquals(3, drainWhatsApp().single().teams.size)
        publish(2)
        finish(game)
        assertTrue(drainWhatsApp().isEmpty())
        assertEquals(2, count("SELECT count(*) FROM notification_whatsapp_group_queue WHERE status = 'CANCELLED'"))
    }

    @Test
    fun `remocao depois de publicar atualiza a entrega pendente sem enfileirar outra mensagem`() {
        bindWhatsApp()
        val draw = success(draws.draw(owner, group, game, UUID.randomUUID(), 2, null)).draw!!
        val published = success(draws.publish(owner, group, game, draw.version)).draw!!
        val guest = published.teams.flatMap { it.players }.single { it.ref.guest }
        success(draws.remove(owner, group, game, published.version, guest.ref))
        assertFalse("Léo" in drainWhatsApp().single().teams.values.flatten().map { it.name })
        assertEquals(1, count("SELECT count(*) FROM notification_whatsapp_group_queue"))
    }

    @Test
    fun `vinculo desligado antes do envio cancela a escalacao`() {
        bindWhatsApp()
        val draw = success(draws.draw(owner, group, game, UUID.randomUUID(), 2, null)).draw!!
        success(draws.publish(owner, group, game, draw.version))
        execute("UPDATE group_whatsapp_bindings SET enabled = false")
        assertTrue(drainWhatsApp().isEmpty())
        assertEquals(1, count("SELECT count(*) FROM notification_whatsapp_group_queue WHERE status = 'CANCELLED'"))
    }

    private fun bindWhatsApp() = execute(
        "INSERT INTO group_whatsapp_bindings (group_id, whatsapp_jid, invite_code, group_name, instance_jid, created_by) " +
            "VALUES ('$group', '120363000000000000@g.us', 'invite-code', 'Vôlei do CERET', '5511999990000', '$owner')",
    )

    private fun drainWhatsApp(): List<WhatsAppTeamLineup> {
        val messages = mutableListOf<WhatsAppTeamLineup>()
        val queue = JdbcNotificationWhatsAppGroup(
            dataSource, JdbcTransactionRunner(dataSource), PublicAttendanceLinkFactory(URI("https://links.saqz.app")),
        )
        val directory = object : WhatsAppGroupDirectory {
            override fun groupInfo(jid: String) = WhatsAppGroupInfo(jid, "Vôlei do CERET", emptyList())
            override fun isMember(jid: String) = true
            override fun instanceStatus() = error("unexpected")
            override fun inviteInfo(inviteCode: String) = error("unexpected")
            override fun join(inviteCode: String) = error("unexpected")
        }
        queue.drain(
            object : NotificationWhatsAppGroupSender {
                override fun send(jid: String, messageId: UUID, text: String, buttons: List<WhatsAppGroupButton>) =
                    error("A escalação deve sair como uma única imagem")
                override fun sendTeams(jid: String, messageId: UUID, lineup: WhatsAppTeamLineup): WhatsAppDelivery {
                    assertEquals("120363000000000000@g.us", jid)
                    messages += lineup
                    return WhatsAppDelivery.Accepted
                }
            },
            directory,
        )
        return messages
    }

    @Test
    fun `mudancas a mao exigem a versao atual e o mesmo pedido nao sorteia duas vezes`() {
        rateEveryone()
        val request = UUID.randomUUID()
        val view = success(draws.draw(owner, group, game, request, 2, null))
        val repeated = success(draws.draw(owner, group, game, request, 2, null))
        assertEquals(view.draw!!.id, repeated.draw!!.id)
        assertEquals(1, count("SELECT count(*) FROM team_draws WHERE game_id = '$game'"))

        val draw = view.draw!!
        val a = draw.teams[0].players.first().ref
        val b = draw.teams[1].players.first().ref
        val swapped = success(draws.swap(admin, group, game, draw.version, a, b)).draw!!
        assertTrue(swapped.teams[1].players.any { it.ref == a })
        assertTrue(swapped.teams[0].players.any { it.ref == b })
        assertEquals(TeamDrawResult.Conflict, draws.swap(admin, group, game, draw.version, a, b))

        val removed = success(draws.remove(owner, group, game, swapped.version, a)).draw!!
        assertEquals(12, removed.teams.sumOf { it.players.size })
        val back = success(draws.addLate(owner, group, game, removed.version, a))
        assertNotNull(back.lateTeam)
        assertTrue(back.draw!!.teams[back.lateTeam!! - 1].players.any { it.ref == a && it.late })

        val moved = success(draws.move(owner, group, game, back.draw!!.version, b, if (swapped.teams[0].players.any { it.ref == b }) 2 else 1))
        assertEquals(13, moved.draw!!.teams.sumOf { it.players.size })
        assertEquals(4, count("SELECT swap_count FROM team_draws WHERE game_id = '$game'"))
        assertIs<TeamDrawResult.Invalid>(draws.draw(owner, group, game, UUID.randomUUID(), 7, null))
    }

    @Test
    fun `quem esta aqui limita o sorteio e jogo fechado nao sorteia`() {
        val here = repository.participants(group, game).take(8).map { it.ref }
        val view = success(draws.draw(owner, group, game, UUID.randomUUID(), 2, here))
        assertEquals(here.toSet(), view.draw!!.teams.flatMap { t -> t.players.map { it.ref } }.toSet())
        assertEquals(8, view.setup!!.participants.count { it.inDraw })
        assertEquals(13, view.setup!!.participants.size)

        execute("UPDATE games SET status = 'CANCELLED' WHERE id = '$game'")
        assertEquals(TeamDrawResult.Closed, draws.draw(owner, group, game, UUID.randomUUID(), 2, null))
    }

    @Test
    fun `pos-jogo do dono ajusta a forca dos times apontados e some da Inicio`() {
        rateEveryone(except = players.takeLast(2))
        val draw = success(draws.draw(owner, group, game, UUID.randomUUID(), 2, null)).draw!!
        success(draws.publish(owner, group, game, draw.version))
        assertEquals(TeamFeedbackResult.Closed, feedback.submit(owner, group, game, UUID.randomUUID(), TeamFeedbackAnswer(true, null, null, emptyMap())))
        finish(game)

        assertEquals(listOf(game), feedback.pending(owner).map { it.gameId })
        assertEquals(emptyList(), feedback.pending(admin))
        assertEquals(TeamFeedbackResult.Forbidden, feedback.form(admin, group, game))
        val form = assertIs<TeamFeedbackResult.Success<br.com.saqz.groups.application.teams.TeamFeedbackForm>>(feedback.form(owner, group, game)).value
        assertEquals(13, form.teams.sumOf { it.players.size })

        val request = UUID.randomUUID()
        val outcome = assertIs<TeamFeedbackResult.Success<br.com.saqz.groups.application.teams.TeamFeedbackOutcome>>(
            feedback.submit(owner, group, game, request, TeamFeedbackAnswer(false, 1, 2, emptyMap())),
        ).value
        assertEquals(13, outcome.adjustedCount)
        val strong = draw.teams[0].players.map { it.ref }
        val weak = draw.teams[1].players.map { it.ref }
        strong.filter { !it.guest }.forEach { ref ->
            val card = repository.memberCard(group, ref.memberId)!!
            assertEquals(if (card.ratings == null) 0.3 else 0.1, card.adjustment, "forte $ref")
        }
        weak.filter { !it.guest }.forEach { ref ->
            val card = repository.memberCard(group, ref.memberId)!!
            assertEquals(if (card.ratings == null) -0.3 else -0.1, card.adjustment, "fraco $ref")
        }
        assertNotNull(repository.guestCard(group, "leo"))
        assertEquals(emptyList(), feedback.pending(owner))
        // Repetir o mesmo pedido devolve o mesmo resultado; outra resposta para o mesmo jogo é recusada.
        assertIs<TeamFeedbackResult.Success<*>>(feedback.submit(owner, group, game, request, TeamFeedbackAnswer(false, 1, 2, emptyMap())))
        assertEquals(TeamFeedbackResult.Closed, feedback.submit(owner, group, game, UUID.randomUUID(), TeamFeedbackAnswer(true, null, null, emptyMap())))
    }

    @Test
    fun `quem destoou muda as notas e o app nao ajusta o resto`() {
        rateEveryone()
        val draw = success(draws.draw(owner, group, game, UUID.randomUUID(), 2, null)).draw!!
        success(draws.publish(owner, group, game, draw.version))
        finish(game)
        val above = draw.teams[0].players.first { !it.ref.guest }.ref
        val before = repository.memberCard(group, above.memberId)!!.ratings!!
        val outcome = assertIs<TeamFeedbackResult.Success<br.com.saqz.groups.application.teams.TeamFeedbackOutcome>>(
            feedback.submit(owner, group, game, UUID.randomUUID(), TeamFeedbackAnswer(false, 1, 2, mapOf(above to OutlierDirection.ABOVE))),
        ).value
        assertEquals(0, outcome.adjustedCount)
        assertEquals(before.shifted(1), repository.memberCard(group, above.memberId)!!.ratings)
        assertEquals(0, count("SELECT count(*) FROM team_skill_cards WHERE adjustment <> 0"))
        assertEquals(1, count("SELECT count(*) FROM team_skill_card_events WHERE kind = 'OUTLIER_ABOVE'"))
    }

    @Test
    fun `aviso do pos-jogo vai so para o dono, uma vez por jogo`() {
        rateEveryone()
        val draw = success(draws.draw(owner, group, game, UUID.randomUUID(), 2, null)).draw!!
        success(draws.publish(owner, group, game, draw.version))
        assertEquals(0, notices.run())
        finish(game)
        assertEquals(1, notices.run())
        assertEquals(0, notices.run())
        assertEquals(1, count("SELECT count(*) FROM group_messages WHERE event_kind = 'TEAM_FEEDBACK' AND game_id = '$game' AND channel = 'FIRST_MEMBER'"))
        assertEquals(
            listOf(owner.toString()),
            strings("SELECT n.recipient_id::text FROM group_notifications n JOIN group_messages m ON m.id = n.message_id WHERE m.event_kind = 'TEAM_FEEDBACK'"),
        )
        val title = strings("SELECT push_title FROM group_messages WHERE event_kind = 'TEAM_FEEDBACK'").single()
        assertEquals("Vôlei do CERET: os times ficaram equilibrados?", title)
    }

    private fun success(result: TeamDrawResult): TeamsView = assertIs<TeamDrawResult.Success>(result).view

    private fun rateEveryone(except: List<UUID> = emptyList()) {
        players.filter { it !in except }.forEachIndexed { index, id ->
            val base = 1 + index % 5
            cards.saveMember(owner, group, id, CardRatingsUpdate.Rate(SkillRatings(base, base, base, (base % 5) + 1, base, base)), null)
        }
    }

    private fun finish(game: UUID) {
        execute(
            "UPDATE games SET status = 'COMPLETED', starts_at = TIMESTAMPTZ '${now.minusSeconds(4 * 3600)}', " +
                "confirmation_deadline = TIMESTAMPTZ '${now.minusSeconds(5 * 3600)}' WHERE id = '$game'",
        )
    }

    private fun user(name: String): UUID = UUID.randomUUID().also { id ->
        execute(
            "INSERT INTO access_users (id, firebase_subject, email_verified, display_name, created_at, updated_at) " +
                "VALUES ('$id', 'sub-$id', true, '$name', now(), now())",
        )
    }

    private fun membership(user: UUID, role: String) = execute(
        "INSERT INTO group_memberships (group_id, user_id, role, created_at, updated_at) VALUES ('$group', '$user', '$role', now(), now())",
    )

    private fun game(hoursFromNow: Long, status: String): UUID = UUID.randomUUID().also { id ->
        val startsAt = now.plusSeconds(hoursFromNow * 3600)
        execute(
            "INSERT INTO games (id, group_id, title, local_date, local_time, zone_id, starts_at, duration_minutes, " +
                "confirmation_deadline, venue_name, venue_address, capacity, status, published_at, created_at, updated_at) VALUES " +
                "('$id', '$group', 'Treino', DATE '2026-12-15', TIME '19:30', 'America/Sao_Paulo', TIMESTAMPTZ '$startsAt', 90, " +
                "TIMESTAMPTZ '${startsAt.minusSeconds(3600)}', 'Arena', 'Rua Central 100', 18, '$status', now(), now(), now())",
        )
    }

    private fun confirm(game: UUID, member: UUID, guestSeq: Int = 0, name: String = "Pessoa") = execute(
        "INSERT INTO game_attendance (game_id, group_id, member_user_id, guest_seq, status, responded_at, updated_at, version, member_display_name) " +
            "VALUES ('$game', '$group', '$member', $guestSeq, 'CONFIRMED', now(), now(), 1, '$name')",
    )

    private fun count(sql: String): Int = strings(sql).single().toInt()

    private fun strings(sql: String): List<String> = dataSource.connection.use { connection ->
        connection.createStatement().use { statement ->
            statement.executeQuery(sql).use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }
        }
    }

    private fun execute(sql: String) {
        dataSource.connection.use { connection -> connection.createStatement().use { it.execute(sql) } }
    }
}
