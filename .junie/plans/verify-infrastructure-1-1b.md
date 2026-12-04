---
sessionId: session-261204-172848-qr3h
---

# Requirements

### Goal
Verify the actual PostgreSQL migration chain, WildFly deployment and transactional persistence for Current 1.1b ([DP 1.1], [US-11.1]).

### Isolation decision
Recommend disposable databases with separate `public` schemas, using the existing test helper. The checklist currently specifies isolated schemas; this wording must be explicitly reconciled before marking 1.1b complete. The user has not yet approved that change. Do not claim arbitrary named-schema support.

Exclude the later move to incremental, non-destructive production migrations and the separate DAO consolidation and identity-concurrency tasks.

# Technical Design

### Current implementation
- `MigratingPersistenceProvider` invokes `flyway.clean()` then `migrate()` before Hibernate bootstrap. `V000__baseline.sql` explicitly targets `public`; `DeviceSeedPostgresTest` rewrites SQL for an isolated-schema unit-style test, so it does not prove the original chain works in arbitrary schemas.
- `PostgresTestDatabase` creates and drops disposable databases; `JobPersistencePostgresTest` runs real Flyway migrations and resource-local JPA transactions. These do not alone prove WildFly-managed JTA behavior.
- `README.md` incorrectly says automatic clean is disabled; correct this dangerous discrepancy.

### Approach
Run the original `V000`–`V004` chain against disposable PostgreSQL databases, asserting migration history, representative schema constraints, seed relationships and sequence-generated IDs. Verify repeat startup reflects the current destructive clean-and-reseed behavior, strictly against disposable data.

Deploy the packaged `app-server` WAR to WildFly 40 with `java:jboss/datasources/RA` pointing exclusively at a disposable database. Use a test-only, non-production-deployed CDI/JTA probe or equivalent isolated integration harness to commit and deliberately roll back related writes; verify results through a fresh connection. Exercise an intentionally failing migration in an isolated test deployment and confirm deployment fails before JPA initialization. Never introduce an unauthenticated production endpoint.

### Files
- Extend `app-server/src/test/java/nl/saxion/e6/recondition/migration/` PostgreSQL tests and reuse `PostgresTestDatabase`.
- Add a test-only WildFly integration harness under `app-server/src/test/` and corresponding Gradle wiring in `app-server/build.gradle` if needed.
- Update `README.md`, `DEVELOPERS.md`, and `tasks.md` with reproducible commands, prerequisites, evidence and the unresolved isolation decision.

```mermaid
graph LR
  Tests --> PostgreSQL
  WildFly --> Flyway
  Flyway --> PostgreSQL
  WildFly --> JTA
  JTA --> PostgreSQL
```

# Testing

### Verification
- PostgreSQL tests must actually run, not merely pass via `TEST_POSTGRES_URL` assumptions; record test counts and prerequisites including database creation privileges.
- Check the original migration history and representative seed integrity, sequence advancement and schema constraints on fresh databases; ensure cleanup even on failure.
- In WildFly, verify startup and datasource connectivity, committed writes, complete rollback of related writes, restart cleanup and failure on migration error. Confirm results externally using a fresh connection.
- Run relevant backend tests and WAR build. Record unavailable infrastructure as a blocker, not a pass; mark 1.1b complete only after all checks pass and isolation wording is explicitly resolved.

# Delivery Steps

### ✓ Step 1: Verify baseline and seed migrations on PostgreSQL
The original migration chain is exercised against disposable PostgreSQL databases.
- Extend migration tests using `PostgresTestDatabase` and the existing seed and sequence tests as references.
- Assert Flyway history, representative constraints and seed relationships, sequence values, and cleanup.
- Execute the PostgreSQL tests with configured credentials and verify they did not skip.

### ✓ Step 2: Verify WildFly bootstrap and JTA transactions
A deployed WAR demonstrates migration ordering and managed transaction commit and rollback.
- Add a test-only WildFly harness using an exclusively disposable datasource and real packaged migrations.
- Verify commit and rollback through independent database reads and confirm restart cleans and reseeds.
- Inject a migration failure in an isolated deployment and verify deployment fails before JPA bootstraps.

### ✓ Step 3: Document evidence and reconcile task status
Infrastructure verification instructions and checklist status accurately reflect the evidence.
- Correct the destructive-startup warning in `README.md` and document reproducible verification in `DEVELOPERS.md`.
- Record results and blockers in `tasks.md`, retaining [DP 1.1] and [US-11.1] links.
- Leave 1.1b unchecked until all checks pass and the difference between isolated schemas and disposable databases is explicitly resolved.