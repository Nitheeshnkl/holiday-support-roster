# QA Report

## Executed

- Full Maven suite: 83 tests passed, 0 failures, 0 errors.
- Frontend suite: 19 tests passed, 0 failures.
- MySQL persistence integration suite: 13 tests passed.

- Full Maven suite: 81 tests passed, 0 failures, 0 errors.
- Backend unit suite: passed.
- MySQL persistence integration suite: 13 tests passed.
- Frontend test suite: 18 tests passed.

## Verified areas

- Optional employee dates compile and pass unit tests.
- Search/team employee contract compiles.
- Roster authorization and calendar code compile.
- Flyway migrations apply successfully through V27 in MySQL 9.7.
- Holiday schema/entity drift for description/category is corrected.

## Outstanding

- Employee CSV bulk import UI/API was not found in the repository and remains a new scope item.
- Replacements, invitations, and handover workflows need real-role end-to-end manual verification with configured credentials.
- Real SMTP delivery requires `APP_PUBLIC_BASE_URL` and Spring Mail environment configuration.
- The final application is ready for manual end-to-end testing after those external credentials and employee-import scope are supplied.

## Reconciliation verification

- Recurring holiday policy unit tests passed.
- Employee CSV preview/confirm implementation compiled and is covered by frontend contract tests.
- Holiday CSV preview/commit implementation compiles; large-file and duplicate behavior is validated in code.
- Mail transport configuration was tested for configuration and health isolation; actual Mailtrap inbox delivery remains pending credentials.
- Frontend preview server returned HTTP 200 at `http://localhost:3000/?mock=1`.
