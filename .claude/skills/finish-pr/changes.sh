#!/usr/bin/env bash
# Says which checks this branch's changes need, for /finish-pr. Read-only.
#
#   .claude/skills/finish-pr/changes.sh [base]    base defaults to origin/main
#
# Looks at every file changed since the merge base with <base>, committed or not (untracked included),
# and prints one line per check, "<check> yes|no", then why: the files that picked it.
#   backend      scripts/check.sh backend                backend/ code, resources or build files
#   frontend     scripts/check.sh frontend               frontend/ code, config or dependencies
#   e2e          scripts/check.sh e2e                    user-facing flows (see E2E below)
#   screenshots  npm run screenshots -- --changed        frontend/ files the app is built from; --changed
#                                                        then picks the pages (or none)
#   emails       npm run screenshots:emails              how an email looks
#   shell        shellcheck <files>                      changed shell scripts
# Anything else (docs, .claude/, .github/) needs no check. Matching is by path only: when in doubt,
# a check is picked.

set -euo pipefail

ROOT="$(git -C "$(dirname "${BASH_SOURCE[0]}")" rev-parse --show-toplevel)"
cd "$ROOT"
BASE=${1:-origin/main}

if ! MERGE_BASE=$(git merge-base "$BASE" HEAD 2>/dev/null); then
  echo "changes.sh: can't find a merge base with $BASE (run git fetch?)" >&2
  exit 2
fi

FILES=$(
  {
    git diff --name-only "$MERGE_BASE" HEAD
    git diff --name-only HEAD
    git ls-files --others --exclude-standard
  } | sort -u
)

# Checks whose path rules are extended regular expressions over repo-relative paths.
BACKEND='^backend/.*\.(java|kts|kt|properties|ya?ml|sql|xml|json|html|txt)$|^backend/gradle'
FRONTEND='^frontend/.*\.(ts|tsx|js|jsx|mjs|cjs|css|json|html)$|^frontend/public/'
# Flows the Playwright tests walk through: the tests themselves, the image and stack they run, the app's
# pages, components and API client, and the backend's web layer, security and migrations.
E2E='^frontend/e2e/|^frontend/playwright\.config\.|^Dockerfile$|^compose\.e2e\.yaml$'
E2E+='|^frontend/src/(App\.tsx|main\.tsx|pages/|components/|api/|hooks/|lib/)'
E2E+='|^backend/src/main/java/.*(Controller|Security[A-Za-z]*|WebConfig[A-Za-z]*)\.java$'
E2E+='|^backend/src/main/resources/(db/migration/|application)'
SCREENSHOTS='^frontend/(src/|index\.html$|public/|scripts/screenshots)'
EMAILS='^backend/src/main/java/app/folio/email/([A-Za-z]*Renderer|EmailFormat|EmailWriter|[A-Za-z]*Quips)\.java$'
EMAILS+='|^backend/src/test/java/app/folio/email/EmailPreviews\.java$|^frontend/scripts/email-screenshots\.mjs$'
SHELL_FILES='\.sh$'

TEST_FILES='\.test\.tsx?$'

matches() { # pattern -> the changed files matching it (tests left out for e2e and screenshots)
  printf '%s\n' "$FILES" | grep -E "$1" || true
}

report() { # name files
  local name=$1 files=$2
  if [ -n "$files" ]; then
    printf '%-12s yes   %s\n' "$name" "$(printf '%s\n' "$files" | head -n 3 | paste -sd ',' - | sed 's/,/, /g')$(
      n=$(printf '%s\n' "$files" | wc -l | tr -d ' ')
      [ "$n" -gt 3 ] && echo " (+$((n - 3)) more)"
    )"
  else
    printf '%-12s no\n' "$name"
  fi
}

if [ -z "$FILES" ]; then
  echo "No changes since $BASE."
  exit 0
fi

echo "Changed since $BASE ($(printf '%s\n' "$FILES" | wc -l | tr -d ' ') files):"
printf '%s\n' "$FILES" | sed 's/^/  /'
echo
report backend "$(matches "$BACKEND")"
report frontend "$(matches "$FRONTEND")"
report e2e "$(matches "$E2E" | grep -vE "$TEST_FILES" || true)"
report screenshots "$(matches "$SCREENSHOTS" | grep -vE "$TEST_FILES" || true)"
report emails "$(matches "$EMAILS")"
report shell "$(matches "$SHELL_FILES")"
