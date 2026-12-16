ALTER TABLE app_user DROP CONSTRAINT app_user_name_effect_check;

ALTER TABLE app_user ADD CONSTRAINT chk_app_user_name_effect
    CHECK (name_effect IN ('NONE', 'GOLD', 'COPPER', 'OCEAN', 'JADE', 'VIOLET', 'FLAME'));
