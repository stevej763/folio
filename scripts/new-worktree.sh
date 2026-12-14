#!/usr/bin/env bash
# Starts a piece of work in its own worktree, ready to run.
#
#   scripts/new-worktree.sh <branch> [--from <base>]
#
# <branch> is feature/<topic>, fix/<topic> or chore/<topic>, in kebab-case. The worktree goes in
# .claude/worktrees/<topic>, on a new branch from origin/main (after a fetch), or from <base> for work
# that builds on an unmerged branch. It copies .env from the main checkout, runs npm install in
# frontend/, and picks a backend and a Vite port that no other worktree uses, saved in .env.ports
# (gitignored; the backend and Vite read it). Works from the main checkout or any worktree.

set -euo pipefail

usage() {
  sed -n '2,10p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
}

fail() {
  echo "new-worktree: $*" >&2
  exit 1
}

warn() { echo "warning: $*" >&2; }

BRANCH=
FROM=
while [ $# -gt 0 ]; do
  case "$1" in
    -h | --help)
      usage
      exit 0
      ;;
    --from)
      [ $# -ge 2 ] || fail "--from needs a branch"
      FROM=$2
      shift 2
      ;;
    -*) fail "unknown option $1 (see --help)" ;;
    *)
      [ -z "$BRANCH" ] || fail "one branch at a time (see --help)"
      BRANCH=$1
      shift
      ;;
  esac
done
[ -n "$BRANCH" ] || {
  usage >&2
  exit 1
}

if ! [[ "$BRANCH" =~ ^(feature|fix|chore)/[a-z0-9]+(-[a-z0-9]+)*$ ]]; then
  fail "'$BRANCH' isn't feature/<topic>, fix/<topic> or chore/<topic> in kebab-case, e.g. feature/trading212-sync"
fi
NAME=${BRANCH#*/}

# Paths come from the main checkout, wherever this is run from: the common git dir is <main>/.git.
COMMON_DIR=$(git rev-parse --path-format=absolute --git-common-dir 2>/dev/null) || fail "not inside the repository"
MAIN=$(dirname "$COMMON_DIR")
WORKTREES="$MAIN/.claude/worktrees"
WORKTREE="$WORKTREES/$NAME"
git() { command git -C "$MAIN" "$@"; }

[ ! -e "$WORKTREE" ] || fail "$WORKTREE already exists"
if git show-ref --verify --quiet "refs/heads/$BRANCH"; then
  fail "branch $BRANCH already exists"
fi

echo "Fetching origin..."
git fetch --quiet origin
if git show-ref --verify --quiet "refs/remotes/origin/$BRANCH"; then
  fail "branch $BRANCH already exists on origin"
fi

if [ -z "$FROM" ]; then
  BASE=origin/main
elif git show-ref --verify --quiet "refs/remotes/origin/${FROM#origin/}"; then
  BASE=origin/${FROM#origin/}
elif git show-ref --verify --quiet "refs/heads/$FROM"; then
  BASE=$FROM
else
  fail "no branch $FROM, locally or on origin"
fi

# --no-track: the branch's upstream should be origin/<branch> once it's pushed, not its base.
git worktree add --quiet --no-track -b "$BRANCH" "$WORKTREE" "$BASE"

if [ -f "$MAIN/.env" ]; then
  cp "$MAIN/.env" "$WORKTREE/.env"
  ENV_NOTE="copied from the main checkout"
else
  warn "no .env in $MAIN, so none was copied; the backend won't start without one (see .env.example)"
  ENV_NOTE="missing"
fi

# Ports: the first ones up from 8081 and 5174 that no other worktree's .env.ports claims and nothing is
# listening on. 8080 and 5173 belong to the main checkout; 8093 is the e2e stack's.
taken=" 8080 5173 8093 "
for file in "$WORKTREES"/*/.env.ports; do
  [ -f "$file" ] || continue
  while IFS='=' read -r key value; do
    case "$key" in BACKEND_PORT | FRONTEND_PORT) taken+="$value " ;; esac
  done <"$file"
done

in_use() {
  if command -v lsof >/dev/null; then
    lsof -nP -iTCP:"$1" -sTCP:LISTEN >/dev/null 2>&1
  else
    (exec 3<>"/dev/tcp/127.0.0.1/$1") 2>/dev/null
  fi
}

free_port() { # first port from $1 that's neither taken nor in use
  local port=$1
  while [[ "$taken" == *" $port "* ]] || in_use "$port"; do
    port=$((port + 1))
  done
  taken+="$port "
  echo "$port"
}

BACKEND_PORT=$(free_port 8081)
FRONTEND_PORT=$(free_port 5174)
cat >"$WORKTREE/.env.ports" <<EOF
# Written by scripts/new-worktree.sh: this worktree's dev server ports (read by the backend and Vite).
BACKEND_PORT=$BACKEND_PORT
FRONTEND_PORT=$FRONTEND_PORT
EOF

echo "Installing frontend dependencies..."
if command -v npm >/dev/null; then
  (cd "$WORKTREE/frontend" && npm install --silent --no-audit --no-fund) || warn "npm install failed; run it again in $WORKTREE/frontend"
else
  warn "npm isn't installed, so frontend/node_modules is missing"
fi

cat <<EOF

Worktree ready
  path      $WORKTREE
  branch    $BRANCH
  base      $BASE ($(git rev-parse --short "$BASE"))
  .env      $ENV_NOTE
  backend   http://localhost:$BACKEND_PORT
  frontend  http://localhost:$FRONTEND_PORT  (proxies /api to the backend above)

Start it with
  cd $WORKTREE/backend && ./gradlew bootRun
  cd $WORKTREE/frontend && npm run dev
EOF
