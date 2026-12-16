ALTER TABLE app_user ADD COLUMN new_name_effect VARCHAR(16) DEFAULT 'NONE' NOT NULL;
UPDATE app_user SET new_name_effect = name_effect;
ALTER TABLE app_user DROP COLUMN name_effect;
ALTER TABLE app_user ALTER COLUMN new_name_effect RENAME TO name_effect;

ALTER TABLE app_user ADD CONSTRAINT chk_app_user_name_effect
    CHECK (name_effect IN ('NONE', 'GOLD', 'COPPER', 'OCEAN', 'JADE', 'VIOLET', 'FLAME'));
