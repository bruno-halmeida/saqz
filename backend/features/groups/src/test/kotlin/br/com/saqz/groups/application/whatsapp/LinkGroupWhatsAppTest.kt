package br.com.saqz.groups.application.whatsapp

import br.com.saqz.groups.application.create.TransactionRunner
import br.com.saqz.groups.application.read.GroupReadKey
import br.com.saqz.groups.application.read.GroupReadRepository
import br.com.saqz.groups.application.read.GroupReadSnapshot
import br.com.saqz.groups.domain.AccessName
import br.com.saqz.groups.domain.GroupRole
import br.com.saqz.groups.domain.IanaTimeZone
import org.junit.jupiter.api.Test
import java.util.UUID
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class LinkGroupWhatsAppTest {
    @Test
    fun `owner links a group enabling the channel with the instance phone in digits`() {
        val fixture = fixture()

        val result = assertIs<LinkGroupWhatsAppResult.Linked>(
            fixture.useCase.execute(actor, groupId, "https://chat.whatsapp.com/AbCdEf123456"),
        )

        assertEquals(WHA_GROUP_JID, result.binding.whatsappJid)
        assertEquals("AbCdEf123456", result.binding.inviteCode)
        assertEquals("Vôlei do CERET", result.binding.groupName)
        assertEquals(INSTANCE_PHONE, result.binding.instanceJid)
        assertEquals(true, result.binding.enabled)
        assertEquals(null, result.binding.brokenAt)
        assertEquals(groupId, result.binding.groupId)
        assertEquals(actor, result.binding.createdBy)
        assertEquals(GroupWhatsAppBindingStatus.ACTIVE, result.binding.status())
        assertEquals(listOf("AbCdEf123456"), fixture.directory.joins)
        assertEquals(listOf(WHA_GROUP_JID), fixture.directory.infos)
        assertEquals(listOf(result.binding), fixture.bindings.upserted)
        assertTrue(result.listSent)
        assertEquals(listOf(actor to groupId), fixture.list.calls)
    }

    @Test
    fun `the list goes out inside the link transaction, after the binding is stored and the group locked`() {
        val fixture = fixture()
        fixture.list.onPublish = {
            assertTrue(fixture.transaction.inside, "list outside the link transaction")
            assertEquals(listOf(groupId), fixture.bindings.locked)
            assertEquals(1, fixture.bindings.upserted.size)
        }

        assertIs<LinkGroupWhatsAppResult.Linked>(fixture.useCase.execute(actor, groupId, "AbCdEf123456"))

        assertEquals(1, fixture.list.calls.size)
    }

    @Test
    fun `a group without a game links without a list`() {
        val fixture = fixture()
        fixture.list.sends = false

        val result = assertIs<LinkGroupWhatsAppResult.Linked>(fixture.useCase.execute(actor, groupId, "AbCdEf123456"))

        assertFalse(result.listSent)
        assertEquals(1, fixture.list.calls.size)
    }

    @Test
    fun `linking again a whatsapp group that already receives does not repeat the list`() {
        val fixture = fixture()
        fixture.bindings.current = binding(groupId)

        val result = assertIs<LinkGroupWhatsAppResult.Linked>(fixture.useCase.execute(actor, groupId, "AbCdEf123456"))

        assertFalse(result.listSent)
        assertTrue(fixture.list.calls.isEmpty())
        assertEquals(0, fixture.bindings.cancelled)
    }

    @Test
    fun `a disabled or broken binding linked again switches the group on and sends the list`() {
        for (previous in listOf(binding(groupId).copy(enabled = false), binding(groupId).copy(brokenAt = Instant.EPOCH))) {
            val fixture = fixture()
            fixture.bindings.current = previous

            val result = assertIs<LinkGroupWhatsAppResult.Linked>(fixture.useCase.execute(actor, groupId, "AbCdEf123456"))

            assertTrue(result.listSent)
            assertEquals(GroupWhatsAppBindingStatus.ACTIVE, result.binding.status())
        }
    }

    @Test
    fun `another whatsapp group cancels what was queued for the old one and sends the list`() {
        val fixture = fixture()
        fixture.bindings.current = binding(groupId).copy(whatsappJid = "120363999999999999@g.us")

        val result = assertIs<LinkGroupWhatsAppResult.Linked>(fixture.useCase.execute(actor, groupId, "AbCdEf123456"))

        assertTrue(result.listSent)
        assertEquals(1, fixture.bindings.cancelled)
    }

    @Test
    fun `admin links a pure invite code`() {
        val fixture = fixture(role = GroupRole.ADMIN)

        assertIs<LinkGroupWhatsAppResult.Linked>(fixture.useCase.execute(actor, groupId, "AbCdEf123456"))

        assertEquals(listOf("AbCdEf123456"), fixture.directory.joins)
    }

    @Test
    fun `athlete cannot link`() {
        val fixture = fixture(role = GroupRole.ATHLETE)

        assertSame(LinkGroupWhatsAppResult.AccessForbidden, fixture.useCase.execute(actor, groupId, "AbCdEf123456"))
        assertTrue(fixture.bindings.upserted.isEmpty())
        assertTrue(fixture.directory.joins.isEmpty())
    }

    @Test
    fun `missing group cannot link`() {
        val fixture = fixture(groupExists = false)

        assertSame(LinkGroupWhatsAppResult.GroupNotFound, fixture.useCase.execute(actor, groupId, "AbCdEf123456"))
        assertTrue(fixture.directory.joins.isEmpty())
    }

    @Test
    fun `unrecognizable link is rejected before touching the provider`() {
        val fixture = fixture()

        assertSame(LinkGroupWhatsAppResult.InvalidInvite, fixture.useCase.execute(actor, groupId, "not a link"))
        assertTrue(fixture.directory.joins.isEmpty())
        assertTrue(fixture.directory.infos.isEmpty())
    }

    @Test
    fun `invalid invite from the provider is reported`() {
        for (error in listOf<DirectoryError>(DirectoryError.InvalidInvite, DirectoryError.NotInGroup)) {
            val fixture = fixture()
            fixture.directory.inviteFailure = error

            assertSame(LinkGroupWhatsAppResult.InvalidInvite, fixture.useCase.execute(actor, groupId, "AbCdEf123456"))
            assertTrue(fixture.bindings.upserted.isEmpty())
        }
    }

    @Test
    fun `disconnected instance is reported`() {
        val fixture = fixture()
        fixture.directory.instanceFailure = DirectoryError.Disconnected

        assertSame(
            LinkGroupWhatsAppResult.InstanceDisconnected,
            fixture.useCase.execute(actor, groupId, "AbCdEf123456"),
        )
        assertTrue(fixture.directory.joins.isEmpty())
    }

    @Test
    fun `provider failure is reported as unavailable`() {
        val fixture = fixture()
        fixture.directory.inviteFailure = DirectoryError.Unavailable("timeout")

        assertSame(
            LinkGroupWhatsAppResult.ProviderUnavailable,
            fixture.useCase.execute(actor, groupId, "AbCdEf123456"),
        )
    }

    @Test
    fun `no whatsapp admin match still joins while anti-sequestro is paused`() {
        val fixture = fixture(phones = listOf("5511900000000"))

        assertIs<LinkGroupWhatsAppResult.Linked>(fixture.useCase.execute(actor, groupId, "AbCdEf123456"))
        assertEquals(listOf("AbCdEf123456"), fixture.directory.joins)
    }

    @Test
    fun `invite without an admin phone still joins while anti-sequestro is paused`() {
        val fixture = fixture()
        fixture.directory.invite = WhatsAppGroupInfo(WHA_GROUP_JID, "Vôlei do CERET", emptyList())

        assertIs<LinkGroupWhatsAppResult.Linked>(fixture.useCase.execute(actor, groupId, "AbCdEf123456"))
        assertEquals(listOf("AbCdEf123456"), fixture.directory.joins)
    }

    @Test
    fun `a jid already bound to another saqz group is rejected`() {
        val fixture = fixture()
        fixture.bindings.byJid = binding(otherGroupId)

        assertSame(LinkGroupWhatsAppResult.JidInUse, fixture.useCase.execute(actor, groupId, "AbCdEf123456"))
        assertTrue(fixture.directory.joins.isEmpty())
    }

    @Test
    fun `relinking the same group is a normal upsert`() {
        val fixture = fixture()
        fixture.bindings.byJid = binding(groupId).copy(inviteCode = "OldInvite01", groupName = "Old name")

        val result = assertIs<LinkGroupWhatsAppResult.Linked>(
            fixture.useCase.execute(actor, groupId, "AbCdEf123456"),
        )

        assertEquals("AbCdEf123456", result.binding.inviteCode)
        assertEquals(listOf("AbCdEf123456"), fixture.directory.joins)
        assertEquals(listOf(result.binding), fixture.bindings.upserted)
    }

    @Test
    fun `join that does not confirm membership waits for the whatsapp admin`() {
        val fixture = fixture()
        fixture.directory.member = false

        val result = assertIs<LinkGroupWhatsAppResult.AwaitingApproval>(
            fixture.useCase.execute(actor, groupId, "https://chat.whatsapp.com/AbCdEf123456"),
        )

        assertEquals(WHA_GROUP_JID, result.request.whatsappJid)
        assertEquals("AbCdEf123456", result.request.inviteCode)
        assertEquals("Vôlei do CERET", result.request.groupName)
        assertEquals(actor, result.request.requestedBy)
        assertEquals(result.request, fixture.bindings.joinRequest)
        assertTrue(fixture.bindings.upserted.isEmpty())
        assertTrue(fixture.list.calls.isEmpty())
    }

    @Test
    fun `group no longer reachable after join waits for the whatsapp admin`() {
        val fixture = fixture()
        fixture.directory.infoFailure = DirectoryError.NotInGroup

        assertIs<LinkGroupWhatsAppResult.AwaitingApproval>(fixture.useCase.execute(actor, groupId, "AbCdEf123456"))
        assertTrue(fixture.bindings.upserted.isEmpty())
        assertTrue(fixture.list.calls.isEmpty())
    }

    @Test
    fun `checking again after the admin approves links, clears the request and sends the list`() {
        val fixture = fixture()
        fixture.directory.member = false
        assertIs<LinkGroupWhatsAppResult.AwaitingApproval>(fixture.useCase.execute(actor, groupId, "AbCdEf123456"))

        // Pedir de novo enquanto o pedido existe pode falhar na Uazapi; a conferência é quem decide.
        fixture.directory.joinFailure = DirectoryError.Unavailable("HTTP 500: already requested")
        fixture.directory.member = true
        val result = assertIs<LinkGroupWhatsAppResult.Linked>(fixture.useCase.execute(actor, groupId, "AbCdEf123456"))

        assertTrue(result.listSent)
        assertNull(fixture.bindings.joinRequest)
        assertEquals(listOf(actor to groupId), fixture.list.calls)
        assertEquals(listOf("AbCdEf123456", "AbCdEf123456"), fixture.directory.joins)
    }

    @Test
    fun `checking again before the approval keeps waiting even when asking again fails`() {
        val fixture = fixture()
        fixture.directory.member = false
        assertIs<LinkGroupWhatsAppResult.AwaitingApproval>(fixture.useCase.execute(actor, groupId, "AbCdEf123456"))

        fixture.directory.joinFailure = DirectoryError.InvalidInvite
        assertIs<LinkGroupWhatsAppResult.AwaitingApproval>(fixture.useCase.execute(actor, groupId, "AbCdEf123456"))

        assertTrue(fixture.bindings.upserted.isEmpty())
        assertTrue(fixture.list.calls.isEmpty())
    }

    @Test
    fun `a group that asks for approval waits even when the first join fails`() {
        val fixture = fixture()
        fixture.directory.invite = fixture.directory.invite.copy(joinApprovalRequired = true)
        fixture.directory.joinFailure = DirectoryError.NotInGroup
        fixture.directory.member = false

        assertIs<LinkGroupWhatsAppResult.AwaitingApproval>(fixture.useCase.execute(actor, groupId, "AbCdEf123456"))
    }

    @Test
    fun `a disconnected instance while waiting is still reported`() {
        val fixture = fixture()
        fixture.directory.member = false
        assertIs<LinkGroupWhatsAppResult.AwaitingApproval>(fixture.useCase.execute(actor, groupId, "AbCdEf123456"))

        fixture.directory.joinFailure = DirectoryError.Disconnected
        assertSame(LinkGroupWhatsAppResult.InstanceDisconnected, fixture.useCase.execute(actor, groupId, "AbCdEf123456"))
    }

    @Test
    fun `a request for another whatsapp group does not excuse a failed join`() {
        val fixture = fixture()
        fixture.bindings.joinRequest = WhatsAppJoinRequest(
            groupId, "120363999999999999@g.us", "OtherInvite1", "Outro", actor, Instant.EPOCH,
        )
        fixture.directory.joinFailure = DirectoryError.NotInGroup
        fixture.directory.member = false

        assertSame(LinkGroupWhatsAppResult.InvalidInvite, fixture.useCase.execute(actor, groupId, "AbCdEf123456"))
    }

    @Test
    fun `join rejected by the provider is an invalid invite`() {
        val fixture = fixture()
        fixture.directory.joinFailure = DirectoryError.NotInGroup
        fixture.directory.member = false

        assertSame(LinkGroupWhatsAppResult.InvalidInvite, fixture.useCase.execute(actor, groupId, "AbCdEf123456"))
        assertTrue(fixture.bindings.upserted.isEmpty())
    }

    @Test
    fun `join rejected after the instance is already in the group still binds`() {
        val fixture = fixture()
        fixture.directory.joinFailure = DirectoryError.NotInGroup

        assertIs<LinkGroupWhatsAppResult.Linked>(fixture.useCase.execute(actor, groupId, "AbCdEf123456"))
        assertEquals(1, fixture.bindings.upserted.size)
    }

    private fun fixture(
        role: GroupRole? = GroupRole.OWNER,
        groupExists: Boolean = true,
        phones: List<String> = listOf(ADMIN_PHONE),
    ): Fixture {
        val read = FixedGroupReadRepository(role, groupExists)
        val bindings = RecordingBindings()
        bindings.phones = phones
        val directory = FakeDirectory()
        val transaction = TrackingTransactionRunner()
        val list = RecordingLinkedList()
        return Fixture(LinkGroupWhatsApp(transaction, read, bindings, directory, list), bindings, directory, list, transaction)
    }

    private class TrackingTransactionRunner : TransactionRunner {
        var inside = false

        override fun <T> inTransaction(block: () -> T): T {
            inside = true
            try {
                return block()
            } finally {
                inside = false
            }
        }
    }

    private class RecordingLinkedList : WhatsAppLinkedList {
        var sends = true
        var onPublish: () -> Unit = {}
        val calls = mutableListOf<Pair<UUID, UUID>>()

        override fun publish(actor: UUID, groupId: UUID): Boolean {
            onPublish()
            calls += actor to groupId
            return sends
        }
    }

    private fun binding(targetGroup: UUID) = GroupWhatsAppBinding(
        groupId = targetGroup,
        whatsappJid = WHA_GROUP_JID,
        inviteCode = "Invite1234",
        groupName = "Vôlei do CERET",
        instanceJid = INSTANCE_PHONE,
        enabled = true,
        brokenAt = null,
        createdBy = actor,
    )

    private data class Fixture(
        val useCase: LinkGroupWhatsApp,
        val bindings: RecordingBindings,
        val directory: FakeDirectory,
        val list: RecordingLinkedList,
        val transaction: TrackingTransactionRunner,
    )

    private class FixedGroupReadRepository(
        private val role: GroupRole?,
        private val groupExists: Boolean,
    ) : GroupReadRepository {
        override fun find(key: GroupReadKey): GroupReadSnapshot? = if (groupExists) {
            GroupReadSnapshot(groupId, AccessName.from("Training Group"), IanaTimeZone.from("UTC"), role, 1)
        } else {
            null
        }
    }

    private class RecordingBindings : GroupWhatsAppBindingRepository {
        var byJid: GroupWhatsAppBinding? = null
        var current: GroupWhatsAppBinding? = null
        var phones: List<String> = emptyList()
        var joinRequest: WhatsAppJoinRequest? = null
        var cancelled = 0
        val upserted = mutableListOf<GroupWhatsAppBinding>()
        val locked = mutableListOf<UUID>()

        override fun find(groupId: UUID): GroupWhatsAppBinding? = current

        override fun findByJid(whatsappJid: String): GroupWhatsAppBinding? = byJid

        override fun upsert(binding: GroupWhatsAppBinding) {
            upserted += binding
            current = binding
        }

        override fun cancelPendingByGroup(groupId: UUID): Int = 1.also { cancelled += it }

        override fun lockGroup(groupId: UUID) {
            locked += groupId
        }

        override fun findJoinRequest(groupId: UUID): WhatsAppJoinRequest? = joinRequest

        override fun saveJoinRequest(
            groupId: UUID,
            whatsappJid: String,
            inviteCode: String,
            groupName: String,
            requestedBy: UUID,
        ): WhatsAppJoinRequest {
            val first = joinRequest?.takeIf { it.whatsappJid == whatsappJid }?.requestedAt ?: Instant.now()
            return WhatsAppJoinRequest(groupId, whatsappJid, inviteCode, groupName, requestedBy, first).also { joinRequest = it }
        }

        override fun deleteJoinRequest(groupId: UUID) {
            joinRequest = null
        }

        override fun setEnabled(groupId: UUID, enabled: Boolean) = Unit

        override fun markBroken(groupId: UUID) = Unit

        override fun memberPhones(groupId: UUID): List<String> = phones
    }

    private class FakeDirectory : WhatsAppGroupDirectory {
        var instance: String = INSTANCE_PHONE
        var instanceFailure: DirectoryError? = null
        var invite: WhatsAppGroupInfo = WhatsAppGroupInfo(WHA_GROUP_JID, "Vôlei do CERET", listOf(ADMIN_PHONE))
        var inviteFailure: DirectoryError? = null
        var joinFailure: DirectoryError? = null
        var info: WhatsAppGroupInfo = WhatsAppGroupInfo(WHA_GROUP_JID, "Vôlei do CERET", listOf(ADMIN_PHONE))
        var infoFailure: DirectoryError? = null
        var member: Boolean = true
        val joins = mutableListOf<String>()
        val infos = mutableListOf<String>()

        override fun instanceStatus(): String {
            instanceFailure?.let { throw it }
            return instance
        }

        override fun inviteInfo(inviteCode: String): WhatsAppGroupInfo {
            inviteFailure?.let { throw it }
            return invite
        }

        override fun join(inviteCode: String) {
            joins += inviteCode
            joinFailure?.let { throw it }
        }

        override fun groupInfo(jid: String): WhatsAppGroupInfo {
            infos += jid
            infoFailure?.let { throw it }
            return info
        }

        override fun isMember(jid: String): Boolean = member
    }

    private companion object {
        val actor: UUID = UUID.randomUUID()
        val groupId: UUID = UUID.randomUUID()
        val otherGroupId: UUID = UUID.randomUUID()
        const val WHA_GROUP_JID = "120363000000000000@g.us"
        const val INSTANCE_PHONE = "551153040175"
        const val ADMIN_PHONE = "5511988887777"
    }
}
