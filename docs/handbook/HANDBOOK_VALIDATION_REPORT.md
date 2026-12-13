# Holiday Support Roster Master Technical Handbook — Validation Report (Edition 2.1)

**Date:** 2026-12-14  
**Baseline Branch / HEAD:** `main` @ `26eb24a240360392f7e139d98304669def22e671`  
**Primary Deliverable:** `docs/handbook/HOLIDAY_SUPPORT_ROSTER_COMPLETE_TECHNICAL_HANDBOOK.docx` (`4.2M`)

---

## 1. DOCX Structural, XML & Integrity Checks (`PASS`)

| Check | Result |
|---|---|
| `python-docx` opens document cleanly | **PASS** |
| ZIP integrity (`zipfile.ZipFile.testzip()`) | **PASS** (`None`) |
| Header & Footer deduplication | **PASS** (`word/header1.xml` and `word/footer1.xml` each contain **1** single header/footer block; Sections 1–2 inherit via `is_linked_to_previous=True`) |
| Top-level `Heading 1` / `Heading 2` / `Heading 3` | **16** / **18** / **4** |
| Formatted tables | **22** |
| Embedded images (`inline_shapes` / `word/media/`) | **26 / 26** (`12` custom diagrams + `14` verified screenshots) |
| Dynamic TOC & Contents Overview | Structured Table `0.1` + Word `TOC \o "1-3" \h \z \u` (`w:updateFields w:val="true"`) |
| `git diff --check` & repository safety | **PASS** (`0` issues; zero code, test, config, migration, or screenshot modifications) |

---

## 2. Content & Inventory Reconciliation (`PASS`)

- **Database Inventory:** Reconciled to **`47`** physical tables (`14 + 3 + 11 + 9 + 10 = 47`, fixing the Group D/E `10/9` swap).
- **Entity Mapping (Appendix D):** All **`26`** JPA `@Entity` classes + **`21`** non-JPA tables mapped individually.
- **API Catalogue (Appendix C):** Complete `/api/v2/**` and `/api/v1/**` endpoint table preserving `OrganizationController` omitted-`Link` exceptions.
- **Test Inventory (Chapter 12):** Reconciled **`26`** backend test classes / **`117`** methods (**`97`** executed and passed, **`0`** failures, **`0`** errors, **`20`** skipped in `MySqlPersistenceIntegrationTest` due to Docker unavailable) + **`28/28`** frontend unit tests.

---

## 3. PDF Rendering & Visual Inspection Limitation

- `libreoffice` / `soffice`, `pdftoppm`, Microsoft Word, and Apple Pages are **not installed** on this macOS host (`which libreoffice soffice pandoc pdftoppm gs` all returned not found).
- Consequently, **DOCX-to-PDF conversion and page-by-page raster inspection could not be performed locally**, and rendered page count cannot be reported as observed.
- All `12` custom diagrams were individually rendered at `2x` scale via Playwright Chromium and visually inspected via `read_file`, and the DOCX XML/headers/footers/media/ZIP structure were verified programmatically.
