ALTER TABLE roster_holiday_requirement_snapshot
    ADD COLUMN holiday_date_snapshot DATE NULL AFTER holiday_id,
    ADD COLUMN holiday_name_snapshot VARCHAR(160) NULL AFTER holiday_date_snapshot,
    ADD COLUMN is_cancelled BOOLEAN NOT NULL DEFAULT FALSE AFTER standby_count;

UPDATE roster_holiday_requirement_snapshot rhs
JOIN holiday h ON h.id = rhs.holiday_id
SET rhs.holiday_date_snapshot = h.holiday_date,
    rhs.holiday_name_snapshot = h.holiday_name;

UPDATE roster_holiday_requirement_snapshot rhs
JOIN generation_run gr ON gr.roster_version_id = rhs.roster_version_id
JOIN generation_holiday_input gi
    ON gi.generation_run_id = gr.id AND gi.holiday_id = rhs.holiday_id
SET rhs.holiday_date_snapshot = gi.holiday_date_snapshot,
    rhs.primary_count = gi.primary_count_snapshot,
    rhs.standby_count = gi.standby_count_snapshot
WHERE gr.id = (
    SELECT MAX(latest.id)
    FROM generation_run latest
    JOIN generation_holiday_input latest_input
        ON latest_input.generation_run_id = latest.id
    WHERE latest.roster_version_id = rhs.roster_version_id
      AND latest_input.holiday_id = rhs.holiday_id
);

ALTER TABLE roster_holiday_requirement_snapshot
    MODIFY COLUMN holiday_date_snapshot DATE NOT NULL,
    MODIFY COLUMN holiday_name_snapshot VARCHAR(160) NOT NULL;
