# Folio

Personal share tracker for the shares I own and the ones I'm watching: holdings and prices synced
from Trading 212, portfolio history and projections, dividends, and the news and filings (RNS,
Companies House, SEC) that move them, plus daily and periodic summary emails.

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/design/screens/dashboard-desktop-dark.png">
    <img alt="The Folio dashboard: holdings with prices and gains on the left, the news and filings feed on the right" src="docs/design/screens/dashboard-desktop-light.png">
  </picture>
</p>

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

### Worktrees

Each piece of work gets its own git worktree (see CLAUDE.md). Start one with:

```sh
scripts/new-worktree.sh feature/my-topic                 # from origin/main
scripts/new-worktree.sh fix/follow-up --from feature/x   # building on an unmerged branch
```

It checks the branch name (`feature/`, `fix/` or `chore/` plus kebab-case), fetches, adds
`.claude/worktrees/my-topic`, copies `.env` from the main checkout, runs `npm install` in `frontend/`,
and ends with the worktree's ports and the commands to start it. It runs from the main checkout or
any worktree.

Each worktree gets its own backend and Vite ports (8081 and 5174 upwards, skipping ones in use or taken by another worktree), saved
in its gitignored `.env.ports` as `BACKEND_PORT` and `FRONTEND_PORT`. The backend imports the file like
`.env`, and Vite uses it for its own port and for where it proxies `/api`, so several worktrees can
run side by side. Without the file (the main checkout) it's 8080 and 5173 as above. Environment
variables of the same name override the file. Docker Compose and the e2e stack don't use it.

When the PR is merged:

```sh
scripts/remove-worktree.sh my-topic     # or the branch name; --force if the PR isn't merged
```

That removes the worktree and deletes its local branch. It refuses if the PR isn't merged (checked
with `gh`), unless you pass `--force`, and always refuses if the worktree has uncommitted changes.

### Pull requests

Each worktree's work ends as a PR against `main`, described with `.github/pull_request_template.md`
(What, Why, Impact, Testing, then a checklist). In Claude Code, `/finish-pr` (`.claude/skills/finish-pr/`) does the whole
finish: it runs the checks that cover the changed files, takes screenshots when UI or email rendering
changed, pushes, and opens the PR with `gh pr create --base main`. It stops before pushing if a check
fails, and never merges. By hand, pick the checks the same way:

| Changed | Run |
| --- | --- |
| `backend/` code, resources or build files | `scripts/check.sh backend` |
| `frontend/` code, config or dependencies | `scripts/check.sh frontend` |
| User-facing flows (pages, the API they use, `frontend/e2e/`, `Dockerfile`, `compose.e2e.yaml`) | `scripts/check.sh e2e` |
| Pages or CSS | `npm run screenshots -- --changed` (see Screenshots) |
| How an email looks (`app/folio/email/`: the `*Renderer`s, `EmailFormat`, `EmailWriter`, the quips, `EmailPreviews`) | `npm run screenshots:emails` (see Emails locally) |
| Only docs, `.claude/`, `.github/` or scripts | none of the suites; `shellcheck` any shell script |

Commit the screenshots that changed and paste each `before-after.md` the runs wrote into the PR
description. PRs aren't merged by their author: review fixes go to the same branch as new commits.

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

To see every email without a backend, database or SMTP, render them from fixed sample data:

```sh
./gradlew renderEmails                # from backend/: build/emails/index.html links each email (HTML and text)
npm run screenshots:emails            # from frontend/: renders them, then updates docs/design/emails/*.png
```

The samples (`backend/src/test/java/app/folio/email/EmailPreviews.java`) cover each kind plus the states
that look different (stale, first snapshot, a round-up "so far" or since tracking began), and render
byte-identically every run. Like `npm run screenshots`, the script rewrites only images whose pixels
changed and writes `docs/design/emails/before-after.md` for the PR description.

### Metrics

The backend serves Prometheus metrics at `/actuator/prometheus`; locally, open it on the backend's
port in a browser you're signed in with. In production they're on their own port (see
[docs/DEPLOYMENT.md](docs/DEPLOYMENT.md#metrics)).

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
starting auth state, and `MOCK_NOW=2026-12-14T10:30:00Z` fixes the mock data's clock.

### Screenshots (design docs and PRs)

```sh
cd frontend && npm run screenshots                 # every page at 1440 px and 375 px, light and dark
cd frontend && npm run screenshots -- --changed    # only the pages this branch's changes touch
```

The script starts the mock app on a free port and stops it afterwards, so it needs no other terminal
(set `BASE_URL` to use one that's already running). The clock is fixed, in the mock data and the
browser, so the pictures don't change with the time they're taken. Each new screenshot is compared
with the PNG in `docs/design/screens/` pixel by pixel, and the file is rewritten only when it really
differs: git shows just the images that changed. It prints `unchanged`, `changed (N% of pixels)` or `new`
for each image, then the totals.

- `--changed` picks pages from the files changed since `origin/main`, committed or not: a page's own
  file and what it imports (`src/pages/StatusPage.tsx` -> status), or every page for the app shell,
  shared CSS (`src/styles/`, `src/index.css`), assets and mock data. It prints what it picked and why,
  and does nothing if no page is affected. The mapping is at the top of `frontend/scripts/screenshots.mjs`.
- `--pages=dashboard,status` and `--only=phone|desktop` narrow the run, also together with `--changed`.
  `--base=<branch>` compares with another branch than `origin/main`.
- When any images differ from `origin/main`, the run writes `docs/design/screens/before-after.md`
  (gitignored): a table with the before image from `main` and the after image from your branch. Commit
  and push the images, then paste it into the PR description.
- Every run also writes `docs/design/screens/index.html` (gitignored): a report to open in a browser with
  every screenshot grouped by page, filters for size and theme, and the images that differ from
  `origin/main` marked, each with an After/Before switch (the before copies go in `.before/` next to it).
  `npm run screenshots -- --report` rebuilds it without taking any screenshots.

### Production (home server)

`docker compose up -d` (the default `compose.yaml`). See [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md): you
provide Postgres and a TLS reverse proxy; the app runs as one container with a single-user login.

## Tests

`scripts/check.sh` runs the checks in one go, from any directory or worktree, and ends with one line
per step:

```
backend   ok    191 tests, 0 failed, 0 skipped (9s)
frontend  ok    112 tests, 0 failed, 0 skipped; lint and build clean (3s)
e2e       ok    28 passed (48s)
total     ok    3 steps passed (1m 0s)
```

- `scripts/check.sh` (or `all`): backend, frontend and e2e. It runs every step even after one fails, and
  exits non-zero if any did. The one exception: when the frontend build fails it skips e2e, whose
  Docker image runs the same build.
- `scripts/check.sh backend`: `./gradlew test`. Extra arguments go to Gradle, e.g.
  `scripts/check.sh backend --tests '*FeedApiTest'` or `backend --rerun`.
- `scripts/check.sh frontend`: `npm run lint`, `npm test` and `npm run build`, stopping at the first failure.
- `scripts/check.sh e2e`: `npm run e2e`.

Each step's output goes to a log (`backend/build/check-backend.log`, `frontend/build/check-*.log`).
When a step fails, the script prints only the useful part (failing tests, lint problems, type errors,
Playwright's failure list) and the log's path. It stops straight away, with the fix, if Docker isn't
running (backend, e2e) or `frontend/node_modules` is missing (frontend, e2e).

The individual commands:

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
