# News Tracker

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

### Production (home server)

`docker compose up -d` (the default `compose.yaml`). See [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md): you
provide Postgres and a TLS reverse proxy; the app runs as one container with a single-user login.

## Tests

- Backend: `cd backend && ./gradlew test` (uses Testcontainers, so Docker must be running).
- Frontend: `cd frontend && npm test`.
- Browser smoke tests (Playwright, real app in Docker): `cd frontend && npx playwright install chromium`
  once, then `npm run e2e`. This builds the production image, starts it with its own throwaway
  database on port 8093 (`compose.e2e.yaml`, no API keys), seeds known data, runs the first sign-in,
  dashboard, keep/block, status, watchlist and sign-out flows in Chromium, and tears everything
  down. `E2E_KEEP=1` leaves the stack running; `E2E_REUSE=1` reruns against it without rebuilding.
  Failures leave a screenshot and trace in `frontend/test-results/`.
