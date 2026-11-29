# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this repository is

A single-user TOEIC practice web app. Tests are imported from PDF books (question book + answer key): an LLM (Gemini free tier by default, Claude optional) reads the pages and stores structured questions, the user reviews and publishes each test, then practises on exams assembled by **mixing groups from different tests and books**. The user writes in Vietnamese; the UI and user-facing error messages are in Vietnamese.

- `backend/` — Spring Boot 4.2, Java 21, Maven wrapper, PostgreSQL + Flyway, Google Gen AI SDK (Gemini), Anthropic Java SDK, PDFBox.
- `frontend/` — React 19 + Vite + TypeScript, react-router, react-markdown, Tailwind CSS v4 (via `@tailwindcss/vite`, no config file). Shared look (`.card`, `.btn`, `.btn-primary`, `.field`, `.label`, `.badge-*`, `.flag-pill`, Markdown `.passage`) is defined once with `@apply` in `src/index.css`; layout/responsive styling is utility classes in components, joined with `cn()` from `src/cn.ts`. Dark mode follows the OS. Mobile-first: responsive grids start from `grid-cols-1`; the exam page uses a sticky side panel on `lg` and a fixed bottom bar below it.
- `scripts/import-hackers3.sh` — imports Hackers 3 through the API with the known page ranges.
- CI/CD: `.github/workflows/ci.yml` (backend tests, frontend lint+build, Docker build) gates deploys; `render.yaml` (Render Blueprint, free plan, Singapore) deploys `main` only when checks pass (`autoDeployTrigger: checksPass`). `Dockerfile` bundles the Vite build into Spring Boot's `static/` (served with `web/SpaController` fallback for client routes); `docker/entrypoint.sh` converts Render's `DATABASE_URL` to JDBC. Render's disk is ephemeral and RAM 512 MB, so books are imported locally and copied with `scripts/sync-db-to-render.sh` (replaces all app data on Render in one transaction; schema versions must match; needs the External URL). On Render the app has no database of its own: it shares the Portfolio app's Postgres (`DATABASE_URL` set by hand) with its tables in schema `toeic` (`DB_SCHEMA=toeic`); `public` there belongs to Portfolio. Pushing to `main` deploys — CI must stay green; `.sh`/`mvnw` must keep LF endings and the exec bit (`.gitattributes`, `git update-index --chmod=+x`).
- `docs/ARCHITECTURE.md` — human-facing architecture (Vietnamese, Mermaid diagrams); `README.md` — setup and usage. Keep both in sync when the architecture, config or setup changes.
- `.claude/skills/` — project skills: `toeic-import-book` (import a book, retry failed imports, verify with `scripts/check_import.py`), `toeic-dev-run` (start/restart DB, backend, frontend; ports and machine quirks), `toeic-ship` (verify, secret/book checks, commit format, push). Use them for those tasks.
- `hacker toeic/`, `YBM Vol 2 - 700+/` — source books (copyrighted, git-ignored). Never publish this content.
- `storage/` (git-ignored) — uploaded files and cached page PNGs, created by the backend.

## Commands

```bash
# Backend (from backend/). Uses the local PostgreSQL 19 service (postgresql-x64-19, port 5433;
# PostgreSQL 17 on 5432 is a different install), database `portfolio` shared with the user's Portfolio app:
# all TOEIC tables and their Flyway history live in schema `toeic` (app.db.schema=toeic + ?currentSchema=toeic
# in application-local.properties). Never touch the `public` schema there - it belongs to the Portfolio app.
# The old database `toeic_practice` is kept only as a backup.
./mvnw spring-boot:run      # :8081, reads secrets from application-local.properties
./mvnw test                                                         # unit tests (no DB needed)
./mvnw test -Dtest=ExamGeneratorTest#fullReadingHasStandardShapeAndMixesTests

# Frontend (from frontend/)
npm run dev      # :5174, proxies /api to :8081
npm run build    # tsc + vite build
npm run lint     # oxlint
```

Config is in `backend/src/main/resources/application.properties` (env vars `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `DB_SCHEMA`, `LLM_PROVIDER` = `gemini`|`claude`, `GEMINI_API_KEY`, `GEMINI_MODEL`, `ANTHROPIC_API_KEY`, `CLAUDE_MODEL`, `APP_STORAGE_DIR`). Secrets go in the git-ignored `application-local.properties` next to it, imported via `spring.config.import`. Schema changes go in a new `db/migration/V<n>__*.sql`; Hibernate runs with `ddl-auto=validate`.

## Architecture

**Data model** (`domain/`): `Book` → `TestSet` (one test, page ranges into a `SourceFile`) → `QuestionGroup` → `Question`. Entities use plain ID columns, not JPA associations. A **QuestionGroup is the unit of shuffling**: a Part 5 question is a `SINGLE` group; Part 6/7 passages are `PASSAGE`/`DOUBLE`/`TRIPLE` groups whose questions can never be separated. `Exam` + `ExamQuestion` snapshot the chosen questions with renumbered `display_number`s, so an exam never changes after creation.

**Import pipeline** (`importing/`): `ImportService.createJobs` stores page ranges and queues one `ImportJob` per test on a single-thread executor (serial, to respect rate limits). `run` cuts the test's pages into a small PDF (`PdfService.extractPages`), then `TestExtractor` makes one LLM call per part (5, 6, 7) with the same system prompt + PDF (kept identical so providers can reuse their prompt cache), plus one call on the answer-key pages (PDF range or an image file). Each finished part is saved to `import_job.checkpoint` (JSON) and a retried job inherits it, so only missing parts are re-extracted. Results land as `DRAFT`; `LibraryService.warnings` flags non-standard counts (30/16/54), missing answers/options. Only `PUBLISHED` tests feed exams; publish is blocked while answers are missing. Tests already used in an exam cannot be re-imported (FK from `exam_question`).

**LLM calls** go through `llm/LlmClient` (`extract` → JSON parsed into the records in `importing/ExtractionModels`; `ask` → Markdown, used for on-demand Vietnamese explanations cached in `question.explanation`). The bean is chosen by `app.llm.provider` via `@ConditionalOnProperty`: `gemini/GeminiLlmClient` (default; JSON schema built by `llm/JsonSchemas` from the records, thinking level LOW for extraction; `app.gemini.model` is a comma-separated list because the free tier allows ~20 requests/day **per model** — a model hitting its daily quota is skipped until midnight Pacific (aliases share quota: gemini-3.5-flash is served by 3.6, so it is not listed); per-minute 429 and 503 are retried with backoff; fails clearly on `RECITATION`) or `claude/ClaudeLlmClient` (structured outputs over a streamed response, prompt caching, server-side refusal fallback). Storage conventions the extraction prompt enforces and the frontend relies on: passages are Markdown, Part 6 blanks are `[[131]]` (rewritten to display numbers in `ExamService.view`, rendered by `components/Passage.tsx`), multiple texts are separated by a `---` line, `source_pages` are absolute page numbers in the question file.

**Login** (`auth/`): two accounts from config (set in `application-local.properties`, on Render as env vars): the admin (`app.admin.*`, role `ADMIN`) and a shared practice account (`app.learner.*`, default user `hocvien`, role `LEARNER`). The books are copyrighted, so nothing is anonymous except login. `AuthService` issues random in-memory session tokens (7 days; a backend restart logs out; 5 wrong passwords lock logins for 1 min) sent as the HttpOnly cookie `toeic_admin` (path `/api`, SameSite=Lax). `AuthInterceptor` guards `/api/**` **deny-by-default**: `ApiAccess.required` returns `null` only for `/api/auth/*`, `LEARNER` for practice (exams, reports, explanations, `GET /books`, page images) and `ADMIN` for everything else — any new library endpoint is admin-only automatically; extend `ApiAccessTest` when changing the rules. No session → 401 with `authRequired: true`; learner on an admin call → 403. The frontend (`auth.tsx`, `components/RequireLogin.tsx`, `admin` prop for `/library`) shows the login form in place of every page and hides the library link from the learner.

**Hand-made sections & reports** (`LibraryService`): the review page can add a section (`POST /tests/{id}/groups`; Part 5 = one question, Part 6/7 need a passage; numbers continue after the test's highest) or a question to a group, and delete them — refused once a question appears in an exam, to keep history. While practising, the learner flags a question (`question_report`: required reason + a suggested correction of stem/options/answer/passage). Open reports are counted per part (`TestDetail.openReportsPerPart`) and per test (`TestSummary.openReports`); the review page highlights them, can copy a suggestion into the edit form, and marks reports RESOLVED. `ExamGroup.rawPassage` is the stored passage (original `[[n]]` numbers) so a suggested passage can be applied as-is.

**Exam generation** (`exam/ExamGenerator`, pure and unit-tested): full Reading = 30 Part 5 + 4 Part 6 groups + Part 7 single passages following the group-size layout of a randomly chosen real test (so sizes still sum to 29) + 2 double + 3 triple. Part practice takes whole groups until the requested count is reached. Groups never used in an earlier exam are preferred.

## Source material notes

- Hackers 3 Reading: text layer is clean. Test n = pages `2+29(n-1)`..`29+29(n-1)`; each test's answer grid is on key PDF page 2, 10, 19, 27, 35, 43, 52, 60, 69, 77.
- Hackers 2 Reading: OCR text layer is noisy; answer keys are one PNG per test (`KEY RC HACKER 2/TEST N.png`).
- YBM LC/RC 1000 Vol. 2: fully scanned (no text layer). LC book contains scripts + Korean explanations after the tests; RC answer keys are the last pages. Listening (audio per test, needs per-question clipping) is not implemented yet.
- Explanations in the books are Korean; the app generates Vietnamese ones instead.
