package br.com.saqz.groups.adapter.output.jdbc.whatsapp

import br.com.saqz.groups.application.whatsapp.GroupWhatsAppBinding
import br.com.saqz.groups.application.whatsapp.GroupWhatsAppBindingRepository
import br.com.saqz.groups.application.whatsapp.WhatsAppJoinRequest
import org.springframework.jdbc.core.simple.JdbcClient
import java.sql.ResultSet
import java.sql.Timestamp
import java.sql.Types
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

class JdbcGroupWhatsAppBindingRepository(dataSource: DataSource) : GroupWhatsAppBindingRepository {
    private val jdbc = JdbcClient.create(dataSource)

    override fun find(groupId: UUID): GroupWhatsAppBinding? = jdbc.sql(SELECT)
        .param("groupId", groupId)
        .query { result, _ -> result.toBinding() }
        .optional()
        .orElse(null)

    override fun findByJid(whatsappJid: String): GroupWhatsAppBinding? = jdbc.sql(SELECT_BY_JID)
        .param("whatsappJid", whatsappJid)
        .query { result, _ -> result.toBinding() }
        .optional()
        .orElse(null)

    override fun upsert(binding: GroupWhatsAppBinding) {
        jdbc.sql(UPSERT)
            .param("groupId", binding.groupId)
            .param("whatsappJid", binding.whatsappJid)
            .param("inviteCode", binding.inviteCode)
            .param("groupName", binding.groupName)
            .param("instanceJid", binding.instanceJid)
            .param("enabled", binding.enabled)
            .param("brokenAt", binding.brokenAt?.let(Timestamp::from), Types.TIMESTAMP)
            .param("createdBy", binding.createdBy)
            .update()
    }

    override fun cancelPendingByGroup(groupId: UUID): Int = jdbc.sql(CANCEL_PENDING_BY_GROUP)
        .param("groupId", groupId)
        .update()

    override fun setEnabled(groupId: UUID, enabled: Boolean) {
        jdbc.sql(SET_ENABLED)
            .param("groupId", groupId)
            .param("enabled", enabled)
            .update()
    }

    override fun markBroken(groupId: UUID) {
        jdbc.sql(MARK_BROKEN)
            .param("groupId", groupId)
            .update()
    }

    override fun memberPhones(groupId: UUID): List<String> = jdbc.sql(MEMBER_PHONES)
        .param("groupId", groupId)
        .query(String::class.java)
        .list()
        .mapNotNull { phone -> phone?.filter(Char::isDigit)?.takeIf(String::isNotBlank) }
        .distinct()

    override fun lockGroup(groupId: UUID) {
        jdbc.sql(LOCK_GROUP).param("groupId", groupId).query(UUID::class.java).optional()
    }

    override fun findJoinRequest(groupId: UUID): WhatsAppJoinRequest? = jdbc.sql(SELECT_JOIN_REQUEST)
        .param("groupId", groupId)
        .query { result, _ -> result.toJoinRequest() }
        .optional()
        .orElse(null)

    override fun saveJoinRequest(
        groupId: UUID,
        whatsappJid: String,
        inviteCode: String,
        groupName: String,
        requestedBy: UUID,
    ): WhatsAppJoinRequest = jdbc.sql(SAVE_JOIN_REQUEST)
        .param("groupId", groupId)
        .param("whatsappJid", whatsappJid)
        .param("inviteCode", inviteCode)
        .param("groupName", groupName)
        .param("requestedBy", requestedBy)
        .query { result, _ -> result.toJoinRequest() }
        .single()

    override fun deleteJoinRequest(groupId: UUID) {
        jdbc.sql("DELETE FROM group_whatsapp_join_requests WHERE group_id = :groupId").param("groupId", groupId).update()
    }

    private fun ResultSet.toJoinRequest() = WhatsAppJoinRequest(
        groupId = getObject("group_id", UUID::class.java),
        whatsappJid = getString("whatsapp_jid"),
        inviteCode = getString("invite_code"),
        groupName = getString("group_name"),
        requestedBy = getObject("requested_by", UUID::class.java),
        requestedAt = getObject("requested_at", OffsetDateTime::class.java).toInstant(),
    )

    private fun ResultSet.toBinding() = GroupWhatsAppBinding(
        groupId = getObject("group_id", UUID::class.java),
        whatsappJid = getString("whatsapp_jid"),
        inviteCode = getString("invite_code"),
        groupName = getString("group_name"),
        instanceJid = getString("instance_jid"),
        enabled = getBoolean("enabled"),
        brokenAt = getObject("broken_at", OffsetDateTime::class.java)?.toInstant(),
        createdBy = getObject("created_by", UUID::class.java),
    )

    private companion object {
        const val COLUMNS =
            "group_id, whatsapp_jid, invite_code, group_name, instance_jid, enabled, broken_at, created_by"

        const val SELECT = "SELECT $COLUMNS FROM group_whatsapp_bindings WHERE group_id = :groupId"

        const val SELECT_BY_JID = "SELECT $COLUMNS FROM group_whatsapp_bindings WHERE whatsapp_jid = :whatsappJid"

        const val UPSERT = """
            INSERT INTO group_whatsapp_bindings (
                group_id, whatsapp_jid, invite_code, group_name, instance_jid, enabled, broken_at,
                created_by, created_at, updated_at
            ) VALUES (
                :groupId, :whatsappJid, :inviteCode, :groupName, :instanceJid, :enabled, :brokenAt,
                :createdBy, now(), now()
            )
            ON CONFLICT (group_id) DO UPDATE SET
                whatsapp_jid = EXCLUDED.whatsapp_jid,
                invite_code = EXCLUDED.invite_code,
                group_name = EXCLUDED.group_name,
                instance_jid = EXCLUDED.instance_jid,
                enabled = EXCLUDED.enabled,
                broken_at = EXCLUDED.broken_at,
                created_by = EXCLUDED.created_by,
                updated_at = now()
        """

        const val CANCEL_PENDING_BY_GROUP = """
            UPDATE notification_whatsapp_group_queue q SET status = 'CANCELLED', completed_at = now()
            WHERE q.status = 'PENDING'
              AND q.message_id IN (SELECT id FROM group_messages WHERE group_id = :groupId)
        """

        const val SET_ENABLED = """
            UPDATE group_whatsapp_bindings SET enabled = :enabled, updated_at = now()
            WHERE group_id = :groupId
        """

        const val MARK_BROKEN = """
            UPDATE group_whatsapp_bindings SET broken_at = now(), updated_at = now()
            WHERE group_id = :groupId
        """

        const val LOCK_GROUP = "SELECT id FROM access_groups WHERE id = :groupId FOR UPDATE"

        const val JOIN_REQUEST_COLUMNS = "group_id, whatsapp_jid, invite_code, group_name, requested_by, requested_at"

        const val SELECT_JOIN_REQUEST =
            "SELECT $JOIN_REQUEST_COLUMNS FROM group_whatsapp_join_requests WHERE group_id = :groupId"

        // O mesmo JID mantém a hora do primeiro pedido (as referências à tabela no SET são a linha que já existia).
        const val SAVE_JOIN_REQUEST = """
            INSERT INTO group_whatsapp_join_requests (
                group_id, whatsapp_jid, invite_code, group_name, requested_by, requested_at, checked_at
            ) VALUES (:groupId, :whatsappJid, :inviteCode, :groupName, :requestedBy, now(), now())
            ON CONFLICT (group_id) DO UPDATE SET
                requested_at = CASE WHEN group_whatsapp_join_requests.whatsapp_jid = EXCLUDED.whatsapp_jid
                    THEN group_whatsapp_join_requests.requested_at ELSE EXCLUDED.requested_at END,
                whatsapp_jid = EXCLUDED.whatsapp_jid,
                invite_code = EXCLUDED.invite_code,
                group_name = EXCLUDED.group_name,
                requested_by = EXCLUDED.requested_by,
                checked_at = now()
            RETURNING $JOIN_REQUEST_COLUMNS
        """

        const val MEMBER_PHONES = """
            SELECT users.phone
            FROM group_memberships memberships
            JOIN access_groups groups ON groups.id = memberships.group_id AND groups.deleted_at IS NULL
            JOIN access_users users ON users.id = memberships.user_id
            WHERE memberships.group_id = :groupId AND users.phone IS NOT NULL
            UNION
            SELECT owners.phone
            FROM access_groups groups
            JOIN access_users owners ON owners.id = groups.owner_user_id
            WHERE groups.id = :groupId AND groups.deleted_at IS NULL AND owners.phone IS NOT NULL
        """
    }
}
