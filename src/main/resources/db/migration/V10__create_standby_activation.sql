CREATE TABLE standby_activation (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    standby_assignment_id BIGINT UNSIGNED NOT NULL,
    primary_assignment_id BIGINT UNSIGNED NOT NULL,
    activated_for_employee_id BIGINT UNSIGNED NOT NULL,
    activation_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVATED',
    activated_by_user_account_id BIGINT UNSIGNED NOT NULL,
    activation_reason VARCHAR(1000) NOT NULL,
    activated_at_utc DATETIME(6) NOT NULL,
    created_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_standby_activation PRIMARY KEY (id),
    CONSTRAINT uq_standby_activation_primary UNIQUE (primary_assignment_id),
    CONSTRAINT fk_standby_activation_standby FOREIGN KEY (standby_assignment_id) REFERENCES assignment(id) ON DELETE RESTRICT,
    CONSTRAINT fk_standby_activation_primary FOREIGN KEY (primary_assignment_id) REFERENCES assignment(id) ON DELETE RESTRICT,
    CONSTRAINT fk_standby_activation_employee FOREIGN KEY (activated_for_employee_id) REFERENCES employee(id) ON DELETE RESTRICT,
    CONSTRAINT fk_standby_activation_actor FOREIGN KEY (activated_by_user_account_id) REFERENCES user_account(id) ON DELETE RESTRICT,
    CONSTRAINT ck_standby_activation_status CHECK (activation_status IN ('ACTIVATED','CANCELLED')),
    INDEX ix_standby_activation_employee_time (activated_for_employee_id, activated_at_utc)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
