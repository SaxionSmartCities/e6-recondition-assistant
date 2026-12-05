---
sessionId: session-261205-002948-1pik
---

# Requirements

### Scope
Complete Current 1.2: enforce the agreed per-user access-token `iat` rule and verify JWT validation, role and organization enforcement, job ownership and administrator cross-organization read-only access.

For each issuer and subject, reject missing, malformed or older `iat`; allow equal timestamps and repeated use. Newer timestamps advance the persistent stamp atomically with identity reconciliation. Requests already in progress may complete, and equal timestamps cannot establish claim ordering. Keycloak configuration and issuance are trusted administrator responsibilities; no provider configuration verification or fixed propagation deadline is required.

# Technical Design

### Current implementation
`SecurityIdentityFilter` invokes `SecurityIdentityFactory` after authentication. Human identities flow through `IdentityReconciliationCoordinator` and the separate `REQUIRES_NEW` transaction in `UserService.reconcileTokenUser`; worker identities take a separate path. `User` currently has no version field, and organization reconciliation precedes user lookup. `microprofile-config.properties` configures issuer and signing keys but does not specify a human-token audience.

### Changes
- Add a nullable latest-accepted `iat` in epoch seconds to `User` and the development Flyway baseline; null means no stamp yet. Extract and validate the verified claim before reconciliation.
- Serialize existing-user reconciliation with a pessimistic user-row lock obtained via `UserDao`; compare before any organization or user mutation, and commit the stamp and reconciled user data together. Keep the existing unique-constraint retry for simultaneous first creation, re-reading the stamp in each fresh transaction. Ensure rejected tokens leave no identity changes. Shared organization data is not ordered across different users by this per-user rule.
- Return a safe bearer `401` for missing, malformed or stale `iat` via the existing filter error pattern; authorize using the accepted request's verified claims. Preserve the existing worker identity path and local disabled-status behavior.
- Establish a required configurable intended audience for human access tokens and fail closed if absent or mismatched; preserve the separate worker audience policy. Document deployment configuration without inspecting Keycloak itself.
- Update the existing WildFly synthetic-token harness and its README: newer tokens invalidate older tokens; equal `iat` remains acceptable. Record actual verification evidence in `tasks.md`, marking Current 1.2 complete only if all its applicable criteria pass.

### Architecture
```mermaid
graph LR
JWT[Verified JWT] --> Filter[Security identity filter]
Filter --> Coordinator[Reconciliation coordinator]
Coordinator --> Service[User reconciliation transaction]
Service --> DAO[User DAO and row lock]
DAO --> DB[(PostgreSQL)]
Service --> Identity[Request identity]
Identity --> Authorization[Job authorization]
```

### Files
- `app-server/src/main/java/nl/saxion/e6/recondition/security/`: mapper, coordinator, identity factory and filter.
- `app-server/src/main/java/nl/saxion/e6/recondition/service/UserService.java`, `repository/UserDao.java`, `domain/entity/User.java`, and `app-server/src/main/resources/db/migration/` baseline (confirm actual migration path before editing).
- `app-server/src/main/resources/META-INF/microprofile-config.properties`, relevant deployment documentation, existing identity tests and `app-server/src/test/wildfly/` harness.
- `tasks.md` for evidence and status.

# Testing

### Validation
- Unit-test missing, malformed, older, equal and newer `iat`, first use, repeat use, rejection response, and unchanged worker behavior.
- Extend PostgreSQL and CDI/JTA reconciliation tests for competing older/newer requests, creation races, rollback and no stale identity mutation; verify successful retry rechecks the stamp.
- Exercise signed synthetic tokens through the deployed WildFly HTTP harness: signature, issuer, expiration, missing/wrong audience, valid audience, role and organization changes, old/equal/new token ordering and administrator cross-organization read-only access. Confirm job ownership remains unchanged.
- Run relevant backend tests and WAR build. Use only disposable isolated infrastructure for the destructive harness; if unavailable, record the missing evidence and leave the task open.

# Delivery Steps

### ✓ Step 1: Enforce atomic per-user token ordering
Human identity reconciliation rejects stale tokens and atomically persists the latest accepted issue time.

- Extend the user entity and development schema with a nullable epoch-seconds stamp.
- Validate `iat` before reconciliation and lock existing user rows through `UserDao` before comparison and identity mutations.
- Preserve creation-race retries and ensure failed or stale requests do not persist reconciliation changes.
- Add focused unit and PostgreSQL/CDI transaction tests for ordering, concurrency and rollback.

### ✓ Step 2: Secure token validation and request authorization
Human requests enforce the configured token audience and return a clear authentication failure for invalid or stale claims.

- Integrate `iat` failures into the existing filter response and retain the separate worker policy.
- Configure and enforce a fail-closed intended audience for human tokens; document deployment settings.
- Test roles, verified organization, user status and cross-organization read-only behavior without trusting frontend checks.

### ✓ Step 3: Verify deployed security and record evidence
The signed-token harness checks the completed security foundation and the checklist reflects verified results.

- Update the WildFly HTTP harness and documentation for token ordering, invalid tokens, audience and organization changes.
- Run targeted backend tests, build the WAR and exercise the harness on disposable infrastructure when available.
- Record evidence in `tasks.md`; leave Current 1.2 open if required checks cannot be completed.