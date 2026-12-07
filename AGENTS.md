# Reconditioning Assistant - AI Assistant Guide

## Overview

The Reconditioning Assistant supports guided device reconditioning. It combines a Jakarta EE backend with a React frontend; application services manage jobs and persist their state in PostgreSQL. See [README.md](README.md) for deployment prerequisites and [DEVELOPERS.md](DEVELOPERS.md) for development details.

## Tech Stack

- Java 21, Jakarta EE 11, WildFly 40 and Gradle 9.5.1 (Groovy DSL).
- PostgreSQL 17, JPA/Hibernate and Flyway migrations.
- Jakarta REST, CDI, MicroProfile Config and JWT, and Jackson.
- OpenAPI-generated API interfaces and models; MapStruct mappings.
- React, TypeScript, Vite and Vitest for the frontend.
- JUnit 5, Mockito, Weld and H2 for backend testing; some database tests use PostgreSQL.
- Spotless, Checkstyle, SpotBugs and JaCoCo for Java quality checks.

## Project Structure

```text
ReconditioningAssistant/
├── app-server/
│   ├── build.gradle
│   └── src/
│       ├── main/
│       │   ├── api-spec/                 # OpenAPI specification
│       │   ├── java/nl/saxion/e6/recondition/
│       │   │   ├── resource/             # REST resource implementations
│       │   │   ├── service/              # Application and business services
│       │   │   ├── repository/           # JPA data access
│       │   │   ├── domain/               # Entities, projections and domain types
│       │   │   ├── mapping/              # API/domain mappings
│       │   │   ├── config/               # CDI and REST configuration
│       │   │   ├── security/             # Identity and authorization support
│       │   │   ├── jaxrs/                # REST providers and exception mappers
│       │   │   └── migration/            # Persistence bootstrap
│       │   ├── resources/                # Flyway migrations and configuration
│       │   └── webapp/WEB-INF/           # WildFly deployment configuration
│       └── test/                         # Backend tests and test resources
├── app-frontend/
│   ├── src/                              # React application and tests
│   ├── public/                           # Static assets and translations
│   ├── package.json
│   └── build.gradle
├── config/                               # Java quality tool configuration
├── data/                                 # Project data
├── docs/                                 # Requirements, design and guides
├── development-plan.md
├── tasks.md
├── build.gradle                          # Root build and quality tasks
├── settings.gradle                       # Gradle modules
├── README.md
├── DEVELOPERS.md
└── AGENTS.md
```

Generated sources and build outputs belong under module build directories; do not edit generated code directly. The backend OpenAPI specification is `app-server/src/main/api-spec/reconditioner-api-v1.yaml`.

## Requirements and Design Authority

- Consult [the design index](docs/design/index.md) and [the requirements index](docs/requirements/index.md) first for 
  each document's scope and status. Use authoritative documents only within their stated scope; proposed and 
  review-pending material is not an approved requirement. The target of the development is a Minimal Viable Product.
- [The workflow model](docs/design/workflow-model.md) is authoritative for workflow behavior. Do not infer unspecified behavior from the historical workflow model or other superseded designs.
- When requirements conflict or authoritative behavior is unspecified, flag the issue and ask for clarification instead of combining incompatible documents or assuming a resolution.
- `development-plan.md` describes sequencing and `tasks.md` tracks work; neither independently defines product requirements. Existing user stories and checklist entries may conflict with the new workflow model and require reconciliation.

## Layered Architecture

The usual request path is **Resource → Service → Repository**:

1. **Resource** (`resource/`): implement the REST contract, handle HTTP-specific concerns, authorization and request/response mapping, and delegate application operations to services. Keep business and persistence logic out of resources.
2. **Service** (`service/`): coordinate application operations, enforce business rules and authorization, and manage transactional boundaries. Services are CDI beans and use repositories for persistence.
3. **Repository** (`repository/`): encapsulate JPA queries and entity persistence using `EntityManager`; expose data access operations to services rather than HTTP endpoints.

Keep database access in table-focused DAOs in `repository/`, consolidating each table's queries there instead of accessing the database directly from services. Services retain business rules and transaction boundaries.

Domain entities and projections live in `domain/`; MapStruct mappers in `mapping/` translate between domain objects and API models. For example, `OrganizationService` validates and coordinates organization operations through `OrganizationDao`. Follow existing patterns for exceptions, transactions and security; exception mappers in `jaxrs/` translate failures to HTTP responses.

## Development Standards

- Follow the existing package and code style; prefer records for suitable immutable data carriers, and use JPA entities for persisted domain objects.
- Update the OpenAPI specification when changing the API contract, then regenerate rather than hand-editing generated interfaces or models.
- Add or update Flyway migrations for schema changes. Preserve existing migration history and review deployment implications.
- During development, the database is cleaned and recreated at startup. As long as `MigratingPersistenceProvider` calls `flyway.clean()`, `V000__baseline.sql` may be modified. Existing Flyway migration files may be edited directly; do not create new migrations solely for backward compatibility unless explicitly requested.
- Keep authentication and authorization consistent across backend and frontend. Do not rely on frontend checks as the security boundary.
- Test success and failure cases at the appropriate layer: mock collaborators in unit tests and use database-backed tests where persistence or transactions matter. Frontend tests use Vitest.
- For PostgreSQL tests, use an existing disposable, isolated test server when available; otherwise provision one (for example, using Docker) and clean up resources you created afterward. See [DEVELOPERS.md](DEVELOPERS.md#postgresql-and-wildfly-migration-verification) for configuration: `app-server/.env.local` overrides the corresponding environment variables. Never use a development or production server; report any infrastructure blocker or skipped tests.
- Trust WildFly, Weld, PostgreSQL and their standard integration; do not require repeated tests of their internals. Test application behavior and integration at an appropriate level, and use deployed tests when a specific application or deployment risk warrants them.
- Use Google Java Format and the existing Checkstyle and SpotBugs configuration. The root build defines an 80% per-class JaCoCo verification rule; consult the build configuration for task scope.
- During development there is no need for backward compatibility unless explicitly requested. There is no legacy code to maintain.

## Common Commands

Use the Gradle wrapper (`gradlew.bat` on Windows):

```text
./gradlew :app-server:war
./gradlew :app-server:test
./gradlew :app-frontend:npmTest
./gradlew :app-frontend:npmBuild
./gradlew spotlessCheck checkstyleMain checkstyleTest spotbugsMain
./gradlew qualityCheck
```

See [DEVELOPERS.md](DEVELOPERS.md) for targeted tests and tooling, and [README.md](README.md) for database, identity provider and deployment configuration.

## Development Plan and Tasks

- Maintain the root `tasks.md` checklist: mark completed tasks `[x]`.
- Keep phases intact and add tasks when needed.
- Link every new or modified task to a user story and plan item, using the existing formatting.
- 
## Addressing Safety

- Safety and domain experts validate hazards, handling instructions and acceptance criteria. These experts will assist 
  the supervisor in production environment. There are no safety concerns to address during MVP development. 
- Do not routinely remind the user about safety expert review during MVP development. Safety expert review is required before pilot or production deployment; mention it when discussing deployment readiness or a specific immediate safety concern.
