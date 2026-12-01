package br.com.saqz.groups.application.communication

import br.com.saqz.groups.application.create.TransactionRunner
import br.com.saqz.groups.application.read.GroupReadKey
import br.com.saqz.groups.application.read.GroupReadRepository
import br.com.saqz.groups.application.read.GroupReadSnapshot
import br.com.saqz.groups.domain.AccessName
import br.com.saqz.groups.domain.GroupRole
import br.com.saqz.groups.domain.IanaTimeZone
import java.time.Instant
import java.util.UUID

class CountingTransaction : TransactionRunner {
    var calls = 0
    override fun <T> inTransaction(block: () -> T): T {
        calls += 1
        return block()
    }
}

/** Grupo em que [role] é o papel de todo mundo; `role = null` significa "não é membro". */
class FixedRoleGroups(private val groupId: UUID, var role: GroupRole?) : GroupReadRepository {
    override fun find(key: GroupReadKey): GroupReadSnapshot? =
        if (key.groupId == groupId) {
            GroupReadSnapshot(groupId, AccessName.from("Grupo"), IanaTimeZone.from("UTC"), role, 1)
        } else null
}

/** Lista que saiu só para o grupo do WhatsApp, ao ligar o grupo. */
data class WhatsAppOnlyMessage(
    val groupId: UUID, val actor: UUID, val gameId: UUID, val body: String, val intro: String,
    val reminderOrigin: AttendanceUpdatesMode? = null,
)

data class PublishedMessage(
    val groupId: UUID, val actor: UUID, val channel: MessageChannel, val requestId: UUID, val body: String, val gameId: UUID?,
    val reminderOrigin: AttendanceUpdatesMode? = null,
)

class MemoryCommunicationRepository : GroupCommunicationRepository {
    var groupExists = true
    val published = mutableListOf<PublishedMessage>()
    val cancelled = mutableListOf<List<Any>>()
    val stored = mutableMapOf<Triple<UUID, MessageChannel, UUID>, GroupMessage>()
    var pageOfMessages: List<GroupMessage> = emptyList()
    var pageOfInbox: List<GroupNotification> = emptyList()
    var gameForReminder: ReminderGame? = null
    var roster = ReminderRoster(emptyList(), emptyList(), emptyList())
    var reminders = emptyList<ReminderCandidate>()
    var onChangeReminders = emptyList<ReminderCandidate>()
    val digests = mutableMapOf<UUID, String>()
    /** Hora gravada nas mensagens publicadas (o `created_at` do banco). */
    var clock: Instant = Instant.parse("2026-09-18T15:00:00Z")
    val onChangeAt = mutableListOf<Pair<UUID, Instant>>()
    var openGames = emptyList<ReminderCandidate>()
    var single: ReminderCandidate? = null
    var linkedList: LinkedListCandidate? = null
    val linkedListQueries = mutableListOf<Pair<UUID, UUID>>()
    val whatsappOnly = mutableListOf<WhatsAppOnlyMessage>()
    var windows = emptyList<AttendanceWindowCandidate>()
    val read = mutableListOf<Pair<UUID, Long>>()
    var preferences = NotificationPreferences()
    val savedPreferences = mutableListOf<Pair<UUID, NotificationPreferences>>()
    var lastBefore: Long? = Long.MIN_VALUE

    override fun lockGroup(groupId: UUID) = groupExists
    override fun messages(viewer: UUID, groupId: UUID, channel: MessageChannel, before: Long?): List<GroupMessage> {
        lastBefore = before
        return pageOfMessages
    }
    override fun findRequest(groupId: UUID, actor: UUID, channel: MessageChannel, requestId: UUID) =
        stored[Triple(actor, channel, requestId)]
    override fun publish(
        groupId: UUID, actor: UUID, channel: MessageChannel, requestId: UUID, body: String, gameId: UUID?,
        reminderOrigin: AttendanceUpdatesMode?,
    ): GroupMessage {
        published += PublishedMessage(groupId, actor, channel, requestId, body, gameId, reminderOrigin)
        if (reminderOrigin == AttendanceUpdatesMode.ON_CHANGE) onChangeAt += groupId to clock
        return message(groupId, actor, channel, body, gameId, sequence = published.size.toLong())
    }
    override fun publishGameCancelled(groupId: UUID, actor: UUID, gameId: UUID, body: String): GroupMessage {
        cancelled += listOf(groupId, actor, gameId, body)
        return message(groupId, actor, MessageChannel.NOTICE, body, gameId, sequence = 1)
    }
    override fun reminderGame(groupId: UUID, gameId: UUID) = gameForReminder
    override fun reminderRoster(groupId: UUID, gameId: UUID) = roster
    override fun reminderCandidates(mode: AttendanceUpdatesMode?) =
        if (mode == AttendanceUpdatesMode.ON_CHANGE) onChangeReminders else reminders
    override fun attendanceDigest(gameId: UUID) = digests[gameId]
    override fun saveAttendanceDigest(gameId: UUID, digest: String) { digests[gameId] = digest }
    override fun onChangeActivity(groupId: UUID, dayStart: Instant): OnChangeActivity {
        val times = onChangeAt.filter { it.first == groupId }.map { it.second }
        return OnChangeActivity(times.maxOrNull(), times.count { !it.isBefore(dayStart) })
    }
    override fun openGameCandidates() = openGames
    override fun reminderCandidate(groupId: UUID) = single
    override fun linkedListCandidate(groupId: UUID, linker: UUID): LinkedListCandidate? {
        linkedListQueries += groupId to linker
        return linkedList
    }
    override fun publishToWhatsAppGroup(
        groupId: UUID, actor: UUID, gameId: UUID, body: String, intro: String, reminderOrigin: AttendanceUpdatesMode?,
    ): GroupMessage {
        whatsappOnly += WhatsAppOnlyMessage(groupId, actor, gameId, body, intro, reminderOrigin)
        if (reminderOrigin == AttendanceUpdatesMode.ON_CHANGE) onChangeAt += groupId to clock
        return message(groupId, actor, MessageChannel.REMINDER, body, gameId)
    }
    /** "Eu mando a lista": lembretes gravados sem entrega, por requestId, com o código do Vou. */
    val shared = mutableMapOf<UUID, Pair<PublishedMessage, SharedReminder>>()
    override fun publishForSharing(groupId: UUID, actor: UUID, gameId: UUID, requestId: UUID, body: String): SharedReminder {
        val reminder = SharedReminder(gameId, "c".repeat(42) + shared.size.toString().last())
        shared[requestId] = PublishedMessage(groupId, actor, MessageChannel.REMINDER, requestId, body, gameId) to reminder
        return reminder
    }
    override fun findSharedReminder(groupId: UUID, actor: UUID, requestId: UUID) =
        shared[requestId]?.takeIf { it.first.groupId == groupId && it.first.actor == actor }?.second
    override fun attendanceWindowCandidates() = windows
    override fun inbox(actor: UUID, before: Long?): List<GroupNotification> {
        lastBefore = before
        return pageOfInbox
    }
    override fun markRead(actor: UUID, sequence: Long) { read += actor to sequence }
    override fun preferences(actor: UUID) = preferences
    override fun savePreferences(actor: UUID, preferences: NotificationPreferences): NotificationPreferences {
        savedPreferences += actor to preferences
        return preferences
    }
}

fun message(
    groupId: UUID, author: UUID, channel: MessageChannel, body: String, gameId: UUID? = null, sequence: Long = 1, id: UUID = UUID.randomUUID(),
) = GroupMessage(id, sequence, groupId, author, "Autor", channel, body, gameId, 0, Instant.parse("2026-09-20T12:00:00Z"))
