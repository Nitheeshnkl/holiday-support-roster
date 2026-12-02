ALTER TABLE employee
    ADD COLUMN legacy_display_name VARCHAR(160) NULL AFTER last_name;
