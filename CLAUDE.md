# Folio

Personal share tracker: Spring Boot 4 (Java 25) + Postgres/Flyway backend in `backend/`, Vite +
React + TypeScript frontend in `frontend/`. See [README.md](README.md) for running, mock-data mode,
tests, screenshots and the scripts below, and [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) for the
home-server setup.

## AI-generated content

Anything an AI wrote must be flagged wherever a user sees it. In the frontend, render it through
`components/AiText.tsx`; anywhere else (emails, for example) label it "AI generated" beside the text.

## Grafana dashboards

The latest version of each dashboard is a JSON file in `grafana/dashboards/` at the root of the main
checkout, not of a worktree (ignored files there are lost with the worktree). It's gitignored: never
commit one. When metrics change, update the dashboard there; if the user pastes a newer export, save
it over the old file first, as they may have edited it in Grafana.

## Backend tests

- Integration tests extend `IntegrationTest`, which holds every `@MockitoBean`, so all of them share
  one Spring context (one ~5s start). Don't add `@MockitoBean`, `@TestPropertySource`,
  `@DirtiesContext` or another `@SpringBootTest` setup to a single test class: each one starts a
  second context. Add a new mock to `IntegrationTest` instead, and clean up rows in `@AfterEach`.
- Don't let tests wait on real time (rate limiters, retries, polling). Pass in a limiter, clock or
  delay the test can make instant, as `Trading212ClientTest` does.
- While working, run just the tests you're changing: `scripts/check.sh backend --tests '*FeedApiTest'`
  (about 5s). Run the whole suite before the PR.

## Worktrees, commits and PRs

- One worktree and branch per piece of work: start it with `scripts/new-worktree.sh <branch>`. Never
  work in the main checkout or reuse another task's worktree. Branches are `feature/`, `fix/` or
  `chore/` plus a kebab-case topic. With `--from <branch>` (building on an unmerged branch), name
  that branch in the PR.
- Commit each coherent step as you finish it (e.g. migration and entity, then service and tests,
  then UI), and keep each commit building. Messages follow the history: a short, imperative,
  sentence-case subject with no prefix or full stop ("Serve holdings from cached prices and refresh
  them in the background"), plus a body when the *why* isn't obvious.
- Stage specific files, not `git add -A`. Never commit `.env`, secrets, build output,
  `test-results/` or `playwright-report/`.
- When the work is committed, finish with `/finish-pr`: it runs the `scripts/check.sh` steps that cover
  what changed, summarises the work and asks me before pushing and opening the PR against `main` from
  `.github/pull_request_template.md`. Don't push or open a PR without that yes.
- Screenshots are only for UI or CSS changes, and only of the pages touched:
  `npm run screenshots -- --changed`. Email screenshots (`npm run screenshots:emails`) only when an
  email's rendering changes. They're gitignored; commit an image to `docs/pr-images/<topic>/` only when
  the PR is clearer for showing it.
- Never merge a PR yourself. Push review fixes to the same branch as new commits. After the merge,
  `scripts/remove-worktree.sh <topic>`.
