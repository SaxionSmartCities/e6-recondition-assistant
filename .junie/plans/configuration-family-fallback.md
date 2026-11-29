---
sessionId: session-261129-155548-15db
---

# Requirements

### Behavior
- For each global and organization scope independently, prefer a device-type configuration version; use its device-family version only when the type lookup is empty.
- Preserve global-to-organization merging, source tracking, payload caching, and the existing not-found behavior when neither scope resolves.
- Do not change version-status selection, family applicability filtering, or site support in this task.

# Technical Design

### Approach
`ConfigurationService.createEffectiveConfigurationVersion` currently calls `ConfigurationVersionDao.findEffective` for each scope and merges the results. Add a lazy fallback per scope, using `deviceType.getDeviceFamily()` only after the type lookup is empty. Continue to propagate duplicate-result errors rather than treating them as misses.

Add `findEffectiveForFamily(DeviceFamily family, Organization organization, ConfigSetScopeType scopeType)` to `ConfigurationVersionDao`, mirroring the existing organization/null and scope predicates and duplicate-result check, but querying `configurationSet.deviceFamily`. If the family is absent, skip the family lookup. Keep the existing query's version-selection semantics unchanged.

### Files
- `app-server/src/main/java/nl/saxion/e6/recondition/service/ConfigurationService.java`: resolve each scope with type-first fallback.
- `app-server/src/main/java/nl/saxion/e6/recondition/repository/ConfigurationVersionDao.java`: add the family query.
- `app-server/src/test/java/nl/saxion/e6/recondition/service/ConfigurationServiceTest.java`: cover precedence and merging.
- `app-server/src/test/java/nl/saxion/e6/recondition/repository/ConfigurationVersionDaoTest.java`: test query parameters and duplicate handling, following existing Mockito DAO tests.
- `tasks.md`: add and complete a linked checklist item under the relevant existing phase, following its `[DP ...]` and `[US-...]` convention.

### Flow
```mermaid
graph LR
  Service --> TypeLookup
  TypeLookup -->|missing| FamilyLookup
  TypeLookup -->|found| Merge
  FamilyLookup --> Merge
  Merge --> Payload
```

# Testing

### Validation
- Test type precedence and verify no family query when a type match exists; test fallback independently for both scopes, including mixed type/family merges and source ordering.
- Test family-only, neither found, missing family, and duplicate-result propagation; retain existing merge and payload tests.
- Test family DAO query predicates and parameters for global and organization scopes, empty results and duplicates, using the existing mocked `EntityManager` pattern. Run targeted server tests and relevant Gradle quality checks.

# Delivery Steps

### ✓ Step 1: Add family configuration lookup
The DAO can retrieve a family-targeted version for a specific scope and organization.
- Add the family query alongside the existing type query in `ConfigurationVersionDao`.
- Preserve existing zero/one/multiple-result behavior and version-selection semantics.
- Add Mockito DAO tests for query predicates, parameters, empty results and duplicates.

### ✓ Step 2: Resolve and verify per-scope fallback
Effective configurations prefer type versions and fall back to family versions in each scope.
- Update `ConfigurationService` to perform lazy family fallback while retaining merge and not-found behavior.
- Extend `ConfigurationServiceTest` for precedence, mixed-scope fallback, errors and regression coverage.
- Add a linked checklist item in `tasks.md` and mark it complete after validation.
- Run targeted server tests and relevant quality checks.