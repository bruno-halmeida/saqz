-- A escalação usa a fila de WhatsApp dos avisos. Sem group_notifications, push ou mensagem particular.
-- O request_id identifica o sorteio e permite descartar entregas superadas por outra divulgação.
ALTER TABLE group_messages DROP CONSTRAINT group_messages_event_kind_check;
ALTER TABLE group_messages ADD CONSTRAINT group_messages_event_kind_check
    CHECK (event_kind IN ('GAME_CANCELLED', 'GAME_SCHEDULE_CHANGED', 'MEMBER_JOINED_BY_LINK', 'SETTLE_TIME', 'GAME_FEE_UNDEFINED',
        'TEAM_FEEDBACK', 'TEAMS_PUBLISHED'));
CREATE UNIQUE INDEX ux_group_messages_teams_published ON group_messages (request_id)
    WHERE event_kind = 'TEAMS_PUBLISHED';
