#!/usr/bin/env bash
# After Claude edits a Java file, compile main and test code.
# Exit code 2 sends the errors back to Claude.
input=$(cat)
case "$input" in *'.java"'*) ;; *) exit 0 ;; esac
cd "$CLAUDE_PROJECT_DIR" || exit 0
if ! output=$(mvn -q test-compile 2>&1); then
  echo "Compilation failed after this edit:" >&2
  echo "$output" | grep 'ERROR' | head -20 >&2
  exit 2
fi
