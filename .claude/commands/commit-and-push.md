---
description: Build a feature brnach based on comprehensive name fron changed files, then commit and push it.
argument-hint: <feature description>
disable-model-invocation: true
---
Feature: $ARGUMENTS

If no feature is given, ask for one.

Follow the skill below in order. Where they say `$ARGUMENTS`, use the feature above.

## Step 1: Audit

Tell `validator-agent` to audit only: no branch, commit or push. Step 2 does that.

## Step 2: commit and push
Start only if the tests and the audit passed.
@.claude/skills/commit-and-push/SKILL.md
