---
name: toeic-dev-run
description: Start, restart, stop or health-check this TOEIC app's local dev environment (PostgreSQL, Spring Boot backend, Vite frontend). Use whenever the user asks to run/chạy/khởi động/restart the app or backend, after changing backend code or application-local.properties (password, API keys), when a page shows "Đang tải…" forever or API errors, when a port is "already in use", or before any task that needs the app up (imports, smoke tests, screenshots).
---

# Run the dev environment

This machine has quirks that cost time when forgotten: two PostgreSQL installs, ports taken by the user's other
projects, secrets baked into the jar, and a sandbox that blocks opening server ports. Follow this order.

| Piece | Where | Port |
|---|---|---|
| PostgreSQL **19** (Windows service `postgresql-x64-19`) | db `portfolio`, schema **`toeic`**, user `postgres` | **5433** |
| Backend (Spring Boot) | `backend/` | **8081** |
| Frontend (Vite) | `frontend/` | **5174** (proxies `/api` → 8081) |

The `portfolio` database is shared with the user's Portfolio app: its tables are in
`public`; ours are in `toeic`. Never write to `public` there. `toeic_practice` is an old backup copy. Port **5432**
is a separate PostgreSQL 17 install and **8080 / 5173** belong to the user's other apps
(`PortfolioApplication`, another Node server). Never stop those processes — they are not ours.

## Start / restart

1. **Database**: `sc.exe query postgresql-x64-19` should be RUNNING. The connection settings live in
   `backend/src/main/resources/application-local.properties` (git-ignored; also holds the Gemini key and admin login).
   Don't print that file's secrets.
2. **Backend**: stop the previous run first (TaskStop its background task, or find the PID listening on 8081 with
   `netstat -ano | grep ':8081 .*LISTEN'`). Then either
   - `./mvnw spring-boot:run` (reads config from `src/main/resources`, so config edits apply on restart), or
   - `./mvnw -q -DskipTests package && java -jar target/backend-0.0.1-SNAPSHOT.jar` — the jar **embeds**
     `application-local.properties` at build time, so rebuild after changing passwords or keys.

   Run it in the background and wait for `Started BackendApplication` (or `Application run failed`) in its log with an
   until-loop; `schema.sql` creates missing tables at startup. `mvn clean` fails while the jar is running — stop it first.
3. **Frontend**: `npm run dev` in `frontend/` (background). Port 5174 is pinned with `strictPort`.

Starting servers needs the sandbox disabled (binding a port fails with "Permission denied" inside it); the same
applies to curl calls against localhost from some shells.

## Health check

```bash
curl -s -o /dev/null -w "frontend %{http_code}\n" localhost:5174/
curl -s localhost:5174/api/auth/me      # {"authenticated":false,...} → backend reachable through the proxy
curl -s localhost:5174/api/books        # public; lists books
```

Library endpoints answer 401 without the admin session — that is expected, not an outage. A 503 on
`/api/auth/login` means `app.admin.password` is not configured.

## Common failures

- `Port 8081 was already in use` → an earlier backend is still running; stop it (it's ours) and retry.
- `password authentication failed` → wrong port/instance (5432 vs 5433) or password in `application-local.properties`.
- Hibernate `validate` errors at startup → a schema change missing from `schema.sql`; add an idempotent `ALTER TABLE ... IF NOT EXISTS` at its end.
- Two constructors in a Spring bean → mark the production one `@Autowired` ("No default constructor found").
- Headless browser screenshots: Edge/Chrome headless has a ~492px minimum viewport. For true phone widths, load the
  page in a 390px `<iframe>` from a temporary file in `frontend/public/` (same origin), and delete it afterwards.
