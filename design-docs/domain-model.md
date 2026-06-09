# Domain Model

This document provides a visual representation of the domain model using PlantUML.

![Domain Model](./domain-model.puml)

## Overview

The diagram above represents the JPA entities and their relationships within the `com.example.temporal.domain` package.

### Key Entities

- **Organization**: Represents the top-level entity for multi-tenancy.
- **User**: Application users with assigned roles.
- **ConfigurationSet**: Groups configuration versions for a specific device family and organization.
- **ConfigurationVersion**: A specific version of a configuration set, linking to shared rule definitions via join entities.
- **Rule Definitions**: (`SafetyGateDefinition`, `InspectionPointDefinition`, `ApprovedActionDefinition`) Reusable rule content stored in a shared repository.
- **ConfigurationPayload**: The actual JSON payload for a version.
- **MediaAsset**: Reusable media resources (images/videos).
