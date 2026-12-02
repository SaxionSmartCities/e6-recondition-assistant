# ADR: Timestamp Type Standardization (Instant vs OffsetDateTime)

> **Review status: Proposed; needs review.** See the [ADR index](index.md). The historical implementation observations below need revalidation; use of `Instant` in some entities does not establish complete adoption or approval.

## Status
Proposed

## Context
At the time of this analysis, the application used a mix of `java.time.Instant` and `java.time.OffsetDateTime` for representing timestamps in domain entities.
- `Instant` is used in the `Audit` class (shared across most entities).
- `OffsetDateTime` is used in `ConfigurationVersion`, `MediaAsset`, and other business-logic related entities.
- The OpenAPI specification defines all timestamps as `format: date-time`, which the code generator maps to `OffsetDateTime`.
- PostgreSQL is the target database, typically using `TIMESTAMP WITH TIME ZONE`.

We need to standardize the use of these types to ensure consistency, prevent mapping errors, and follow best practices for distributed systems.

## Decision Drivers
1. **Determinism**: Workflows (Temporal) require deterministic behavior.
2. **API Compatibility**: Alignment with OpenAPI standards and generated models.
3. **Database Integration**: Efficiency and correctness of storage in PostgreSQL.
4. **Context Preservation**: Whether the original zone offset of the user/client needs to be preserved.
5. **Simplicity**: Reducing the amount of boilerplate mapping code.

## Considered Options

### 1. Standardize on `java.time.Instant` for all Domain Entities
Store all points in time as UTC-normalized moments.
- **Pros**: 
    - Represent a single point on the timeline unambiguously.
    - Naturally aligns with PostgreSQL `TIMESTAMP WITH TIME ZONE` (which stores UTC internally).
    - Most efficient for indexing and comparisons.
    - Encouraged for internal system logic and auditing.
- **Cons**: 
    - Loses the original time zone offset if provided by the client (though usually not needed for system timestamps).
    - Requires mapping to `OffsetDateTime` at the API boundary (OpenAPI default).

### 2. Standardize on `java.time.OffsetDateTime` for all Domain Entities
Store all timestamps with their associated offset.
- **Pros**:
    - Aligns directly with OpenAPI generated models, reducing mapping code.
    - Preserves the offset provided by the client.
- **Cons**:
    - Java `OffsetDateTime` equality includes the offset (e.g., 10:00+01:00 != 09:00Z), which can lead to bugs in logic if not careful.
    - PostgreSQL `TIMESTAMPTZ` does *not* store the offset; it converts to UTC, so the offset is lost anyway upon persistence.

### 3. Hybrid Approach (Historical State)
Use `Instant` for technical auditing and `OffsetDateTime` for business timestamps.
- **Pros**: Technical metadata is clean; business logic can theoretically use offsets.
- **Cons**: Inconsistency leads to developer confusion and redundant `Instant` ↔ `OffsetDateTime` mappers.

## Decision: Standardize on `java.time.Instant` for Domain and `TIMESTAMPTZ` for Database

We will use `java.time.Instant` for all timestamp fields in our JPA domain entities. 

### Justification
1. **Technical Correctness**: In a global system, timestamps should represent a specific moment on the universal timeline. `Instant` is the semantic match for this.
2. **PostgreSQL Alignment**: PostgreSQL's `TIMESTAMP WITH TIME ZONE` does not store the offset. Using `OffsetDateTime` in Java gives a false sense of security that the offset is preserved in the database.
3. **Auditability**: Audit timestamps (created_at, modified_at) are strictly system-generated and should always be UTC.
4. **Temporal Compatibility**: While Temporal handles both, `Instant` is simpler for serialization and deterministic replay logic.
5. **API Boundary**: The transformation from `Instant` to `OffsetDateTime` (UTC) will happen in the MapStruct mappers when converting to/from API models.

## Consequences
- **Mapping**: All MapStruct mappers must include a utility method or use a shared config to convert `Instant` to `OffsetDateTime` (typically using `ZoneOffset.UTC`).
- **Existing Code**: Entities like `ConfigurationVersion` and `MediaAsset` need to be refactored to use `Instant`.
- **Database**: Ensure all columns are defined as `TIMESTAMP WITH TIME ZONE`.
- **JAX-RS**: The `OffsetDateTimeParamConverterProvider` remains useful for API parameters, but values will be converted to `Instant` when passed to the service layer.

## Trade-off Summary

| Feature | Instant | OffsetDateTime | PostgreSQL (TIMESTAMPTZ) |
| :--- | :--- | :--- | :--- |
| **Point in Time** | Yes | Yes | Yes |
| **Offset Preservation** | No | Yes (Java only) | No (Converted to UTC) |
| **Equality Logic** | Timeline-based | Timeline + Offset | Timeline-based |
| **OpenAPI Default** | No | Yes | N/A |
| **Best Practice** | Domain/Internal | External/API | Database |
