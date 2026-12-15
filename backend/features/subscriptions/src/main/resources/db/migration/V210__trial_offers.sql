ALTER TABLE organizer_trial_prompts ADD COLUMN offer_date date;
CREATE TABLE trial_card_schedules (
    asaas_subscription_id text PRIMARY KEY,
    owner_user_id uuid NOT NULL REFERENCES organizer_trials(owner_user_id),
    first_due date NOT NULL,
    price_cents bigint NOT NULL CHECK (price_cents > 0),
    authorized_at timestamptz NOT NULL
);
CREATE INDEX trial_card_schedules_owner ON trial_card_schedules(owner_user_id);
