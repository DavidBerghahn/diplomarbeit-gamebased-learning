ALTER TABLE app_user
    ADD COLUMN name_effect VARCHAR(16) DEFAULT 'NONE' NOT NULL
    CHECK (name_effect IN ('NONE', 'GOLD'));

CREATE INDEX idx_session_participants_user ON session_participants (user_id);
