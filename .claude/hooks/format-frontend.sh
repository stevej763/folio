#!/bin/sh
# PostToolUse hook for Edit|Write: format the edited file with the frontend's oxfmt.
# Only files under frontend/ with an extension oxfmt handles. Quiet, and always exits 0 so it
# never blocks or fails an edit. Works from any worktree: it uses the frontend/ the file is in.
f=$(jq -r '.tool_input.file_path // .tool_response.filePath // empty' 2>/dev/null) || exit 0
case "$f" in
  */node_modules/*) exit 0 ;;
  */frontend/*.ts | */frontend/*.tsx | */frontend/*.js | */frontend/*.jsx | */frontend/*.mjs | \
    */frontend/*.cjs | */frontend/*.json | */frontend/*.css) ;;
  *) exit 0 ;;
esac
frontend="${f%%/frontend/*}/frontend"
oxfmt="$frontend/node_modules/.bin/oxfmt"
[ -x "$oxfmt" ] || exit 0
(cd "$frontend" && "$oxfmt" --no-error-on-unmatched-pattern "$f") >/dev/null 2>&1
exit 0
