ALTER TABLE app_user DROP CONSTRAINT chk_app_user_name_effect;

ALTER TABLE app_user ADD CONSTRAINT chk_app_user_name_effect
    CHECK (name_effect IN ('NONE', 'GOLD', 'COPPER', 'OCEAN', 'JADE', 'VIOLET', 'FLAME',
                           'EMBER_GOLD', 'LIGHTNING', 'MIND_WAVE', 'STAR_CROWN'));

ALTER TABLE player_answers ADD COLUMN answer_order INTEGER;

ALTER TABLE just_one_attempts ADD COLUMN guesser_user_id UUID REFERENCES app_user(id);
CREATE INDEX idx_just_one_attempts_guesser ON just_one_attempts (guesser_user_id, session_id);
