ALTER TABLE employee
    MODIFY employment_start_date DATE NULL;

ALTER TABLE employee
    DROP CHECK ck_employee_employment_dates;

ALTER TABLE employee
    ADD CONSTRAINT ck_employee_employment_dates
        CHECK (employment_start_date IS NULL
            OR employment_end_date IS NULL
            OR employment_end_date >= employment_start_date);

ALTER TABLE holiday
    ADD COLUMN description VARCHAR(500) NULL AFTER holiday_name,
    ADD COLUMN category VARCHAR(60) NULL AFTER description;
