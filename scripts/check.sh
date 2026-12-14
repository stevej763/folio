#!/usr/bin/env bash
# Runs the project's checks quietly and ends with a one-line summary per step.
#
#   scripts/check.sh backend [gradle args]   ./gradlew test, e.g. backend --tests '*FeedApiTest'
#   scripts/check.sh frontend                npm run lint, npm test, npm run build (stops at the first failure)
#
# Each step's full output goes to a log file. It's shown only when the step fails, and then only
# the useful part (failing tests, lint and type errors), followed by the log's path.
# Works from any directory, including inside a worktree: paths come from this script's location.

set -o pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BACKEND="$ROOT/backend"
FRONTEND="$ROOT/frontend"
EXCERPT_LINES=150

if [ -t 1 ]; then
  RED=$'\033[31m' GREEN=$'\033[32m' DIM=$'\033[2m' BOLD=$'\033[1m' RESET=$'\033[0m'
else
  RED='' GREEN='' DIM='' BOLD='' RESET=''
fi

usage() {
  sed -n '2,5p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
}

# Results, one entry per step, printed by print_summary.
STEP_NAMES=()
STEP_STATUS=()
STEP_DETAIL=()
START_TIME=$SECONDS

record() { # name status detail
  STEP_NAMES+=("$1")
  STEP_STATUS+=("$2")
  STEP_DETAIL+=("$3")
}

duration() { # seconds -> "8s" or "1m 12s"
  local s=$1
  if [ "$s" -ge 60 ]; then echo "$((s / 60))m $((s % 60))s"; else echo "${s}s"; fi
}

plural() { # count noun -> "1 error" or "2 errors"
  if [ "$1" -eq 1 ]; then echo "1 $2"; else echo "$1 $2s"; fi
}

strip_ansi() { sed $'s/\x1b\\[[0-9;]*[A-Za-z]//g'; }

# Path relative to the repo root, for shorter output.
rel() { echo "${1#"$ROOT"/}"; }

# Prints a failing step's excerpt (or the log's last lines when the filter finds nothing) and the log path.
show_failure() { # title log excerpt
  local title=$1 log=$2 excerpt=$3
  echo
  echo "${RED}${BOLD}── $title failed ──${RESET}"
  if [ -z "$excerpt" ]; then
    excerpt=$(strip_ansi <"$log" | tail -n 40)
  fi
  local lines
  lines=$(printf '%s\n' "$excerpt" | wc -l | tr -d ' ')
  printf '%s\n' "$excerpt" | sed "s|$ROOT/||g" | head -n "$EXCERPT_LINES"
  if [ "$lines" -gt "$EXCERPT_LINES" ]; then
    echo "${DIM}… $((lines - EXCERPT_LINES)) more lines${RESET}"
  fi
  echo "${DIM}Full output: $(rel "$log")${RESET}"
}

# Runs a command in a directory with its output in a log file. Returns the command's exit code.
run_logged() { # dir log cmd...
  local dir=$1 log=$2
  shift 2
  mkdir -p "$(dirname "$log")"
  (cd "$dir" && NO_COLOR=1 FORCE_COLOR=0 "$@") </dev/null >"$log" 2>&1
}

# ---------------------------------------------------------------------------------------------
# Backend

# Failing tests (Gradle's "X > y() FAILED" blocks, capped per test) and the "What went wrong"
# section, which holds the compiler output when compilation fails.
backend_excerpt() {
  strip_ansi <"$1" | awk '
    /^> Task/ { block = 0 }
    / FAILED$/ && !/^> Task/ { print; block = 1; shown = 0; next }
    block && /^    / {
      if (shown < 15) print
      else if (shown == 15) print "        …"
      shown++
      next
    }
    { block = 0 }
    /^\* What went wrong:/ { wrong = 1 }
    /^\* Try:/ { wrong = 0 }
    wrong { print }
  '
}

run_backend() {
  local log="$BACKEND/build/check-backend.log" start=$SECONDS
  echo "${DIM}backend: ./gradlew test $*${RESET}"
  run_logged "$BACKEND" "$log" ./gradlew test "$@"
  local code=$?
  local took
  took=$(duration $((SECONDS - start)))
  # The per-run total printed by the test task (see backend/build.gradle.kts).
  local total
  total=$(strip_ansi <"$log" | grep -E '^[0-9]+ tests, [0-9]+ failed, [0-9]+ skipped' | tail -n 1 | sed 's/ ([0-9]*s)$//')
  if [ "$code" -eq 0 ]; then
    if [ -n "$total" ]; then
      record backend ok "$total ($took)"
    else
      record backend ok "up to date, tests not rerun; add --rerun to force ($took)"
    fi
  else
    show_failure backend "$log" "$(backend_excerpt "$log")"
    if [ -n "$total" ]; then
      record backend FAIL "$total ($took)   (log: $(rel "$log"))"
    elif grep -qE '^[^ ].*\.java:[0-9]+: error:' "$log"; then
      record backend FAIL "compile: $(plural "$(grep -cE '^[^ ].*\.java:[0-9]+: error:' "$log")" error)   (log: $(rel "$log"))"
    else
      record backend FAIL "gradle failed before the tests ran   (log: $(rel "$log"))"
    fi
  fi
  return "$code"
}

# ---------------------------------------------------------------------------------------------
# Frontend

# oxlint problems ("file:line:col: error ...") and files oxfmt would change.
lint_excerpt() {
  strip_ansi <"$1" | grep -E ': (error|warning) |^[^ ].* \([0-9]+m?s\)$|^Format issues found'
}

lint_detail() {
  local clean errors warnings unformatted parts=()
  clean=$(strip_ansi <"$1")
  errors=$(printf '%s\n' "$clean" | grep -cE ': error ')
  warnings=$(printf '%s\n' "$clean" | grep -cE ': warning ')
  unformatted=$(printf '%s\n' "$clean" | sed -n 's/^Format issues found in above \([0-9]*\) files.*/\1/p')
  [ "$errors" -gt 0 ] && parts+=("$(plural "$errors" error)")
  [ "$warnings" -gt 0 ] && parts+=("$(plural "$warnings" warning)")
  [ -n "$unformatted" ] && parts+=("$(plural "$unformatted" file) not formatted (npm run format)")
  if [ ${#parts[@]} -eq 0 ]; then
    echo "lint failed"
  else
    local joined
    joined=$(printf ', %s' "${parts[@]}")
    echo "lint: ${joined#, }"
  fi
}

# Vitest's failure section, from "Failed Tests/Suites" to the totals.
vitest_excerpt() {
  strip_ansi <"$1" | awk '
    /⎯+ Failed (Tests|Suites|Unhandled)/ { on = 1 }
    /^ +Test Files / { on = 0; print; next }
    /^ +Tests / { print; next }
    on { print }
  ' | grep -v '^[[:space:]]*$'
}

# "N tests, N failed, N skipped" from Vitest's "Tests  1 failed | 110 passed | 1 skipped (112)" line.
vitest_counts() {
  local line total failed skipped
  line=$(strip_ansi <"$1" | grep -E '^ +Tests +' | tail -n 1)
  [ -z "$line" ] && return
  total=$(echo "$line" | sed -n 's/.*(\([0-9]*\)).*/\1/p')
  failed=$(echo "$line" | sed -n 's/.* \([0-9]*\) failed.*/\1/p')
  skipped=$(echo "$line" | sed -n 's/.* \([0-9]*\) skipped.*/\1/p')
  echo "${total:-0} tests, ${failed:-0} failed, ${skipped:-0} skipped"
}

# TypeScript errors, or Vite's error when tsc passed.
build_excerpt() {
  strip_ansi <"$1" | awk '
    /error TS[0-9]+:/ { print; next }
    /^error during build:/ { vite = 1 }
    vite { print }
  '
}

run_frontend() {
  local dir="$FRONTEND/build" start=$SECONDS log code
  echo "${DIM}frontend: npm run lint, npm test, npm run build${RESET}"

  log="$dir/check-lint.log"
  if ! run_logged "$FRONTEND" "$log" npm run lint; then
    show_failure "frontend lint" "$log" "$(lint_excerpt "$log")"
    record frontend FAIL "$(lint_detail "$log")   (log: $(rel "$log"))"
    return 1
  fi

  log="$dir/check-test.log"
  run_logged "$FRONTEND" "$log" npm test
  code=$?
  local counts
  counts=$(vitest_counts "$log")
  if [ "$code" -ne 0 ]; then
    show_failure "frontend test" "$log" "$(vitest_excerpt "$log")"
    record frontend FAIL "test: ${counts:-vitest failed}   (log: $(rel "$log"))"
    return 1
  fi

  log="$dir/check-build.log"
  if ! run_logged "$FRONTEND" "$log" npm run build; then
    show_failure "frontend build" "$log" "$(build_excerpt "$log")"
    local ts
    ts=$(strip_ansi <"$log" | grep -cE 'error TS[0-9]+:')
    if [ "$ts" -gt 0 ]; then
      record frontend FAIL "build: $(plural "$ts" type error)   (log: $(rel "$log"))"
    else
      record frontend FAIL "build: vite build failed   (log: $(rel "$log"))"
    fi
    return 1
  fi

  record frontend ok "$counts; lint and build clean ($(duration $((SECONDS - start))))"
}

# ---------------------------------------------------------------------------------------------

print_summary() {
  local i failed=0 colour
  echo
  for i in "${!STEP_NAMES[@]}"; do
    case ${STEP_STATUS[$i]} in
      ok) colour=$GREEN ;;
      FAIL) colour=$RED failed=$((failed + 1)) ;;
      *) colour=$DIM ;;
    esac
    printf '%-9s %s%-5s%s %s\n' "${STEP_NAMES[$i]}" "$colour" "${STEP_STATUS[$i]}" "$RESET" "${STEP_DETAIL[$i]}"
  done
  local took
  took=$(duration $((SECONDS - START_TIME)))
  if [ "$failed" -gt 0 ]; then
    printf '%-9s %s%-5s%s %s\n' total "$RED" FAIL "$RESET" "$failed of $(plural ${#STEP_NAMES[@]} step) failed ($took)"
  else
    printf '%-9s %s%-5s%s %s\n' total "$GREEN" ok "$RESET" "$(plural ${#STEP_NAMES[@]} step) passed ($took)"
  fi
  [ "$failed" -eq 0 ]
}

mode=${1:-}
[ $# -gt 0 ] && shift

case $mode in
  backend)
    run_backend "$@"
    ;;
  frontend)
    [ $# -gt 0 ] && { echo "frontend takes no extra arguments" >&2; exit 2; }
    run_frontend
    ;;
  -h | --help)
    usage
    exit 0
    ;;
  *)
    usage >&2
    exit 2
    ;;
esac

print_summary
