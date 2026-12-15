package br.com.saqz.groups.adapter.output.jdbc.game

import br.com.saqz.groups.application.game.recurrence.MaterializedGameOccurrence
import br.com.saqz.groups.application.game.GameScheduleConflictWriteException
import br.com.saqz.groups.application.game.WeeklyGameRoom
import br.com.saqz.groups.application.game.series.GameFeeDefault
import br.com.saqz.groups.application.game.series.OccupiedRange
import br.com.saqz.groups.application.game.series.SeriesOccurrenceView
import br.com.saqz.groups.application.game.series.WeeklySeriesRepository
import br.com.saqz.groups.application.game.series.WeeklySeriesView
import br.com.saqz.groups.domain.GroupRole
import br.com.saqz.groups.domain.game.GameStatus
import br.com.saqz.groups.domain.game.GameVenueSnapshot
import br.com.saqz.groups.domain.game.recurrence.ResolvedWeeklyOccurrence
import br.com.saqz.groups.domain.game.recurrence.WeeklySeriesRule
import br.com.saqz.groups.domain.game.recurrence.WeeklySlotRule
import java.sql.Connection
import java.sql.Timestamp
import java.time.Instant
import java.time.DayOfWeek
import java.util.UUID
import javax.sql.DataSource

class JdbcWeeklySeriesRepository(private val dataSource: DataSource) : WeeklySeriesRepository {
    override fun role(actor: UUID, groupId: UUID): GroupRole? = dataSource.connection.use { c -> c.prepareStatement(ROLE).use { s -> s.setObject(1,actor);s.setObject(2,actor);s.setObject(3,groupId);s.setObject(4,actor);s.setObject(5,actor);s.executeQuery().use { r -> if(r.next()) GroupRole.valueOf(r.getString(1)) else null } } }

    override fun gameFeeDefault(groupId: UUID): GameFeeDefault? = dataSource.connection.use { c ->
        c.prepareStatement("SELECT default_game_fee_cents, default_no_game_fee FROM access_groups WHERE id = ? AND deleted_at IS NULL").use { s ->
            s.setObject(1, groupId)
            s.executeQuery().use { r -> if (r.next()) GameFeeDefault(r.getObject(1, java.lang.Long::class.java)?.toLong(), r.getBoolean(2)) else null }
        }
    }

    override fun create(rule: WeeklySeriesRule, occurrences: List<MaterializedGameOccurrence>, adopted: List<ResolvedWeeklyOccurrence>): Boolean =
        create(rule, occurrences, adopted, null)

    override fun create(rule: WeeklySeriesRule, occurrences: List<MaterializedGameOccurrence>, adopted: List<ResolvedWeeklyOccurrence>, weeklyGameLimit: Int?): Boolean = try {
        transaction { c ->
            // A trava semanal vem antes do FOR UPDATE do grupo: quem cria jogo avulso a pega antes de inserir (a FK
            // trava o grupo em KEY SHARE), e a ordem inversa daria deadlock.
            if (weeklyGameLimit != null) ConnectionWeeklyGameLedger(c).lock(rule.groupId)
            val activeGroup = c.prepareStatement("SELECT id FROM access_groups WHERE id=? AND deleted_at IS NULL FOR UPDATE").use { s -> s.setObject(1, rule.groupId); s.executeQuery().use { r -> r.next() } }
            if (!activeGroup) return@transaction false
            val inserted = c.prepareStatement(INSERT_SERIES).use { s -> s.setObject(1,rule.revisionId);s.setObject(2,rule.seriesId);s.setObject(3,rule.groupId);s.setString(4,rule.zoneId);s.setObject(5,rule.localStartDate);s.setObject(6,rule.localEndDate);s.setObject(7,rule.activeThroughDate);s.executeUpdate()==1 }
            if (!inserted) return@transaction false
            // As inserções filhas dependem do bloqueio FOR UPDATE do grupo ativo acima.
            rule.slots.forEach { slot -> c.prepareStatement(INSERT_SLOT).use { s -> s.setObject(1,rule.revisionId);s.setObject(2,rule.groupId);s.setObject(3,slot.slotKey);s.setString(4,slot.title);s.setInt(5,slot.weekday.value);s.setObject(6,slot.localTime);s.setInt(7,slot.durationMinutes);s.setObject(8,slot.venue.venueId);s.setString(9,slot.venue.name);s.setString(10,slot.venue.address);s.setString(11,slot.venue.court);s.setInt(12,slot.capacity);s.setInt(13,slot.confirmationLeadMinutes);s.setObject(14,slot.gameFeeCents);s.setBoolean(15,slot.noGameFee);s.executeUpdate() } }
            // Limite semanal do plano (Titular): a ocorrência que estouraria a semana não nasce.
            WeeklyGameRoom.fitting(ConnectionWeeklyGameLedger(c), weeklyGameLimit, rule.groupId, occurrences) { it.occurrence.localDate }
                .forEach { value -> val o=value.occurrence;val slot=o.slot;c.prepareStatement(INSERT_GAME).use { s -> s.setObject(1,value.id);s.setObject(2,o.groupId);s.setObject(3,o.seriesId);s.setObject(4,o.revisionId);s.setObject(5,slot.slotKey);s.setString(6,slot.title);s.setObject(7,o.localDate);s.setObject(8,o.localTime);s.setString(9,o.zoneId.value);s.setTimestamp(10,Timestamp.from(o.startsAt));s.setInt(11,slot.durationMinutes);s.setTimestamp(12,Timestamp.from(o.confirmationDeadline));s.setObject(13,slot.venue.venueId);s.setString(14,slot.venue.name);s.setString(15,slot.venue.address);s.setString(16,slot.venue.court);s.setInt(17,slot.capacity);s.setObject(18,slot.gameFeeCents);s.setTimestamp(19,Timestamp.from(value.createdAt));s.setTimestamp(20,Timestamp.from(value.createdAt));s.setBoolean(21,slot.noGameFee);s.executeUpdate() } }
            // O avulso publicado do horário vira o primeiro jogo da série, na mesma transação.
            adopted.forEach { c.adoptStandaloneGame(it) }
            true
        }
    } catch (failure: Exception) {
        if (failure.isGameScheduleConflict()) throw GameScheduleConflictWriteException()
        throw failure
    }

    override fun find(groupId: UUID, lineageId: UUID): WeeklySeriesView? = dataSource.connection.use { c ->
        c.prepareStatement(FIND_SERIES).use { s -> s.setObject(1,groupId);s.setObject(2,lineageId);s.executeQuery().use { r ->
            if(!r.next()) return@use null
            val revision=r.getObject("id",UUID::class.java)
            val slots=slots(c,revision)
            val rule=WeeklySeriesRule(groupId,lineageId,revision,r.getString("zone_id"),r.getObject("local_start_date",java.time.LocalDate::class.java),r.getObject("local_end_date",java.time.LocalDate::class.java),r.getObject("active_through_date",java.time.LocalDate::class.java),slots)
            WeeklySeriesView(rule,r.getInt("revision_number"),r.getLong("version"),occurrences(c,groupId,lineageId))
        } }
    }

    override fun occupiedStartsAt(groupId: UUID, lineageId: UUID, after: Instant): Set<Instant> = dataSource.connection.use { c ->
        c.prepareStatement(OCCUPIED_STARTS).use { s -> s.setObject(1,groupId);s.setTimestamp(2,Timestamp.from(after));s.setObject(3,lineageId);s.executeQuery().use { r -> buildSet { while (r.next()) add(r.getTimestamp(1).toInstant()) } } }
    }

    override fun occupiedRanges(groupId: UUID, lineageId: UUID, after: Instant): List<OccupiedRange> = dataSource.connection.use { c ->
        c.prepareStatement(OCCUPIED_RANGES).use { s -> s.setObject(1,groupId);s.setTimestamp(2,Timestamp.from(after));s.setObject(3,lineageId);s.executeQuery().use { r -> buildList { while (r.next()) add(OccupiedRange(r.getTimestamp(1).toInstant(), r.getTimestamp(2).toInstant())) } } }
    }

    override fun adoptableStartsAt(groupId: UUID, lineageId: UUID, after: Instant): Set<Instant> = dataSource.connection.use { c ->
        c.prepareStatement(ADOPTABLE_STARTS).use { s -> s.setObject(1,groupId);s.setTimestamp(2,Timestamp.from(after));s.executeQuery().use { r -> buildSet { while (r.next()) add(r.getTimestamp(1).toInstant()) } } }
    }

    override fun openSeries(): List<Pair<UUID, UUID>> = dataSource.connection.use { c -> c.prepareStatement(OPEN_SERIES).use { s -> s.executeQuery().use { r -> buildList { while (r.next()) add(r.getObject(1, UUID::class.java) to r.getObject(2, UUID::class.java)) } } } }

    private fun slots(c:Connection, revision:UUID)=c.prepareStatement(FIND_SLOTS).use{s->s.setObject(1,revision);s.executeQuery().use{r->buildList{while(r.next())add(WeeklySlotRule(r.getObject("slot_key",UUID::class.java),DayOfWeek.of(r.getInt("weekday")),r.getObject("local_time",java.time.LocalTime::class.java),r.getInt("duration_minutes"),GameVenueSnapshot(r.getObject("venue_id",UUID::class.java),r.getString("venue_name"),r.getString("venue_address"),r.getString("venue_court")),r.getInt("capacity"),r.getInt("confirmation_lead_minutes"),r.getObject("game_fee_cents",java.lang.Long::class.java)?.toLong(),r.getString("title"),r.getBoolean("no_game_fee")))}}}
    private fun occurrences(c:Connection, group:UUID,lineage:UUID)=c.prepareStatement(FIND_GAMES).use{s->s.setObject(1,group);s.setObject(2,lineage);s.executeQuery().use{r->buildList{while(r.next())add(SeriesOccurrenceView(r.getObject("id",UUID::class.java),r.getObject("local_date",java.time.LocalDate::class.java),r.getObject("local_time",java.time.LocalTime::class.java),r.getTimestamp("starts_at").toInstant(),GameStatus.valueOf(r.getString("status")),r.getLong("version")))}}}
    private fun <T> transaction(block:(Connection)->T):T=dataSource.connection.use{c->c.autoCommit=false;try{block(c).also{c.commit()}}catch(e:Exception){c.rollback();throw e}}
    private companion object {
        const val ROLE="SELECT CASE WHEN g.owner_user_id=? THEN 'OWNER' ELSE m.role::text END FROM access_groups g LEFT JOIN group_memberships m ON m.group_id=g.id AND m.user_id=? WHERE g.id=? AND g.deleted_at IS NULL AND (g.owner_user_id=? OR m.user_id=?)"
        const val INSERT_SERIES="INSERT INTO game_series (id,lineage_id,group_id,revision_number,zone_id,local_start_date,local_end_date,active_through_date,created_at,updated_at) VALUES (?,?,?,1,?,?,?,?,now(),now()) ON CONFLICT (id) DO NOTHING"
        const val INSERT_SLOT="/* Grupo ativo bloqueado em create() */ INSERT INTO game_series_slots (series_revision_id,group_id,slot_key,title,weekday,local_time,duration_minutes,venue_id,venue_name,venue_address,venue_court,capacity,confirmation_lead_minutes,game_fee_cents,created_at,no_game_fee) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,now(),?)"
        // DEB-102 (V177): em grupo com posições, o gatilho de games copia as vagas por posição para o jogo e força capacity = soma delas; sem posições não muda nada.
        const val INSERT_GAME="/* Grupo ativo bloqueado em create() */ INSERT INTO games (id,group_id,series_id,series_revision_id,slot_key,title,local_date,local_time,zone_id,starts_at,duration_minutes,confirmation_deadline,venue_id,venue_name,venue_address,venue_court,capacity,game_fee_cents,status,created_at,updated_at,no_game_fee) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,'DRAFT',?,?,?)"
        const val FIND_SERIES="SELECT game_series.* FROM game_series JOIN access_groups g ON g.id=game_series.group_id AND g.deleted_at IS NULL WHERE game_series.group_id=? AND game_series.lineage_id=? ORDER BY game_series.revision_number DESC LIMIT 1"
        const val OPEN_SERIES="SELECT s.group_id,s.lineage_id FROM game_series s JOIN access_groups g ON g.id=s.group_id AND g.deleted_at IS NULL WHERE s.active_through_date IS NULL AND (s.local_end_date IS NULL OR s.local_end_date>=CURRENT_DATE) AND NOT EXISTS (SELECT 1 FROM game_series n WHERE n.group_id=s.group_id AND n.lineage_id=s.lineage_id AND n.revision_number>s.revision_number)"
        const val OCCUPIED_STARTS="SELECT starts_at FROM games WHERE group_id=? AND starts_at>? AND status IN ('DRAFT','PUBLISHED') AND (series_id IS NULL OR series_id<>?)"
        const val OCCUPIED_RANGES="SELECT starts_at,starts_at+duration_minutes*interval '1 minute' FROM games WHERE group_id=? AND starts_at+duration_minutes*interval '1 minute'>? AND status IN ('DRAFT','PUBLISHED') AND (series_id IS NULL OR series_id<>?)"
        const val ADOPTABLE_STARTS="SELECT starts_at FROM games WHERE group_id=? AND starts_at>? AND status='PUBLISHED' AND series_id IS NULL AND NOT detached_from_series"
        const val FIND_SLOTS="SELECT * FROM game_series_slots WHERE series_revision_id=? ORDER BY weekday,local_time,slot_key"
        const val FIND_GAMES="SELECT games.id,games.local_date,games.local_time,games.starts_at,games.status,games.version FROM games JOIN access_groups g ON g.id=games.group_id AND g.deleted_at IS NULL WHERE games.group_id=? AND games.series_id=? ORDER BY games.local_date,games.local_time,games.id LIMIT 256"
    }
}
