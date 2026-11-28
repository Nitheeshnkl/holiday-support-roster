CREATE TABLE login_throttle_bucket (
    bucket_type VARCHAR(8) NOT NULL,
    bucket_key_hash BINARY(32) NOT NULL,
    window_started_at_utc DATETIME(6) NOT NULL,
    attempt_count INT UNSIGNED NOT NULL DEFAULT 0,
    failure_count INT UNSIGNED NOT NULL DEFAULT 0,
    blocked_until_utc DATETIME(6) NULL,
    last_failure_at_utc DATETIME(6) NULL,
    updated_at_utc DATETIME(6) NOT NULL,
    CONSTRAINT pk_login_throttle_bucket PRIMARY KEY (bucket_type, bucket_key_hash),
    CONSTRAINT ck_login_throttle_bucket_type CHECK (bucket_type IN ('ACCOUNT', 'IP')),
    INDEX ix_login_throttle_bucket_updated (updated_at_utc)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
