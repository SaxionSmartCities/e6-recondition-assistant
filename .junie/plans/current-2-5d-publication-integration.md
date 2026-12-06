---
sessionId: session-261206-102422-18gb
---

# Requirements

### Scope
Verify Current 2.5d: genuine publication reviews under competing risk changes and publication through deployed WildFly CDI/JTA. Preserve organization-local selection and pinned snapshots; leave draft preview and library copying outside this task.

Record evidence in `tasks.md` and mark 2.5d complete only if both verification areas pass; otherwise record the precise blocker.

# Technical Design

### Approach
`RiskCharacteristicPublicationPostgresTest` uses caller-managed PostgreSQL transactions and a global fixture; several scenarios submit the literal `previous-review` instead of a real fingerprint. Replace or supplement these with reviews calculated and committed before the competing operation, using both the existing global scenario and an organization-local executable fixture where impact matters. Synchronize transactions with the existing PostgreSQL blocking checks; assert persisted risk and version states after commit or rollback.

`PublicationImpactService.Report.fingerprint()` binds candidate revision and reviewed impact/state, not necessarily every risk field. Do not assume every risk edit makes a report stale: verify the actual reviewed impact and expected immutability/serialization behavior; investigate and fix application defects if the agreed publication policy is violated.

Exercise the actual injected `ConfigurationWriteService` and `PublicationImpactService` under container-managed JTA on isolated WildFly 40/PostgreSQL 17, following `app-server/src/test/wildfly/README.md` and the test-only servlet compilation pattern in `harness-init.gradle`. Check committed publication, rollback after a post-publication failure, and genuine stale-review rejection without partial status updates. Use separate transactions and read back database state; do not infer CDI/JTA behavior from resource-local tests. Preserve unrelated work and keep the test harness out of the production WAR.

### Files
- `app-server/src/test/java/nl/saxion/e6/recondition/service/RiskCharacteristicPublicationPostgresTest.java`: genuine-review and concurrency tests.
- `app-server/src/test/wildfly/`: add a publication transaction harness and update its compile task and instructions.
- `app-server/src/main/java/nl/saxion/e6/recondition/service/`: modify relevant services only if tests reveal a policy or transaction defect.
- `tasks.md`: record actual results with existing links.

### Architecture
```mermaid
graph LR
  Test[PostgreSQL race tests] --> Services[Publication and risk services]
  Harness[WildFly test servlet] --> CDI[CDI JTA transactions]
  CDI --> Services
  Services --> Gate[Publication gate]
  Gate --> DB[Disposable PostgreSQL]
```

# Testing

### Key scenarios
- Obtain a genuine review before risk-update-first and publication-first interleavings; verify blocking, committed data, permitted or rejected edits, and publication outcome with the submitted real fingerprint.
- Exercise changed versus unchanged reviewed impact, and verify stale rejection when the review actually changes; retain existing history and nested-edit coverage.
- On deployed WildFly, verify publication commits, forced outer rollback leaves candidate and prior published version unchanged, and a genuine stale report cannot partially publish.
- Run focused PostgreSQL tests with no infrastructure skips, relevant regression tests and the WAR build; run the documented isolated harness. Report exact commands, counts and any infrastructure blocker, and remove only disposable resources created for the run.

# Delivery Steps

### ✓ Step 1: Verify reviewed publication against risk changes
PostgreSQL tests exercise real prior reviews across competing risk and publication operations.

- Update `RiskCharacteristicPublicationPostgresTest` fixtures and replace synthetic fingerprint checks with committed genuine reviews where applicable.
- Cover both lock orderings, changed and unchanged reviewed impact, and committed or rolled-back risk and version state.
- Run focused database-backed tests and correct any demonstrated application defects without weakening existing coverage.

### ✓ Step 2: Verify deployed publication transactions
An isolated WildFly harness demonstrates CDI/JTA commit, rollback and stale-review behavior for publication.

- Add a test-only publication harness using the existing `app-server/src/test/wildfly` conventions and document its isolated execution.
- Verify database state after successful publication, forced outer rollback and genuine stale-review rejection.
- Run relevant regressions and the WAR build; record results and any remaining blockers in `tasks.md`, marking 2.5d complete only with passing evidence.