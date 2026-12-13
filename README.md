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

Login is always on. Set `APP_DEFAULT_PASSWORD` in `.env` (required; the app won't start without it).
On first start, sign in as `admin` (or `APP_USERNAME`) with it; you are then asked to choose your real
password, which is stored (hashed) in the database. After that the default no longer signs in.

Homebrew's `openjdk@25` is keg-only, so set `export JAVA_HOME=/opt/homebrew/opt/openjdk@25` (e.g. in `~/.zshrc`).

### Production (home server)

`docker compose up -d` (the default `compose.yaml`). See [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md): you
provide Postgres and a TLS reverse proxy; the app runs as one container with a single-user login.

## Tests

- Backend: `cd backend && ./gradlew test` (uses Testcontainers, so Docker must be running).
- Frontend: `cd frontend && npm test`.
