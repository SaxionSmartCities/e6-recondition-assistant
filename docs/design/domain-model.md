# Domain Model

> **Status: Needs review.** See the [design index](index.md) before relying on this document.

This document provides visual representations of the domain model using PlantUML. To maintain readability, the model is split into several targeted views.

## Targeted Views

### Configuration Management
Focuses on the lifecycle of configuration sets, versions, sections, and their associated media assets.

![Configuration Management View](domain-config-view.puml)

### IAM & Rules
Focuses on Identity and Access Management (Organizations, Users) and the definition of global Rules and Approval policies.

![IAM & Rules View](domain-iam-rules-view.puml)

### Audit & Auditable
Focuses on the auditing infrastructure and the entities that track modification metadata.

![Audit & Auditable View](domain-audit-view.puml)

---

## Full Domain Model
The complete diagram containing all entities and relationships.

![Full Domain Model](domain-model.puml)

## Overview

The diagrams above represent the JPA entities, their interfaces, and their relationships within the `nl.saxion.e6.recondition.domain.entity` package. Dashboard read models reside in `nl.saxion.e6.recondition.domain.projection`; shared enums remain in `nl.saxion.e6.recondition.domain`.

### Core Interfaces & Base Classes

- **Identifiable<ID>**: Base interface for all entities ensuring they have a unique identifier.
- **Auditable**: Interface for entities that track creation and modification metadata via the `Audit` class.
- **AbstractIdentifiable<PK>**: Abstract base class providing common implementation for `Identifiable` entities.

### Key Entities

- **Organization**: Represents the top-level entity for multi-tenancy.
- **User**: Application users with assigned roles.
- **ConfigurationSet**: Groups configuration versions for a specific device family and organization.
- **ConfigurationVersion**: A specific version of a configuration set, linking to shared rule definitions via join entities.
- **Rule Definitions**: (`Rule`) Reusable rule content stored in a shared repository.
- **ConfigurationPayload**: The actual JSON payload for a version.
- **MediaAsset**: Reusable media resources (images/videos).
