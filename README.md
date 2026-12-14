# Folio

Personal dashboard for news on companies I own or am watching.

- `backend/`: Spring Boot 4 (Java 25), Postgres, Flyway
- `frontend/`: Vite + React + TypeScript
- `compose.yaml` (default): production, app only (see docs/DEPLOYMENT.md); `compose.dev.yaml`: local Postgres + app

## Running

Prerequisites: JDK 25, Node, Docker. Copy `.env.example` to `.env` and fill in the API keys.

### Full stack in Docker (dev)

```sh
docker compose -f compose.dev.yaml up --build    # Postgres + app on http://localhost:8080
```

The development Compose project now uses a new project/volume name. If you have data in the old
`newstracker-dev_pgdata` volume, it remains on disk; the Folio stack starts with a fresh database.

### Hot-reload development

```sh
docker compose -f compose.dev.yaml up -d postgres   # database only
cd backend && ./gradlew bootRun                     # API on :8080
cd frontend && npm install && npm run dev           # UI on http://localhost:5173 (proxies /api)
```

Login is always on. Set `APP_USERNAME` and `APP_DEFAULT_PASSWORD` in `.env` (both required, any
values; the app won't start without them). Sign in with them the first time and you're taken to set
your permanent password, which is stored (hashed) in the database. After that the default password
no longer signs in.

Homebrew's `openjdk@25` is keg-only, so set `export JAVA_HOME=/opt/homebrew/opt/openjdk@25` (e.g. in `~/.zshrc`).

### Emails locally

`compose.dev.yaml` includes Mailpit, which catches outgoing mail:

```sh
docker compose -f compose.dev.yaml up -d postgres mailpit
SMTP_HOST=localhost SMTP_PORT=1025 SMTP_AUTH=false SMTP_STARTTLS=false MAIL_FROM=folio@localhost \
  ./gradlew bootRun                                 # from backend/
```

Set a recipient on the Account page, pick an email (the daily update or a round-up) and click *Send
test email*, or *Preview* to see it without sending. The message appears at http://localhost:8025. It needs at least one portfolio snapshot (taken nightly, or on start-up before
08:00). See docs/DEPLOYMENT.md for real SMTP.

### Mock-data mode (frontend only, for design work)

```sh
cd frontend && npm run dev:mock     # UI on http://localhost:5173 with fake data; no backend needed
```

Every `/api` call, including the live stream, is answered by in-memory mock data in `frontend/src/mocks/`
(typed with `src/api/types.ts`). It is a Vite dev-server plugin, so it is never part of `npm run dev`,
the production build, the e2e image or the Vitest tests. A new item arrives on the live ticker every
10–20 seconds. Changes (watchlist edits, kept articles, blocked publishers) last until the server restarts.

Pick a scenario by opening any page with a query string. `?mock=` is remembered per browser (in a cookie);
`?auth=` restarts the mock data in that state:

| Query | Effect |
| --- | --- |
| `?auth=signed-in` (default) | Signed in as `steve` (password `mock-password`) |
| `?auth=signed-out` | The login page. Five wrong passwords trigger "Too many failed attempts" |
| `?auth=first-run` | The "Choose your password" screen (default password `default-password`) |
| `?mock=empty` | No watchlist, holdings, news or market data |
| `?mock=partial` | One holding has no price, so the totals are partial; the last daily email and weekly round-up failed |
| `?mock=error` | Data requests fail with a 500, and the live stream is down |
| `?mock=down` | Every request fails, as if the server can't be reached |
| `?mock=slow` | Every response is delayed by 1.5 s, to see the loading states |
| `?mock=offline` | Only the live stream is down (the ticker's disconnected state) |
| `?mock=reset` | Back to normal data, signed in |

Combine flags with commas, e.g. `?mock=empty,slow`. `MOCK_AUTH=signed-out npm run dev:mock` sets the
starting auth state.

### Production (home server)

`docker compose up -d` (the default `compose.yaml`). See [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md): you
provide Postgres and a TLS reverse proxy; the app runs as one container with a single-user login.

## Tests

- Backend: `cd backend && ./gradlew test` (uses Testcontainers, so Docker must be running). It prints
  only failing tests and ends with a total such as `191 tests, 0 failed, 0 skipped (9s)`. The Gradle
  configuration and build caches are on (`backend/gradle.properties`), so a rerun with nothing
  changed is up to date. Use `./gradlew test --rerun` to force the tests to run again, and
  `./gradlew test --tests '*FeedApiTest'` (or `'*FeedApiTest.someMethod'`) to run one class or test.
  - Faster local reruns (optional): add `testcontainers.reuse.enable=true` to
    `~/.testcontainers.properties` once. The test Postgres container then stays running between runs,
    one per checkout or worktree, instead of starting fresh each time. Each run drops and re-creates
    the schema with Flyway first, so leftover rows or another branch's migrations don't leak in.
    Reuse is always off when `CI` is set, and the e2e stack doesn't use Testcontainers. To remove the
    kept containers: `docker rm -f $(docker ps -aq --filter label=app.folio.test-checkout)`.
- Frontend: `cd frontend && npm test`.
- Formatting (oxfmt, config in `frontend/.oxfmtrc.json`): `cd frontend && npm run format` rewrites files;
  `npm run lint` fails on unformatted ones. Claude Code formats frontend files it edits via a hook.
- Browser smoke tests (Playwright, real app in Docker): `cd frontend && npx playwright install chromium`
  once, then `npm run e2e`. This builds the production image, starts it with its own throwaway
  database on port 8093 (`compose.e2e.yaml`, no API keys), seeds known data, runs the first sign-in,
  dashboard, keep/block, status, watchlist and sign-out flows in Chromium, and tears everything
  down. `E2E_KEEP=1` leaves the stack running; `E2E_REUSE=1` reruns against it without rebuilding.
  Failures leave a screenshot and trace in `frontend/test-results/`.
