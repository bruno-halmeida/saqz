-- Sorteio de times equilibrados (SORT-001 a SORT-005, DEB-167).

-- Gênero do atleta no grupo, só para repartir as mulheres no grupo misto. Opcional: o atleta informa e dono ou admin
-- completam; o app nunca deduz pelo nome.
ALTER TABLE group_memberships ADD COLUMN gender varchar(8)
    CONSTRAINT ck_group_memberships_gender CHECK (gender IN ('FEMALE', 'MALE'));

-- Ficha do sorteio: seis notas de 1 a 5 (3 = média do grupo), uma por atleta do grupo ou por convidado (pelo nome).
-- Sem notas (todas nulas) = sem ficha: entra pela média do grupo. `adjustment` é o ajuste do app depois dos jogos
-- (soma em todas as notas, até 1 ponto para cada lado) e volta a zero quando dono ou admin editam as notas.
CREATE TABLE team_skill_cards (
    id uuid PRIMARY KEY,
    group_id uuid NOT NULL REFERENCES access_groups (id),
    user_id uuid REFERENCES access_users (id),
    guest_key varchar(80),
    guest_name varchar(80),
    guest_gender varchar(8),
    attack smallint,
    defense smallint,
    block smallint,
    setting smallint,
    pass smallint,
    serve smallint,
    adjustment numeric(3, 1) NOT NULL DEFAULT 0,
    rated_at timestamptz,
    rated_by uuid REFERENCES access_users (id),
    adjusted_at timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT ck_team_skill_cards_subject CHECK ((user_id IS NULL) <> (guest_key IS NULL)),
    CONSTRAINT ck_team_skill_cards_guest CHECK (
        (guest_key IS NULL AND guest_name IS NULL AND guest_gender IS NULL)
        OR (guest_key IS NOT NULL AND guest_name IS NOT NULL)),
    CONSTRAINT ck_team_skill_cards_guest_gender CHECK (guest_gender IN ('FEMALE', 'MALE')),
    CONSTRAINT ck_team_skill_cards_skills CHECK (
        (attack IS NULL AND defense IS NULL AND block IS NULL AND setting IS NULL AND pass IS NULL AND serve IS NULL
            AND rated_at IS NULL)
        OR (attack BETWEEN 1 AND 5 AND defense BETWEEN 1 AND 5 AND block BETWEEN 1 AND 5 AND setting BETWEEN 1 AND 5
            AND pass BETWEEN 1 AND 5 AND serve BETWEEN 1 AND 5 AND rated_at IS NOT NULL)),
    CONSTRAINT ck_team_skill_cards_adjustment CHECK (adjustment BETWEEN -1 AND 1)
);
CREATE UNIQUE INDEX ux_team_skill_cards_member ON team_skill_cards (group_id, user_id) WHERE user_id IS NOT NULL;
CREATE UNIQUE INDEX ux_team_skill_cards_guest ON team_skill_cards (group_id, guest_key) WHERE guest_key IS NOT NULL;

-- Histórico de cada mudança da ficha: notas e ajuste depois da mudança, quem e por quê.
CREATE TABLE team_skill_card_events (
    id bigserial PRIMARY KEY,
    card_id uuid NOT NULL REFERENCES team_skill_cards (id) ON DELETE CASCADE,
    kind varchar(16) NOT NULL
        CONSTRAINT ck_team_skill_card_events_kind CHECK (kind IN ('RATED', 'CLEARED', 'OUTLIER_ABOVE', 'OUTLIER_BELOW', 'AUTO_ADJUST')),
    game_id uuid,
    actor_id uuid,
    attack smallint,
    defense smallint,
    block smallint,
    setting smallint,
    pass smallint,
    serve smallint,
    adjustment numeric(3, 1) NOT NULL,
    occurred_at timestamptz NOT NULL
);
CREATE INDEX ix_team_skill_card_events_card ON team_skill_card_events (card_id, occurred_at);

-- Cada sorteio fica gravado (todos, inclusive os refeitos). `current` = o que vale para dono e admins; o grupo vê o
-- último divulgado (`published_at`). `swap_count` conta as mudanças à mão (troca, mover, incluir, tirar).
CREATE TABLE team_draws (
    id uuid PRIMARY KEY,
    group_id uuid NOT NULL,
    game_id uuid NOT NULL,
    request_id uuid NOT NULL,
    team_count smallint NOT NULL CONSTRAINT ck_team_draws_team_count CHECK (team_count BETWEEN 2 AND 12),
    seed bigint NOT NULL,
    signature text NOT NULL,
    candidates integer NOT NULL,
    five_one boolean NOT NULL,
    mixed boolean NOT NULL,
    current boolean NOT NULL,
    created_by uuid NOT NULL REFERENCES access_users (id),
    created_at timestamptz NOT NULL,
    published_by uuid REFERENCES access_users (id),
    published_at timestamptz,
    swap_count integer NOT NULL DEFAULT 0,
    version bigint NOT NULL DEFAULT 1,
    CONSTRAINT fk_team_draws_game FOREIGN KEY (group_id, game_id) REFERENCES games (group_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_team_draws_published CHECK ((published_at IS NULL) = (published_by IS NULL))
);
CREATE UNIQUE INDEX ux_team_draws_current ON team_draws (game_id) WHERE current;
CREATE UNIQUE INDEX ux_team_draws_request ON team_draws (game_id, request_id);
CREATE INDEX ix_team_draws_published ON team_draws (game_id, published_at DESC) WHERE published_at IS NOT NULL;

-- Quem está em cada time do sorteio, com a foto das notas usadas (as notas efetivas, já com o ajuste do app).
-- `initial_team` é o time do sorteio; `team_number` o de agora (troca e mover). Quem saiu fica com `removed_at`.
CREATE TABLE team_draw_players (
    draw_id uuid NOT NULL REFERENCES team_draws (id) ON DELETE CASCADE,
    member_user_id uuid NOT NULL,
    guest_seq smallint NOT NULL,
    team_number smallint NOT NULL CONSTRAINT ck_team_draw_players_team CHECK (team_number >= 1),
    initial_team smallint,
    display_name varchar(80) NOT NULL,
    host_name varchar(80),
    gender varchar(8) CONSTRAINT ck_team_draw_players_gender CHECK (gender IN ('FEMALE', 'MALE')),
    position public.athlete_position,
    rated boolean NOT NULL,
    attack numeric(4, 2) NOT NULL,
    defense numeric(4, 2) NOT NULL,
    block numeric(4, 2) NOT NULL,
    setting numeric(4, 2) NOT NULL,
    pass numeric(4, 2) NOT NULL,
    serve numeric(4, 2) NOT NULL,
    added_late boolean NOT NULL DEFAULT false,
    removed_at timestamptz,
    PRIMARY KEY (draw_id, member_user_id, guest_seq)
);

-- Resposta do dono depois do jogo: uma por jogo, sobre o último sorteio divulgado.
CREATE TABLE team_draw_feedback (
    game_id uuid PRIMARY KEY,
    group_id uuid NOT NULL,
    draw_id uuid NOT NULL REFERENCES team_draws (id) ON DELETE CASCADE,
    request_id uuid NOT NULL,
    balanced boolean NOT NULL,
    stronger_team smallint,
    weaker_team smallint,
    answered_by uuid NOT NULL REFERENCES access_users (id),
    answered_at timestamptz NOT NULL,
    adjusted_count integer NOT NULL DEFAULT 0,
    CONSTRAINT fk_team_draw_feedback_game FOREIGN KEY (group_id, game_id) REFERENCES games (group_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_team_draw_feedback_teams CHECK (
        (balanced AND stronger_team IS NULL AND weaker_team IS NULL)
        OR (NOT balanced AND stronger_team IS NOT NULL AND weaker_team IS NOT NULL AND stronger_team <> weaker_team))
);

CREATE TABLE team_draw_feedback_outliers (
    game_id uuid NOT NULL REFERENCES team_draw_feedback (game_id) ON DELETE CASCADE,
    member_user_id uuid NOT NULL,
    guest_seq smallint NOT NULL,
    direction varchar(6) NOT NULL CONSTRAINT ck_team_draw_feedback_outliers_direction CHECK (direction IN ('ABOVE', 'BELOW')),
    PRIMARY KEY (game_id, member_user_id, guest_seq)
);

-- Pergunta do pós-jogo ao dono (SORT-005): aviso de sistema no canal FIRST_MEMBER, como o "valor por jogo" (canal novo
-- quebraria os apps das lojas), com a marca `TEAM_FEEDBACK`. No máximo um por jogo.
ALTER TABLE group_messages DROP CONSTRAINT group_messages_event_kind_check;
ALTER TABLE group_messages ADD CONSTRAINT group_messages_event_kind_check
    CHECK (event_kind IN ('GAME_CANCELLED', 'GAME_SCHEDULE_CHANGED', 'MEMBER_JOINED_BY_LINK', 'SETTLE_TIME', 'GAME_FEE_UNDEFINED',
        'TEAM_FEEDBACK'));
CREATE UNIQUE INDEX ux_group_messages_team_feedback ON group_messages (game_id) WHERE event_kind = 'TEAM_FEEDBACK';
-- O aviso vem ligado ao jogo (o toque abre a pergunta daquele jogo): a regra da V126 com a exceção desta marca.
ALTER TABLE group_messages DROP CONSTRAINT group_messages_check;
ALTER TABLE group_messages ADD CONSTRAINT group_messages_check
    CHECK (channel = 'NOTICE' OR event_kind = 'TEAM_FEEDBACK'
        OR (channel IN ('REMINDER', 'GAME_OPEN', 'ATTENDANCE_WINDOW', 'WAITLIST_DEADLINE', 'FIRST_CONFIRMATION')) = (game_id IS NOT NULL));
