CREATE TABLE staffing_gap (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    roster_version_id BIGINT UNSIGNED NOT NULL,
    holiday_id BIGINT UNSIGNED NOT NULL,
    slot_type VARCHAR(12) NOT NULL,
    slot_number SMALLINT UNSIGNED NOT NULL,
    gap_status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    reason VARCHAR(500) NOT NULL,
    resolved_assignment_id BIGINT UNSIGNED NULL,
    created_at_utc DATETIME(6) NOT NULL,
    resolved_at_utc DATETIME(6) NULL,
    CONSTRAINT pk_staffing_gap PRIMARY KEY (id),
    CONSTRAINT uq_staffing_gap_slot UNIQUE (roster_version_id, holiday_id, slot_type, slot_number),
    CONSTRAINT fk_staffing_gap_version FOREIGN KEY (roster_version_id) REFERENCES roster_version(id) ON DELETE RESTRICT,
    CONSTRAINT fk_staffing_gap_holiday FOREIGN KEY (holiday_id) REFERENCES holiday(id) ON DELETE RESTRICT,
    CONSTRAINT ck_staffing_gap_type CHECK (slot_type IN ('PRIMARY','STANDBY')),
    CONSTRAINT ck_staffing_gap_status CHECK (gap_status IN ('OPEN','RESOLVED')),
    INDEX ix_staffing_gap_status_holiday (gap_status, holiday_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
