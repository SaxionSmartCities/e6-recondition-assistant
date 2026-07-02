# Architectural Decision Records (ADRs)

This folder contains the Architectural Decision Records for the Reconditioning Assistant project. ADRs document significant architectural decisions, their context, and the reasoning behind them.

## 📝 ADR Index

- **[ADR - Configuration Management and Data Model](ADR%20-%20Configuration%20Management%20and%20Data%20Model.md)**: Decisions regarding how device configurations are versioned and managed.
- **[ADR - Timestamp Type Standardization](ADR%20-%20Timestamp%20Type%20Standardization.md)**: Trade-off between `Instant` and `OffsetDateTime` for domain models and persistence.
- **[ADR - Inclusion of Workflow Management Framework](ADR%20-%20Inclusion%20of%20Workflow%20Management%20Framework.md)**: Rationale for choosing Temporal for workflow orchestration.
- **[ADR - Media Reference Association](ADR%20-%20Media%20Reference%20Association.md)**: Evaluation of linking media to configuration versions vs. rule definitions.
- **[ADR - Rule Overriding Strategy](ADR%20-%20Rule%20Overriding%20Strategy.md)**: Trade-off analysis for rule association at Version vs. Section level.

---
[Return to main documentation index](../index.md)
