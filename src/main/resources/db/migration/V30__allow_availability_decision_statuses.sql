ALTER TABLE availability_record
    DROP CHECK ck_availability_status,
    ADD CONSTRAINT ck_availability_status
        CHECK (status IN ('PENDING','APPROVED','REJECTED','ACTIVE','CANCELLED','SUPERSEDED'));
