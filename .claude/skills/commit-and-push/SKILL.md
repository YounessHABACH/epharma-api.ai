---
name: commit-and-push
description: Commit all changes and push. Creates a new branch first when on main or master.
argument-hint: "[short description]"
disable-model-invocation: true
---
Optional description from the user: $ARGUMENTS

1. Run `git status`, `git diff HEAD` and `git branch --show-current`. Read new untracked files too.
2. If there is nothing to commit, say so and stop.
3. If the current branch is `main` or `master`, or no branch is checked out, create one with `git switch -c <type>/<short-description>`.
   - `<type>` is `feature`, `fix`, `hotfix`, `test` or `chore`, chosen from the changes.
   - `<short-description>` is 2 to 5 English words in kebab-case, taken from the user's description or else from the changes.
   - Run this on its own, before any commit.
   Otherwise stay on the current branch.
4. Stage the changes. Leave out secrets (`.env`, credentials, keys, passwords in config files), build output and `*.patch` files. Tell the user what you left out.
5. Commit with a Conventional Commits message (`feat:`, `fix:`, `hotfix:`, `test:`, `chore:`) that briefly describes the changes.
6. Push with `git push -u origin HEAD`.
7. Report the branch, the commit message and the push result.

Never force-push, never skip hooks (`--no-verify`) and never push to `main` or `master`.
If a hook or the push fails, show the error and stop.
