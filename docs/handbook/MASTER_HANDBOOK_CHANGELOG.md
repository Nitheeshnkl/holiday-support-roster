# Master Technical Handbook Changelog

## Edition 2.1 — 2026-12-14
- **Header & Footer Fix:** Eliminated the 3x repeated header and footer blocks caused by appending to linked sections; `word/header1.xml` and `word/footer1.xml` now render one clean header and one `Page X of Y` footer across all 3 sections.
- **Table of Contents:** Added Table `0.1` Contents Overview alongside the Word dynamic `TOC` field (`w:updateFields w:val="true"`).
- **Database Reconciliation (Chapter 8):** Reconciled the 47-table MySQL inventory (`14 + 3 + 11 + 9 + 10 = 47`: 46 Flyway V1–V31 application tables + `flyway_schema_history`), fixing the previous Group D/E `10/9` swap.
- **Appendix D (Entity Mapping):** Added all `26` JPA `@Entity` mappings (`@Table`, key columns, `@Version`, repository, migrations) and explicitly accounted for all `21` non-JPA tables.
- **Appendix C (API Catalogue):** Replaced summary with complete multi-row endpoint catalogue across `/api/v2/**` and deprecated `/api/v1/**`, preserving `OrganizationController` omitted-`Link` exceptions.
- **Chapter 4 (Roster Engine):** Verified `[2, 1]` vs `[3, 0]` worked example against `compareLongLists()`, documented `best == null` early-limit behavior (`new Candidate[work.size()]`), `GenerationRun.Status.PARTIAL` persistence, and wall-clock `TIME_LIMIT_REACHED` determinism nuance.
- **Chapter 12 (Test Inventory):** Reconciled `26` backend test classes / `117` methods (`97` executed & passed, `20` skipped in `MySqlPersistenceIntegrationTest` due to Docker unavailable) + `28/28` frontend unit tests.
- **Chapter 11 & Appendices F, M:** Replaced all `SELECT *` queries in the 19 runbooks with explicit verified columns, removed any instruction to print `DEV_TEST_ACCOUNTS_PASSWORD`, expanded Appendix F (`27` env vars), and expanded Appendix M handover checklist.

## Edition 2.0 — 2026-12-14
- Upgraded to Master Technical Handbook with Roster Engine deep dive, 4 new engine diagrams (`fig09`–`fig12`), 12 traces, 19 runbooks, and Appendices A–M.

## Edition 1.0 — 2026-12-13
- Initial 17-chapter technical handover handbook (`3.6M`, `22` embedded images) against `main @ 26eb24a`.
