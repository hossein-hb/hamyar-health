# Commit Rules

Clear commit messages make our history easy to read, review, search, and revert. Please follow these rules for every commit in every project.

We use the [Conventional Commits](https://www.conventionalcommits.org/) format, extended with **task IDs** and **issue links** so every commit can be traced back to the project plan.

---

## Format

```
<type>(<optional scope>): <short summary> (<TASK-ID>) ([#<issue>](<issue-url>))

<optional body>

<optional footer>
```

**Real example:**

```
docs: add MVP scope document (B1-01) ([#1](https://github.com/hossein-hb/hamyar-health/issues/1))
```

Breaking it down:

| Part | Example | Meaning |
|------|---------|---------|
| Type | `docs` | What kind of change this is |
| Summary | `add MVP scope document` | What the commit does |
| Task ID | `(B1-01)` | The task ID from the project plan / board |
| Issue link | `([#1](https://github.com/hossein-hb/hamyar-health/issues/1))` | The GitHub issue for that task |

---

## Types

| Type       | Use it for                                              |
|------------|---------------------------------------------------------|
| `feat`     | A new feature                                           |
| `fix`      | A bug fix                                               |
| `docs`     | Documentation changes only                              |
| `style`    | Formatting, whitespace, semicolons (no logic change)    |
| `refactor` | Code change that neither fixes a bug nor adds a feature |
| `perf`     | Performance improvement                                 |
| `test`     | Adding or fixing tests                                  |
| `build`    | Build system or dependency changes                      |
| `ci`       | CI/CD configuration changes                             |
| `chore`    | Maintenance tasks that don't touch src or tests         |
| `revert`   | Reverting a previous commit                             |

---

## Rules

### Summary line (first line)

1. **Use a type prefix** from the table above.
2. **Use the imperative mood**: "add login page", not "added" or "adds".
3. **Start lowercase** after the colon.
4. **No period** at the end.
5. **Be specific**: describe *what* changed, not "fix stuff" or "updates".
6. **Keep the description short** (aim for ~50 characters, max 72). The task ID and issue link at the end don't count toward this limit.
7. **Always end with the task ID and issue link**, in this order: `(TASK-ID) ([#N](url))`.

### Project management references

1. **Every commit must be linked to a task.** If there is no task for your work, create one (or ask the project manager) *before* committing.
2. **Task ID** goes in plain parentheses, e.g. `(B1-01)`. Use the exact ID from the project board / plan.
3. **Issue link** goes in parentheses as a Markdown link, e.g. `([#1](https://github.com/hossein-hb/hamyar-health/issues/1))`.
4. **One task per commit.** If a commit touches two tasks, split it into two commits.
5. **If a task has several commits**, reuse the same task ID and issue link on each one.
6. **Housekeeping with no task** (typo, tooling tweak) may use `(no-task)` and omit the issue link. Use this sparingly; the project manager may ask you to create a task for it.
7. **Close issues in the PR, not the commit.** Put `Closes #N` in the PR description so the issue closes automatically when the PR is merged.
8. **Do not change task IDs.** If a task is renamed or re-numbered, tell the project manager so the board and history stay in sync.

### Body (optional, but encouraged for non-trivial changes)

1. Leave **one blank line** between the summary and the body.
2. Wrap lines at **~72 characters**.
3. Explain **what and why**, not how (the code shows how).

### Footer (optional)

- Extra references: `Refs #123`
- Co-authors: `Co-authored-by: Name <email@example.com>`

### Breaking changes

Add `!` after the type/scope **and** explain in the footer:

```
feat(api)!: remove deprecated users endpoint (B3-07) ([#24](https://github.com/hossein-hb/hamyar-health/issues/24))

BREAKING CHANGE: clients must migrate to /v2/users.
```

---

## Good vs. Bad Examples

| ❌ Bad | ✅ Good |
|--------|---------|
| `fixed bug` | `fix(cart): prevent negative item quantities (B2-04) ([#12](https://github.com/hossein-hb/hamyar-health/issues/12))` |
| `Updated stuff.` | `docs(readme): add local setup instructions (B1-03) ([#3](https://github.com/hossein-hb/hamyar-health/issues/3))` |
| `docs: add MVP scope document` (no task ID or issue) | `docs: add MVP scope document (B1-01) ([#1](https://github.com/hossein-hb/hamyar-health/issues/1))` |
| `feat: add login (#1)` (wrong format, no task ID) | `feat(auth): add login screen (B2-01) ([#8](https://github.com/hossein-hb/hamyar-health/issues/8))` |
| `WIP` | `feat(search): add fuzzy matching (B2-09) ([#15](https://github.com/hossein-hb/hamyar-health/issues/15))` |
| `Added login and fixed navbar and updated deps` | Split into 3 separate commits, each with its own task |

---

## Best Practices

- **One logical change per commit.** Don't bundle unrelated changes together.
- **Commit often, but keep commits meaningful.** Each commit should leave the project in a working state.
- **Don't commit broken code** to shared branches.
- **Never commit secrets** (API keys, passwords, `.env` files, tokens). If you do, rotate them immediately and tell the team.
- **Don't commit generated files or dependencies** (`node_modules/`, build output, etc.). Use `.gitignore`.
- **Review your changes before committing** with `git diff --staged`.
- **Avoid vague "WIP" or "misc" commits** on shared branches. Squash or reword them before merging.

---

## Branching Rules

### Main branch

- `main` is the stable branch. It must always build and pass tests.
- **Never commit or push directly to `main`.** All changes go through a Pull Request.
- Protect `main` in GitHub (Settings → Branches): require a PR and at least one approval before merging.

### Naming

Use the type as a prefix, then the task ID, then a short hyphenated description. Use lowercase for the description and hyphens instead of spaces:

```
<type>/<TASK-ID>-<short-description>
```

```
feat/B2-01-login-screen
fix/B2-04-negative-quantities
docs/B1-01-mvp-scope-document
chore/B1-05-add-gitignore
```

| ❌ Bad | ✅ Good |
|--------|---------|
| `my-branch` | `feat/B2-01-login-screen` |
| `hossein-work` | `fix/B2-04-negative-quantities` |
| `feat/Login Screen` | `feat/B2-01-login-screen` |
| `feature/everything` | one branch per task |

### Workflow

1. **Start from an up-to-date `main`:**
   ```bash
   git checkout main
   git pull origin main
   git checkout -b feat/B2-01-login-screen
   ```
2. **One branch per task.** Don't mix several tasks in one branch.
3. **Commit on your branch** following the commit rules above, and push regularly so your work is backed up.
4. **Keep your branch up to date** with `main` (at least before opening a PR):
   ```bash
   git fetch origin
   git rebase origin/main   # or: git merge origin/main
   ```
5. **Open a Pull Request** into `main` when the task is ready, and request a review.
6. **Merge only after approval** and after checks pass. Resolve any conflicts on your branch, not on `main`.
7. **Delete the branch** after it is merged (GitHub offers a button for this).

### Good habits

- **Keep branches short-lived.** Aim to merge within a few days. Long-running branches cause painful conflicts.
- **Keep branches small and focused** so they are easy to review.
- **Don't reuse old branches.** Create a new branch for each new task.
- **Never force-push (`git push --force`) to `main`.** On your own branch, force-push only after a rebase, and only if nobody else is working on that branch.
- **Don't branch off another unmerged feature branch** unless you have agreed on it with the branch owner.
- **Hotfixes:** for urgent bugs on `main`, create `fix/<TASK-ID>-<description>` from `main`, and merge it with a fast review.

---

## Pull Requests

- **PR title** follows the same format as a commit, including task ID and issue link (we may squash-merge using the title).
- **Link the issue** in the description with `Closes #N`.
- **Fill in the task ID** and a short summary of what changed and how to test it.
- **Keep PRs small and focused** on one task where possible.
- **Update the project board**: move the task to "In Review" when you open the PR, and the project manager moves it to "Done" after merge.

---

## Quick Checklist

Before you commit, ask yourself:

- [ ] Does the summary start with a valid type?
- [ ] Is it in the imperative mood?
- [ ] Does it end with `(TASK-ID) ([#N](issue-url))`?
- [ ] Does the task ID match the one on the project board?
- [ ] Does this commit contain just one logical change for one task?
- [ ] Is there anything sensitive in the diff?
- [ ] Does the code still build and pass tests?