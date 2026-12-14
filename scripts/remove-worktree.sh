#!/usr/bin/env bash
# Cleans up after a merged PR: removes the worktree and deletes its local branch.
#
#   scripts/remove-worktree.sh <topic|branch> [--force]
#
# Takes the worktree's name (.claude/worktrees/<topic>) or its branch (e.g. feature/<topic>). Refuses
# unless the branch's PR is merged (gh pr view), or --force is given for a branch with no merged PR.
# Always refuses if the worktree has uncommitted or untracked changes (gitignored files don't count).
# Works from the main checkout or any other worktree.

set -euo pipefail

usage() {
  sed -n '2,9p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
}

fail() {
  echo "remove-worktree: $*" >&2
  exit 1
}

TARGET=
FORCE=
while [ $# -gt 0 ]; do
  case "$1" in
    -h | --help)
      usage
      exit 0
      ;;
    --force)
      FORCE=1
      shift
      ;;
    -*) fail "unknown option $1 (see --help)" ;;
    *)
      [ -z "$TARGET" ] || fail "one worktree at a time (see --help)"
      TARGET=$1
      shift
      ;;
  esac
done
[ -n "$TARGET" ] || {
  usage >&2
  exit 1
}

COMMON_DIR=$(git rev-parse --path-format=absolute --git-common-dir 2>/dev/null) || fail "not inside the repository"
MAIN=$(dirname "$COMMON_DIR")
WORKTREE="$MAIN/.claude/worktrees/${TARGET#*/}"
git() { command git -C "$MAIN" "$@"; }

[ -d "$WORKTREE" ] || fail "no worktree at $WORKTREE"
BRANCH=$(command git -C "$WORKTREE" branch --show-current)
[ -n "$BRANCH" ] || fail "$WORKTREE isn't on a branch (detached HEAD); remove it by hand"
if [[ "$TARGET" == */* && "$TARGET" != "$BRANCH" ]]; then
  fail "$WORKTREE is on $BRANCH, not $TARGET"
fi

case "$(pwd -P)/" in
  "$(cd "$WORKTREE" && pwd -P)"/*) fail "you're inside $WORKTREE; run this from somewhere else" ;;
esac

CHANGES=$(command git -C "$WORKTREE" status --porcelain)
if [ -n "$CHANGES" ]; then
  echo "remove-worktree: $WORKTREE has uncommitted changes; commit or discard them first:" >&2
  echo "$CHANGES" >&2
  exit 1
fi

if [ -z "$FORCE" ]; then
  command -v gh >/dev/null || fail "gh isn't installed, so the PR can't be checked (--force skips the check)"
  PR=$(cd "$MAIN" && gh pr view "$BRANCH" --json number,state --jq '"#\(.number) \(.state)"' 2>/dev/null) ||
    fail "no PR for $BRANCH (--force removes it anyway)"
  [[ "$PR" == *" MERGED" ]] || fail "PR ${PR% *} for $BRANCH is ${PR##* } (not merged); --force removes it anyway"
  echo "PR ${PR% *} for $BRANCH is merged."
fi

# Gitignored files (.env, .env.ports, node_modules, build output) go with the worktree.
git worktree remove "$WORKTREE"
echo "Removed $WORKTREE"
# -D: a merged PR's commits needn't be in the local main, and --force means delete regardless. The
# output includes the commit, so a branch deleted by mistake can be restored with git branch <name> <sha>.
git branch -D "$BRANCH"
