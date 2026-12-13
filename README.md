# News Tracker

Personal dashboard for news on companies I own or am watching.

- `backend/`: Spring Boot 4 (Java 25), Postgres, Flyway
- `frontend/`: Vite + React + TypeScript
- `compose.yaml`: local Postgres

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

Homebrew's `openjdk@25` is keg-only, so set `export JAVA_HOME=/opt/homebrew/opt/openjdk@25` (e.g. in `~/.zshrc`).

### Production

Only the app runs here; you provide the database. Set these in `.env` or the environment:

```sh
DB_URL=jdbc:postgresql://<host>:5432/<db>?sslmode=require
DB_USER=...
DB_PASSWORD=...
```

```sh
docker compose -f compose.prod.yaml up -d --build
```

Flyway applies database migrations on startup.

## Tests

`cd backend && ./gradlew test` (uses Testcontainers, so Docker must be running).
