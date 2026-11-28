CREATE TABLE roster_period (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    period_code VARCHAR(40) NOT NULL,
    period_name VARCHAR(120) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    period_status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    created_at_utc DATETIME(6) NOT NULL,
    updated_at_utc DATETIME(6) NOT NULL,
    row_version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT pk_roster_period PRIMARY KEY (id),
    CONSTRAINT uq_roster_period_code UNIQUE (period_code),
    CONSTRAINT ck_roster_period_dates CHECK (end_date >= start_date),
    CONSTRAINT ck_roster_period_status CHECK (period_status IN ('OPEN','IN_REVIEW','PUBLISHED','CLOSED')),
    INDEX ix_roster_period_status_dates (period_status, start_date, end_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE roster_version (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    roster_period_id BIGINT UNSIGNED NOT NULL,
    version_number INT UNSIGNED NOT NULL,
    parent_version_id BIGINT UNSIGNED NULL,
    version_status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    change_reason VARCHAR(1000) NULL,
    created_by_user_account_id BIGINT UNSIGNED NOT NULL,
    published_by_user_account_id BIGINT UNSIGNED NULL,
    published_at_utc DATETIME(6) NULL,
    created_at_utc DATETIME(6) NOT NULL,
    updated_at_utc DATETIME(6) NOT NULL,
    row_version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT pk_roster_version PRIMARY KEY (id),
    CONSTRAINT uq_roster_version_number UNIQUE (roster_period_id, version_number),
    CONSTRAINT fk_roster_version_period FOREIGN KEY (roster_period_id) REFERENCES roster_period(id) ON DELETE RESTRICT,
    CONSTRAINT fk_roster_version_parent FOREIGN KEY (parent_version_id) REFERENCES roster_version(id) ON DELETE RESTRICT,
    CONSTRAINT fk_roster_version_creator FOREIGN KEY (created_by_user_account_id) REFERENCES user_account(id) ON DELETE RESTRICT,
    CONSTRAINT fk_roster_version_publisher FOREIGN KEY (published_by_user_account_id) REFERENCES user_account(id) ON DELETE RESTRICT,
    CONSTRAINT ck_roster_version_status CHECK (version_status IN ('DRAFT','REVIEWED','PUBLISHED','SUPERSEDED','CANCELLED')),
    INDEX ix_roster_version_period_status (roster_period_id, version_status),
    INDEX ix_roster_version_published_at (published_at_utc)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE roster_holiday_requirement_snapshot (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    roster_version_id BIGINT UNSIGNED NOT NULL,
    holiday_id BIGINT UNSIGNED NOT NULL,
    primary_count SMALLINT UNSIGNED NOT NULL,
    standby_count SMALLINT UNSIGNED NOT NULL,
    snapshot_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_roster_holiday_requirement_snapshot PRIMARY KEY (id),
    CONSTRAINT uq_roster_holiday_requirement UNIQUE (roster_version_id, holiday_id),
    CONSTRAINT fk_roster_requirement_version FOREIGN KEY (roster_version_id) REFERENCES roster_version(id) ON DELETE RESTRICT,
    CONSTRAINT fk_roster_requirement_holiday FOREIGN KEY (holiday_id) REFERENCES holiday(id) ON DELETE RESTRICT,
    CONSTRAINT ck_roster_requirement_counts CHECK (primary_count >= 1 AND standby_count >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE roster_slot (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    roster_version_id BIGINT UNSIGNED NOT NULL,
    holiday_id BIGINT UNSIGNED NOT NULL,
    slot_type VARCHAR(12) NOT NULL,
    slot_number SMALLINT UNSIGNED NOT NULL,
    created_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_roster_slot PRIMARY KEY (id),
    CONSTRAINT uq_roster_slot UNIQUE (roster_version_id, holiday_id, slot_type, slot_number),
    CONSTRAINT fk_roster_slot_requirement FOREIGN KEY (roster_version_id, holiday_id)
        REFERENCES roster_holiday_requirement_snapshot(roster_version_id, holiday_id) ON DELETE RESTRICT,
    CONSTRAINT ck_roster_slot_type CHECK (slot_type IN ('PRIMARY','STANDBY')),
    CONSTRAINT ck_roster_slot_number CHECK (slot_number >= 1),
    INDEX ix_roster_slot_version_holiday (roster_version_id, holiday_id, slot_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE generation_run (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    roster_version_id BIGINT UNSIGNED NOT NULL,
    run_number INT UNSIGNED NOT NULL,
    algorithm_version VARCHAR(40) NOT NULL,
    policy_version VARCHAR(40) NOT NULL,
    input_fingerprint_sha256 CHAR(64) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    run_status VARCHAR(20) NOT NULL DEFAULT 'RUNNING',
    feasibility_summary TEXT NULL,
    explanations TEXT NULL,
    created_by_user_account_id BIGINT UNSIGNED NOT NULL,
    started_at_utc DATETIME(6) NOT NULL,
    completed_at_utc DATETIME(6) NULL,
    created_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_generation_run PRIMARY KEY (id),
    CONSTRAINT uq_generation_run_number UNIQUE (roster_version_id, run_number),
    CONSTRAINT uq_generation_run_idempotency UNIQUE (idempotency_key),
    CONSTRAINT fk_generation_run_version FOREIGN KEY (roster_version_id) REFERENCES roster_version(id) ON DELETE RESTRICT,
    CONSTRAINT fk_generation_run_actor FOREIGN KEY (created_by_user_account_id) REFERENCES user_account(id) ON DELETE RESTRICT,
    CONSTRAINT ck_generation_run_status CHECK (run_status IN ('RUNNING','SUCCEEDED','FAILED','PARTIAL')),
    INDEX ix_generation_run_status_started (run_status, started_at_utc)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE generation_holiday_input (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    generation_run_id BIGINT UNSIGNED NOT NULL,
    holiday_id BIGINT UNSIGNED NOT NULL,
    holiday_date_snapshot DATE NOT NULL,
    primary_count_snapshot SMALLINT UNSIGNED NOT NULL,
    standby_count_snapshot SMALLINT UNSIGNED NOT NULL,
    holiday_timezone_snapshot VARCHAR(64) NOT NULL,
    input_order SMALLINT UNSIGNED NOT NULL,
    created_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_generation_holiday_input PRIMARY KEY (id),
    CONSTRAINT uq_generation_holiday UNIQUE (generation_run_id, holiday_id),
    CONSTRAINT uq_generation_holiday_order UNIQUE (generation_run_id, input_order),
    CONSTRAINT fk_generation_holiday_run FOREIGN KEY (generation_run_id) REFERENCES generation_run(id) ON DELETE RESTRICT,
    CONSTRAINT fk_generation_holiday_holiday FOREIGN KEY (holiday_id) REFERENCES holiday(id) ON DELETE RESTRICT,
    CONSTRAINT ck_generation_holiday_counts CHECK (primary_count_snapshot >= 1 AND standby_count_snapshot >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE generation_candidate_input (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    generation_run_id BIGINT UNSIGNED NOT NULL,
    employee_id BIGINT UNSIGNED NOT NULL,
    eligible_flag BOOLEAN NOT NULL,
    eligibility_reason VARCHAR(500) NULL,
    published_primary_count_snapshot INT UNSIGNED NOT NULL DEFAULT 0,
    last_published_primary_date DATE NULL,
    team_id_snapshot BIGINT UNSIGNED NULL,
    created_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_generation_candidate_input PRIMARY KEY (id),
    CONSTRAINT uq_generation_candidate UNIQUE (generation_run_id, employee_id),
    CONSTRAINT fk_generation_candidate_run FOREIGN KEY (generation_run_id) REFERENCES generation_run(id) ON DELETE RESTRICT,
    CONSTRAINT fk_generation_candidate_employee FOREIGN KEY (employee_id) REFERENCES employee(id) ON DELETE RESTRICT,
    CONSTRAINT fk_generation_candidate_team FOREIGN KEY (team_id_snapshot) REFERENCES team(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE assignment (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    roster_slot_id BIGINT UNSIGNED NOT NULL,
    roster_version_id BIGINT UNSIGNED NOT NULL,
    holiday_id BIGINT UNSIGNED NOT NULL,
    employee_id BIGINT UNSIGNED NOT NULL,
    assignment_origin VARCHAR(16) NOT NULL,
    assignment_status VARCHAR(20) NOT NULL DEFAULT 'PROPOSED',
    assigned_by_user_account_id BIGINT UNSIGNED NULL,
    generation_run_id BIGINT UNSIGNED NULL,
    source_assignment_id BIGINT UNSIGNED NULL,
    assignment_reason VARCHAR(1000) NULL,
    created_at_utc DATETIME(6) NOT NULL,
    updated_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_assignment PRIMARY KEY (id),
    CONSTRAINT uq_assignment_slot_employee UNIQUE (roster_slot_id, employee_id),
    CONSTRAINT uq_assignment_version_holiday_employee UNIQUE (roster_version_id, holiday_id, employee_id),
    CONSTRAINT fk_assignment_slot FOREIGN KEY (roster_slot_id) REFERENCES roster_slot(id) ON DELETE RESTRICT,
    CONSTRAINT fk_assignment_version FOREIGN KEY (roster_version_id) REFERENCES roster_version(id) ON DELETE RESTRICT,
    CONSTRAINT fk_assignment_holiday FOREIGN KEY (holiday_id) REFERENCES holiday(id) ON DELETE RESTRICT,
    CONSTRAINT fk_assignment_employee FOREIGN KEY (employee_id) REFERENCES employee(id) ON DELETE RESTRICT,
    CONSTRAINT fk_assignment_actor FOREIGN KEY (assigned_by_user_account_id) REFERENCES user_account(id) ON DELETE RESTRICT,
    CONSTRAINT fk_assignment_generation FOREIGN KEY (generation_run_id) REFERENCES generation_run(id) ON DELETE RESTRICT,
    CONSTRAINT fk_assignment_source FOREIGN KEY (source_assignment_id) REFERENCES assignment(id) ON DELETE RESTRICT,
    CONSTRAINT ck_assignment_origin CHECK (assignment_origin IN ('AUTO','MANUAL','REPLACEMENT')),
    CONSTRAINT ck_assignment_status CHECK (assignment_status IN ('PROPOSED','PUBLISHED','CURRENT','REPLACED','CANCELLED')),
    INDEX ix_assignment_employee_status_holiday (employee_id, assignment_status, holiday_id),
    INDEX ix_assignment_holiday_status (holiday_id, assignment_status),
    INDEX ix_assignment_version_status (roster_version_id, assignment_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE roster_operation_idempotency (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    idempotency_key VARCHAR(128) NOT NULL,
    operation_type VARCHAR(32) NOT NULL,
    resource_id BIGINT UNSIGNED NOT NULL,
    result_resource_id BIGINT UNSIGNED NOT NULL,
    created_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_roster_operation_idempotency PRIMARY KEY (id),
    CONSTRAINT uq_roster_operation_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT ck_roster_operation_type CHECK (operation_type IN ('PUBLISH','REVISION')),
    INDEX ix_roster_operation_resource (operation_type, resource_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
