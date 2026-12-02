ALTER TABLE assignment_change
    DROP CHECK ck_assignment_change_type,
    ADD CONSTRAINT ck_assignment_change_type
        CHECK (change_type IN ('REPLACEMENT', 'MANUAL_REVISION', 'CANCELLATION', 'STANDBY_PROMOTION'));

CREATE TABLE standby_vacancy (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    replacement_request_id BIGINT UNSIGNED NOT NULL,
    source_standby_assignment_id BIGINT UNSIGNED NOT NULL,
    roster_version_id BIGINT UNSIGNED NOT NULL,
    roster_slot_id BIGINT UNSIGNED NOT NULL,
    holiday_id BIGINT UNSIGNED NOT NULL,
    promoted_employee_id BIGINT UNSIGNED NOT NULL,
    vacancy_status VARCHAR(16) NOT NULL DEFAULT 'OPEN',
    resolved_by_user_account_id BIGINT UNSIGNED NULL,
    selected_employee_id BIGINT UNSIGNED NULL,
    resolution_reason VARCHAR(1000) NULL,
    resolved_at_utc DATETIME(6) NULL,
    created_at_utc DATETIME(6) NOT NULL,
    row_version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_standby_vacancy_request UNIQUE (replacement_request_id),
    CONSTRAINT fk_standby_vacancy_request FOREIGN KEY (replacement_request_id)
        REFERENCES replacement_request(id) ON DELETE RESTRICT,
    CONSTRAINT fk_standby_vacancy_source_assignment FOREIGN KEY (source_standby_assignment_id)
        REFERENCES assignment(id) ON DELETE RESTRICT,
    CONSTRAINT fk_standby_vacancy_version FOREIGN KEY (roster_version_id)
        REFERENCES roster_version(id) ON DELETE RESTRICT,
    CONSTRAINT fk_standby_vacancy_slot FOREIGN KEY (roster_slot_id)
        REFERENCES roster_slot(id) ON DELETE RESTRICT,
    CONSTRAINT fk_standby_vacancy_holiday FOREIGN KEY (holiday_id)
        REFERENCES holiday(id) ON DELETE RESTRICT,
    CONSTRAINT fk_standby_vacancy_promoted_employee FOREIGN KEY (promoted_employee_id)
        REFERENCES employee(id) ON DELETE RESTRICT,
    CONSTRAINT fk_standby_vacancy_resolver FOREIGN KEY (resolved_by_user_account_id)
        REFERENCES user_account(id) ON DELETE RESTRICT,
    CONSTRAINT fk_standby_vacancy_selected_employee FOREIGN KEY (selected_employee_id)
        REFERENCES employee(id) ON DELETE RESTRICT,
    CONSTRAINT ck_standby_vacancy_status CHECK (vacancy_status IN ('OPEN', 'RESOLVED')),
    CONSTRAINT ck_standby_vacancy_resolution CHECK (
        (vacancy_status = 'OPEN' AND resolved_by_user_account_id IS NULL
            AND selected_employee_id IS NULL AND resolved_at_utc IS NULL)
        OR
        (vacancy_status = 'RESOLVED' AND resolved_by_user_account_id IS NOT NULL
            AND selected_employee_id IS NOT NULL AND resolved_at_utc IS NOT NULL
            AND resolution_reason IS NOT NULL)
    ),
    INDEX ix_standby_vacancy_status_created (vacancy_status, created_at_utc, id),
    INDEX ix_standby_vacancy_version_status (roster_version_id, vacancy_status)
) ENGINE=InnoDB;
