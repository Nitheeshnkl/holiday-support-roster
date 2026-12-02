ALTER TABLE replacement_request
    ADD COLUMN request_fingerprint CHAR(64) NULL AFTER idempotency_key;

ALTER TABLE replacement_decision
    ADD COLUMN decision_fingerprint CHAR(64) NULL AFTER idempotency_key;
