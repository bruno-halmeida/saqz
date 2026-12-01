-- Onboarding na web, fatia 3. Ao ligar o grupo do WhatsApp, sai na hora a lista do próximo jogo com uma linha em cima
-- ("Ana colocou a lista do vôlei aqui. Toque em Vou para confirmar."). A linha é só do WhatsApp: o corpo continua o do
-- lembrete, e o envio é montado pela fila do grupo.
ALTER TABLE group_messages ADD COLUMN whatsapp_intro varchar(300);

-- Grupo do WhatsApp que pede aprovação de um admin: o Saqz pediu para entrar e a entrada ainda não foi confirmada. Um por
-- grupo Saqz; a conferência seguinte usa o mesmo pedido e ele some quando o vínculo se conclui.
CREATE TABLE group_whatsapp_join_requests (
    group_id uuid PRIMARY KEY REFERENCES access_groups(id),
    whatsapp_jid varchar(64) NOT NULL,
    invite_code varchar(64) NOT NULL,
    group_name varchar(200) NOT NULL,
    requested_by uuid NOT NULL REFERENCES access_users(id),
    requested_at timestamptz NOT NULL DEFAULT now(),
    checked_at timestamptz NOT NULL DEFAULT now()
);
