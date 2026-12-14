# Folio

Personal share tracker: Spring Boot 4 (Java 25) + Postgres/Flyway backend in `backend/`, Vite +
React + TypeScript frontend in `frontend/`. See [README.md](README.md) for running, mock-data mode
and tests, and [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) for the home-server setup.

## Backend tests

- Integration tests extend `IntegrationTest`, which holds every `@MockitoBean`, so all of them share
  one Spring context (one ~5s start). Don't add `@MockitoBean`, `@TestPropertySource`,
  `@DirtiesContext` or another `@SpringBootTest` setup to a single test class: each one starts a
  second context. Add a new mock to `IntegrationTest` instead, and clean up rows in `@AfterEach`.
- Don't let tests wait on real time (rate limiters, retries, polling). Pass in a limiter, clock or
  delay the test can make instant, as `Trading212ClientTest` does.

## Worktrees, commits and PRs

Every piece of work happens in its own git worktree and branch, gets committed in stages, and ends
as a pull request against `main` for review.

### 1. Start in a new worktree

- Make one worktree per piece of work (a feature, a fix, a chore). Never do the work directly in
  the main checkout, and never reuse another task's worktree or branch.
- Start it with `scripts/new-worktree.sh <branch>` (from the main checkout or any worktree). It
  fetches, adds `.claude/worktrees/<topic>` from `origin/main`, copies `.env`, runs `npm install` in
  `frontend/` and gives the worktree its own backend and Vite ports (in `.env.ports`, printed at the
  end). Use `--from <branch>` when the work deliberately builds on an unmerged branch (say which one
  in the PR).
- Name branches `feature/<topic>`, `fix/<topic>` or `chore/<topic>` in kebab-case, e.g.
  `feature/trading212-sync`. The script refuses other names.
- Dev servers in different worktrees can run at the same time, each on its own ports. The main
  checkout keeps 8080 and 5173.

### 2. Commit in stages

- Commit each coherent step as you finish it, e.g. migration and entity, then service and tests,
  then UI. Don't save everything for one commit at the end.
- Each commit should build and its tests should pass where that's practical.
- Write messages like the existing history: a short, imperative, sentence-case subject with no
  prefix or trailing full stop (e.g. "Serve holdings from cached prices and refresh them in the
  background"). Add a body when the *why* isn't obvious.
- Stage specific files, not `git add -A`. Never commit `.env`, secrets, build output or
  `test-results/` / `playwright-report/`.

### 3. Finish with a PR

- Before opening the PR, run the checks that cover what changed. `scripts/check.sh backend|frontend|e2e|all`
  runs them quietly and ends with a one-line summary per step (see the README's Tests section):
  - backend: `cd backend && ./gradlew test` (needs Docker for Testcontainers)
    While working, run just the tests you're changing, e.g. `./gradlew test --tests '*FeedApiTest'`
    (about 5s, mostly the Spring context start), and the whole suite before the PR.
  - frontend: `cd frontend && npm run lint && npm test && npm run build`
  - UI flows: `cd frontend && npm run e2e` when user-facing flows changed
  - Look and layout: when a page looks different, run `cd frontend && npm run screenshots -- --changed`
    (it starts the mock app itself, shoots only the pages the branch touches, and rewrites only images
    whose pixels changed; narrow it further with `--only=phone|desktop` or `--pages=dashboard,status`).
    Commit the images it changed, and paste the generated `docs/design/screens/before-after.md` into the
    PR description.
  - Emails: when an email's rendering changes, run `cd frontend && npm run screenshots:emails` and
    commit the images it changed.
- Push the branch and open the PR with `gh pr create --base main`. The description should say
  what changed and why, how it was tested, and anything the reviewer should check (migrations,
  new env vars, follow-ups).
- Don't merge the PR yourself. It's for review. Push follow-up fixes from review to the same
  branch as new commits.
- Once the PR is merged, remove the worktree and its branch with `scripts/remove-worktree.sh <topic>`.
