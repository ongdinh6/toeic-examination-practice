---
name: toeic-ship
description: Verify, commit and push changes in this TOEIC repository the way the project expects. Use whenever the user says commit, push, "commit và push lên GitHub", "đẩy code lên", ship, merge prep, open a PR, or put work on a feature branch — and before any commit you make here, even a small one, because it checks tests, the build and that no secrets or copyrighted books get committed.
---

# Ship changes

The repo is public-facing on GitHub (`origin` = github.com/ongdinh6/toeic-examination-practice). Two things must never
reach it: secrets (`application-local.properties` holds the DB password, Gemini key and admin password) and the
copyrighted source books / audio. Everything else is about leaving `main` green.

## 1. Know where you are

```bash
git branch --show-current && git status --short && git fetch -q origin && git status -sb | head -1
```

- Work happens on `main` unless the user asks for a feature branch (`feature/<short-topic>`). Pull/rebase first if
  `main` is behind `origin/main`.
- Read the diff summary. If it contains changes you didn't make (the user edits files too), include them only if they
  belong to the work being shipped; otherwise ask.

## 2. Verify before committing

Run what the change touches — normally both:

```bash
(cd backend && ./mvnw -q test)            # stop a running backend first if you also need `clean`
(cd frontend && npm run build && npm run lint)
```

Report failures instead of committing. `PdfServiceTest` skips itself when the books aren't present; that's fine.

Changes that need a matching edit elsewhere, or they break only in production:

- **New top-level frontend route** (`frontend/src/main.tsx`): add it to `web/SpaController` and to the cases in
  `SpaCacheFilterTest`. Without it, reloading that page on Render gives a 404.
- **New API endpoint**: check its role in `auth/ApiAccess`. Unlisted endpoints default to admin-only. Extend
  `ApiAccessTest` to cover it.
- **New table**: add a Flyway migration, and add the table to `TABLES` in `scripts/sync-db-to-render.sh` in FK order.
  Otherwise the sync fails or leaves stale rows.
- **Avatar keys**: `auth/Avatars` and `frontend/src/avatars.ts` must list the same keys.
- **Config or architecture change**: update `docs/ARCHITECTURE.md`, `README.md` and `CLAUDE.md` in the same commit.

## 3. Safety checks

- `git check-ignore -q backend/src/main/resources/application-local.properties` must succeed.
- No staged books or media: `git diff --cached --name-only | grep -iE '\.(pdf|mp3|png|jpg)$|storage/|application-local'`
  must print nothing.
- No secret-looking strings in staged content (Gemini keys start with `AQ.` / `AIza`, Anthropic keys with `sk-ant-`).
  `application.properties` may only reference env vars like `${ADMIN_PASSWORD:}`.

## 4. Commit

Stage files by path. Use `git add -A` only when every changed and untracked file belongs to this work. The user
sometimes keeps files out of a branch (e.g. `scripts/import-hackers2.sh` stays untracked until the Hackers 2 work
ships). Afterwards, check that `git status --short` shows only those files. Message format used in this repo:

```
<Imperative summary, ≤ 60 chars>

<Why/what in 1–3 short paragraphs or "- " bullets, in English, wrapped ~72 cols.>

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Pass the message with a quoted heredoc (`git commit -F - <<'MSG' … MSG`) so Vietnamese text and symbols survive.
"LF will be replaced by CRLF" warnings are harmless on this Windows checkout.

## 5. Push

`git push origin <branch>` (add `-u` for a new branch). Pushing is outward-facing: do it when the user asked for it
in this request. For a feature branch, offer a PR into `main`; `gh` may not be logged in — then give the user the
compare URL (`https://github.com/ongdinh6/toeic-examination-practice/compare/main...<branch>?expand=1`) and a ready
PR description.

**Pushing `main` deploys.** GitHub Actions (`.github/workflows/ci.yml`) runs on every push, and Render deploys a
`main` commit once its checks pass. After pushing `main`, tell the user CI is running and where to see it
(`https://github.com/ongdinh6/toeic-examination-practice/actions`); if you changed the database schema, remind them
that a new Flyway migration runs on Render at deploy and that `scripts/sync-db-to-render.sh` refuses to sync until
both sides are on the same version. New shell scripts need the exec bit (`git update-index --chmod=+x <file>`).

After a deploy, check that the live site (https://toeic-examination-practice.onrender.com) serves the new bundle.
The commands are in `toeic-dev-run` under "Production". A merged PR also deploys: say so in the PR hand-over.

Finish by reporting the commit hash(es), what was verified, and anything left uncommitted.
