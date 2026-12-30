# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

# PharmaStock — Instructions & Engineering Rules
Name: epharma-ai-api

## 1. Business Context (Small Pharmacy)
Management application for a small pharmacy:
- **Catalog & Inventory Management:** Track medications (name, dosage, form, price, quantity, minimum alert threshold).
- **Batch & Expiration Management:** Track batches and expiration dates; block or alert on expired or near-expiry products.
- **Sales & Dispensing:** Process sales with real-time stock verification and prescription requirement checks.
- **Simple Reporting:** Out-of-stock / low-stock alerts, near-expiry items, and daily revenue.

## 2. Tech Stack & Project Structure
- **Runtime / Language:** Java, Spring boot, PostgreSQL
- **Testing:** Junit5, Mockito, Cucumber, Testcontainers (the last two are planned, not in `pom.xml` yet)
- **Base package:** com.ynshb

## 3.Database
- Database name: `pharmacy_db`
- DLL auto is: `validate`
- Database schema come from: `./db/schema.sql`
- Database demo data comes from `./db/demo-data.sql`
- Start PostgreSQL: copy `.env.example` to `.env`, set the passwords, then `docker compose up -d --wait`
- Create it: `cat db/schema.sql db/demo-data.sql | docker compose exec -T db sh -c 'psql -U "$POSTGRES_USER" -d postgres'`
- Re-running adds only missing tables and rows; it does not alter existing tables.
- Connection settings: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, from the environment or `.env`

## 4. Exception
All handled in `GlobalExceptionHandler`, returning `ErrorResponse` JSON:

| Exception                    | HTTP Status |
|------------------------------|-------------|
| `ResourceNotFoundException`  | 404         |
| `BusinessRuleException`      | 422         |
| `DuplicateResourceException` | 409         |
| `AccessDeniedException`      | 403         |

## 5. Commands (Update as initialized)
- Install dependencies: `mvn install`
- Run unit tests: `mvn test`
- Run integration tests: `mvn verify` (needs the Failsafe plugin, not configured in `pom.xml` yet)
- Run full test suite: `mvn verify`
- Typecheck: `mvn test-compile` (no linter is configured)
- Start dev server / CLI: `mvn spring-boot:run`
- Run one test class or method: `mvn test -Dtest=ClassName` or `-Dtest=ClassName#methodName`
- Tests need the database running (`ddl-auto=validate` checks entities against it).
- There is no Maven wrapper; use `mvn`.

## Architecture
- Layered: `controller` → `service` (+ `impl`) → `repository`, with `entity`, `dto`, `mapper`, `exception`, `config` under `com.ynshb`. Only the application class exists so far.
- `db/schema.sql` is the source of truth: write entities to match it. There is no Flyway or Liquibase.
- Stock is not a column on `medicines`; it is the sum of `medicine_batches.quantity_remaining`.
- A `sale_items` row points to a batch, not a medicine, so one sale line can split into several rows under FEFO.
- Hooks in `.claude/settings.json` run `mvn test-compile` after each Java edit, and block force-pushes and commits or pushes on `main`.

## 6. Strict Development & Domain Rules
- **Zero Regression:** Before marking any task complete, the entire test suite (`unit` + `integration`) and typechecker must pass.
- **Critical Pharmacy Business Rules:**
    - Medication stock quantity can never be negative.
    - Expired batches (`expiry_date < today`) cannot be sold or dispensed.
    - **FEFO (First Expired, First Out):** When dispensing medication across multiple batches, always deduct stock from the valid batch with the earliest expiration date first.
    - **Low Stock Alert:** Whenever sellable stock (sum of `quantity_remaining` over non-expired batches) is `<= medicines.reorder_level`, the medication must be flagged in low-stock alerts.
    - **Prescription Enforcement:** Medications flagged as `requires_prescription = true` cannot be dispensed without a recorded prescription reference/validation.
    - **Auditability:** Never hard-delete completed sales or stock movements; preserve an immutable audit trail (use cancellations/refunds instead).
- **Clean Code:** Short, single-responsibility functions, strict data typing (no `Object`), and explicit domain errors (handled in global ExceptionHandler never use empty `catch` blocks).
- **Spec-First Rule:** No feature implementation may start without an approved spec file at `docs/specs/<feature-slug>.md`.

## 7. Mandatory Multi-Agent Pipeline
For every new feature, strictly follow this sequential workflow. Agents are defined in `.claude/agents/`, and `/new-feature` runs them in order:
1. **`business-definition-agent` (Requirements):** Drafts `docs/specs/<feature-slug>.md` (business need, pharmacy rules, edge/error cases, acceptance criteria).
2. **`developer-agent` (Implementation):** Implements the feature strictly according to the spec inside `src/`.
3. **`test-agent` (QA & Verification):** Writes and runs unit tests (`*Test.java`) and integration tests (`*IT.java`) under `src/test/java`, verifying zero regression. If any bug is found, hands back to `developer-agent`.
4. **`validator-agent` (Audit & Git):** Audits the code, test coverage, and `git diff`. If everything passes, creates branch `feature/<ticket-number>-<feature-slug>`, commits using Conventional Commits (`feat:`, `fix:`, `hotfix:`, `test:`), and pushes to GitHub.

## 8. Code & Git Conventions
- **Dates & Currency:** 
  - Store all dates in ISO format (`YYYY-MM-DD` for expiry dates, UTC timestamps for sales). 
  - Store monetary values as `NUMERIC` in the database and `BigDecimal` in Java, as in `db/schema.sql`. Never use `float` or `double`.
- **Git Safety:** 
  - Create feature branch for each new development task
  - Never commit directly to `main`. 
  - Never force-push or skip pre-commit hooks.

## 9. Technical documentation
For each new controller or endpoint developed create and equivalent do not use Annotation approach use the yaml approach.

## 10. Business documentation
For each feature or fix, maintain DOC.md and add what the change is about with a feature slug and small description of 1-3 phrases as bullet points.
