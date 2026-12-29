#!/usr/bin/env bash
# Block the git actions that CLAUDE.md section 8 forbids.
# Exit code 2 stops the command and tells Claude why.
input=$(cat)
cd "$CLAUDE_PROJECT_DIR" || exit 0
if echo "$input" | grep -Eq 'git push[^;&|]* (--force|-f)'; then
  echo "Blocked: force-push is not allowed in this project." >&2
  exit 2
fi
if echo "$input" | grep -Eq 'git commit|git push' && ! echo "$input" | grep -Eq 'git (checkout -b|switch -c)' \
   && git branch --show-current | grep -Eqx "main|master"; then
  echo "Blocked: create a feature branch first, never commit to main." >&2
  exit 2
fi
exit 0
