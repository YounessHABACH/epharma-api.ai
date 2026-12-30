---
name: new-feature
description: Run the four-agent pipeline for a new pharmacy feature, from spec to feature branch.
argument-hint: <feature description>
disable-model-invocation: true
---
Feature: $ARGUMENTS

1. Use `business-definition-agent` to draft the spec.
2. Show the user the acceptance criteria and open questions. Stop and wait for approval. Set the spec status to `Approved` only after they agree.
3. Use `developer-agent` with the spec path.
4. Use `test-agent` with the spec path. If it reports a bug, return to step 3 with the failing test. After three rounds, stop and ask the user.
5. Update `DOC.md` as described in CLAUDE.md section 10.
6. Use `validator-agent` with the spec path.
7. Report the branch, the test result and anything still open.
