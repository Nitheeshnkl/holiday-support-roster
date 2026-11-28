CREATE TABLE account_invitation_idempotency (
    idempotency_key VARCHAR(128) NOT NULL,
    employee_id BIGINT UNSIGNED NOT NULL,
    created_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_account_invitation_idempotency PRIMARY KEY (idempotency_key),
    CONSTRAINT fk_invitation_idempotency_employee
        FOREIGN KEY (employee_id) REFERENCES employee(id) ON DELETE RESTRICT,
    INDEX ix_invitation_idempotency_employee (employee_id, created_at_utc)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
