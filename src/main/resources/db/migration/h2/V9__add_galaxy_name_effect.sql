ALTER TABLE app_user DROP CONSTRAINT chk_app_user_name_effect;

ALTER TABLE app_user ADD CONSTRAINT chk_app_user_name_effect
    CHECK (name_effect IN ('NONE', 'GOLD', 'COPPER', 'OCEAN', 'JADE', 'VIOLET', 'FLAME',
                           'EMBER_GOLD', 'LIGHTNING', 'MIND_WAVE', 'STAR_CROWN', 'GALAXY'));
