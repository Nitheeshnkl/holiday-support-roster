ALTER TABLE employee
    MODIFY employment_start_date DATE NULL;

SET @drop_employment_dates_check = IF(
    EXISTS (
        SELECT 1
        FROM information_schema.table_constraints
        WHERE constraint_schema = DATABASE()
          AND table_name = 'employee'
          AND constraint_name = 'ck_employee_employment_dates'
          AND constraint_type = 'CHECK'
    ),
    'ALTER TABLE employee DROP CHECK ck_employee_employment_dates',
    'SELECT 1'
);

PREPARE drop_employment_dates_check FROM @drop_employment_dates_check;
EXECUTE drop_employment_dates_check;
DEALLOCATE PREPARE drop_employment_dates_check;

ALTER TABLE employee
    ADD CONSTRAINT ck_employee_employment_dates
        CHECK (employment_start_date IS NULL
            OR employment_end_date IS NULL
            OR employment_end_date >= employment_start_date);
