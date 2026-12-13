# News Tracker

Personal dashboard for news on companies I own or am watching.

- `backend/`: Spring Boot 4 (Java 25), Postgres, Flyway
- `frontend/`: Vite + React + TypeScript
- `compose.dev.yaml`: local Postgres + app; `compose.prod.yaml`: app only (see docs/DEPLOYMENT.md)

## Running

Prerequisites: JDK 25, Node, Docker. Copy `.env.example` to `.env` and fill in the API keys.

### Full stack in Docker (dev)

```sh
docker compose -f compose.dev.yaml up --build    # Postgres + app on http://localhost:8080 (no login)
```

### Hot-reload development

```sh
docker compose -f compose.dev.yaml up -d postgres   # database only
cd backend && ./gradlew bootRun                     # API on :8080
cd frontend && npm install && npm run dev           # UI on http://localhost:5173 (proxies /api)
```

`./gradlew bootRun` reads `../.env`. Login is on by default: set `APP_AUTH_ENABLED=false` there for local
development, or set `APP_USERNAME`/`APP_PASSWORD_HASH`.

Homebrew's `openjdk@25` is keg-only, so set `export JAVA_HOME=/opt/homebrew/opt/openjdk@25` (e.g. in `~/.zshrc`).

### Production (home server)

See [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md): you provide Postgres and a TLS reverse proxy; the app
runs as one container with a single-user login.

## Tests

- Backend: `cd backend && ./gradlew test` (uses Testcontainers, so Docker must be running).
- Frontend: `cd frontend && npm test`.
