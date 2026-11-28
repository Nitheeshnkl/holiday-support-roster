ALTER TABLE roster_revision_request
    ADD COLUMN request_fingerprint CHAR(64) NULL AFTER reason;
