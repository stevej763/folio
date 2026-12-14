---
name: finish-pr
description: Finish the current branch as a pull request against main. Runs only the checks that cover the changed files (scripts/check.sh), takes screenshots when pages or emails changed, pushes, and opens the PR with gh pr create from the template. Stops and reports if a check fails, and never merges. Use when the work on a branch is done and committed. "/finish-pr dry-run" does everything except commit, push and open the PR, and prints the description it would use.
---

# Finish the branch as a PR

Arguments: `dry-run` to stop before anything that commits, pushes or opens the PR. Anything else
the user passes is context for the PR description, such as a follow-up to list.

Never merge the PR, and never run `gh pr merge` or push to `main`. Never use `--no-verify` or
`--force`. If a step below fails, stop there: report what failed (the summary lines and the excerpt
check.sh printed) and don't go on to push or open the PR. Fixing it is a separate step the user
asks for.

## 1. Branch state

- On `main`, or in the main checkout (not under `.claude/worktrees/`): stop. Work belongs in a
  worktree (CLAUDE.md).
- `gh pr view --json url,state` shows an open PR for this branch: stop and give its URL. Push
  follow-up commits to that PR instead of opening another one.
- `git status --short` lists changes: stop and list them. Committing is part of the work, in
  stages, not part of finishing. In a dry run, note them and carry on.
- `git fetch origin main` so the comparison is with the current `main`.

## 2. Pick the checks

Run `.claude/skills/finish-pr/changes.sh`. It lists the files changed since `origin/main` and says
`yes` or `no` for each check, with the files that picked it. Then run only the `yes` ones:

| changes.sh | Run |
| --- | --- |
| `backend yes` | `scripts/check.sh backend` |
| `frontend yes` | `scripts/check.sh frontend` |
| `e2e yes` | `scripts/check.sh e2e` (several minutes; needs Docker) |
| `shell yes` | `shellcheck` on the files it lists that still exist |

Run the check.sh steps one at a time, in this order, and stop at the first failure. Docs, `.claude/`
and `.github/` changes need no check. If check.sh exits 2 (Docker not running, `node_modules`
missing), stop and pass on its message.

Keep every summary line check.sh prints (e.g. `backend  ok  191 tests, 0 failed, 0 skipped (9s)`)
for the Testing section.

## 3. Screenshots

Only when `changes.sh` said so:

- `screenshots yes`: `cd frontend && npm run screenshots -- --changed`. It picks the pages the
  changes touch, or prints that none are affected and does nothing.
- `emails yes`: `cd frontend && npm run screenshots:emails`.

Then `git status --short docs/design/`. If images changed, show the user which ones, and commit them
(staged by path) as "Update the screenshots of <pages>" or "Update the email screenshots". In a dry
run, list them instead of committing. A run that printed `changed` for an image the branch didn't
mean to change is a regression: stop and report it.

The tables to paste are `docs/design/screens/before-after.md` and `docs/design/emails/before-after.md`.
They are gitignored and may be left over from an earlier branch, so only use a table that a run
in this step wrote, or that lists images from `git diff --name-only origin/main...HEAD -- docs/design/`.

## 4. Write the description

Fill in `.github/pull_request_template.md`. Keep its headings and remove its HTML comments. Work from
the commits (`git log --reverse origin/main..HEAD`), the diff and this session:

- **What:** what changed, in a few sentences or a short list. If the branch was started with
  `--from`, name the branch it builds on.
- **Why:** the problem or goal behind it. Ask the user if it isn't clear from the commits or the
  session; don't guess.
- **Impact:** what it changes for the user, the stored data or the server, and what could break.
  For tooling-only changes, who or what it affects (e.g. "Claude Code sessions in this repo").
- **Testing:** the check.sh summary lines in a code block, the shellcheck result, and anything
  tried by hand in this session. Say which checks were skipped as not applicable, and why.
- **Check:** one line each, removing the ones that don't apply:
  - Migrations: new files under `backend/src/main/resources/db/migration/`, and what they do to
    existing data.
  - Env vars: new keys in `.env.example` or new `${...}` in `application.yaml`.
  - Screenshots: paste the before-after table(s) from step 3.
  - Follow-ups: things left out on purpose, or found along the way.

The title is a short sentence-case summary in the commit style, no prefix.

## 5. Push and open

In a dry run, stop here: print the title, the base (`main`) and the description, and say which
steps were run and which were skipped.

Otherwise:

```sh
git push -u origin HEAD
gh pr create --base main --title "<title>" --body-file <file>
```

Write the body to a file in the scratchpad (not the repo), and end it with the attribution line
for pull requests if the session has one. Report the PR URL. Don't merge it, and don't remove the
worktree: that's `scripts/remove-worktree.sh` after the PR is merged.
