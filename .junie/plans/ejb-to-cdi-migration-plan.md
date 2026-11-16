---
sessionId: session-261106-105727-wd5z
---

# Requirements

### Overview & Goals
The objective is to replace stateless session beans (`@Stateless` EJBs) with a pure Jakarta Contexts and Dependency Injection (CDI) solution across the application server (`app-server` module). The project currently utilizes stateless session beans in `ConfigurationService` and `UserService` primarily for declarative transaction boundaries, while no advanced EJB features (such as remote RMI interfaces, asynchronous methods with EJB thread pools, timer services, or message-driven beans) are used or required.

Migrating to CDI with `@ApplicationScoped` and `@Transactional` simplifies bean lifecycle management, eliminates redundant container proxying, aligns the service layer with existing CDI components (repositories, mappers, resources), and unifies exception handling and security with standard Jakarta EE 11 APIs.

### Scope
- **In Scope**:
  - Comprehensive trade-off analysis comparing Jakarta EJB (`@Stateless`) vs. Jakarta CDI (`@ApplicationScoped` + `@Transactional`).
  - Migration of `ConfigurationService` and `UserService` from `@Stateless` to CDI `@ApplicationScoped` with `@Transactional`.
  - Refactoring security context in `UserService` from EJB `SessionContext` to Jakarta EE `SecurityContext`.
  - Decoupling `BusinessException` from `jakarta.ejb.ApplicationException`.
  - Replacing `EJBExceptionMapper` with `TransactionalExceptionMapper` in JAX-RS provider configuration (`RestApplication`).
  - Unit and integration testing verification.
  - Updating task checklist (`tasks.md`) following the project guidelines.
- **Out of Scope**:
  - Modifying domain entity models or JPA mapping logic.
  - Changing Temporal workflow or activity implementations.
  - Altering OpenAPI generator configurations or REST API contracts.

### User Stories
- **As a Backend Developer**, I want the service layer to use standard CDI beans and declarative transactions so that the architecture remains unified, lightweight, and easy to test without EJB container overhead.
- **As a System Maintainer**, I want exceptions and security contexts to adhere to standard Jakarta EE 11 specifications so that error handling and authentication checks are consistent across all REST endpoints.

### Functional Requirements
1. **CDI Lifecycle Management**: Services (`ConfigurationService`, `UserService`) must be managed as CDI beans (`@ApplicationScoped`).
2. **Transaction Demarcation**: Data-modifying and read operations must execute within transactional boundaries using `@Transactional` (`jakarta.transaction.Transactional`).
3. **Security Context**: Security and caller role inspections must utilize `jakarta.security.enterprise.SecurityContext` / `SecurityIdentity`.
4. **Exception Handling**: JAX-RS exception mapping must handle JTA `TransactionalException` and unwrapped business exceptions without relying on `jakarta.ejb.EJBException`.
5. **Quality & Test Compliance**: All unit and integration tests must pass, maintaining at least 80% code coverage.

# Technical Design

### Trade-Off Analysis: EJB vs. CDI in Jakarta EE 11 / WildFly 40

| Evaluation Aspect | Jakarta EJB (`@Stateless`) | Jakarta CDI (`@ApplicationScoped` + `@Transactional`) | Project Impact & Recommendation |
|---|---|---|---|
| **Architectural Model** | Separate legacy EJB component model with instance pooling and heavy proxy overhead. | Unified Jakarta EE CDI component model, consistent across DAOs, Mappers, and REST Resources. | **CDI Wins**: Simplifies the stack and eliminates the impedance mismatch between EJB and CDI. |
| **Transaction Management** | Implicit Container-Managed Transactions (CMT), defaulting to `REQUIRED`. | Explicit `@Transactional` annotation (JTA 2.0 / Jakarta Transactions). | **CDI Wins**: Gives clear, readable control over method/class transaction semantics without EJB baggage. |
| **Security Propagation** | `@Resource SessionContext` for caller principal/roles. | `@Inject SecurityContext` (Jakarta Security 3.0 / MicroProfile JWT). | **CDI Wins**: Standardizes security injection via CDI; already used in `UsersResource.java`. |
| **Exception Handling** | Wraps runtime failures in `EJBException`; requires `@ApplicationException` for checked rollback. | Standard Java exceptions thrown directly or wrapped in `TransactionalException` on commit failure; `@Transactional(rollbackOn=...)` controls rollback. | **CDI Wins**: Cleaner JAX-RS exception mapping without unwinding layers of `EJBException`. |
| **Testing & Mocking** | Requires EJB container mocks or full integration environment. | Plain unit testing with Mockito or lightweight CDI test harness (`weld-junit5`). | **CDI Wins**: Faster execution and cleaner unit test suites. |
| **Advanced Features** | Remote RMI, `@Asynchronous`, EJB Timer Service, MDBs. | ManagedExecutorService, CDI Events, Interceptors. | **Neutral/CDI Wins**: Project does not use any EJB-specific features; Temporal handles orchestration and background execution. |

### Current Implementation
- `ConfigurationService.java` (`app-server/src/main/java/nl/saxion/e6/recondition/service/ConfigurationService.java`): Annotated with `@Stateless` and `@Logging`.
- `UserService.java` (`app-server/src/main/java/nl/saxion/e6/recondition/service/UserService.java`): Annotated with `@Stateless`, `@Logging`, and `@Resource protected SessionContext sessionContext;`.
- `BusinessException.java` (`app-server/src/main/java/nl/saxion/e6/recondition/exceptions/BusinessException.java`): Annotated with `@ApplicationException(rollback = true)`.
- `EJBExceptionMapper.java` (`app-server/src/main/java/nl/saxion/e6/recondition/jaxrs/EJBExceptionMapper.java`): JAX-RS Provider mapping `jakarta.ejb.EJBException`.
- `RestApplication.java` (`app-server/src/main/java/nl/saxion/e6/recondition/config/RestApplication.java`): Registers `EJBExceptionMapper.class`.

### Proposed Changes

#### 1. Service Layer Migration
- Replace `@Stateless` with `@ApplicationScoped` and `@Transactional` on:
  - `nl.saxion.e6.recondition.service.ConfigurationService`
  - `nl.saxion.e6.recondition.service.UserService`
- In `UserService`, remove `@Resource protected SessionContext sessionContext` and replace with:
  ```java
  @Inject private SecurityContext securityContext;
  @Inject private SecurityIdentity securityIdentity;
  ```

#### 2. Exception Model & Mapping Refactoring
- In `BusinessException.java`, remove `@ApplicationException(rollback = true)` and its `jakarta.ejb.ApplicationException` import.
- In `EJBExceptionMapper.java`, replace with `TransactionalExceptionMapper.java`:
  ```java
  @Provider
  public class TransactionalExceptionMapper implements ExceptionMapper<TransactionalException> {
    @Override
    public Response toResponse(TransactionalException e) {
      Throwable cause = e.getCause() != null ? e.getCause() : e;
      // Handle OptimisticLockException -> HTTP 409, WebApplicationException, ConstraintViolationException, etc.
      ...
    }
  }
  ```
- In `RestApplication.java`, replace `resources.add(EJBExceptionMapper.class);` with `resources.add(TransactionalExceptionMapper.class);`.

### Architecture Diagram

```mermaid
graph TD
    A[JAX-RS Resources: UsersResource / DevicesResource] -->|@Inject| B[CDI Services: UserService / ConfigurationService]
    B -->|@Transactional| C[Jakarta JTA Transaction Interceptor]
    B -->|@Inject| D[CDI DAOs: UserDao / ConfigurationVersionDao]
    B -->|@Inject| E[Jakarta SecurityContext / SecurityIdentity]
    D -->|@Inject EntityManager| F[JPA / Hibernate / PostgreSQL]
    A -.->|Handles Errors| G[TransactionalExceptionMapper / BusinessExceptionMapper]
```

### Risks & Mitigations
- **Transaction Propagation**: Without `@Stateless`, transactions are not automatic unless `@Transactional` is present.
  - *Mitigation*: Annotate the service classes with `@Transactional` (or specific methods with `@Transactional(TxType.REQUIRED)` / `@Transactional(TxType.SUPPORTS)`) and verify with tests.
- **Exception Rollback**: JTA `@Transactional` by default rolls back on `RuntimeException` and `Error`, but not checked exceptions unless configured.
  - *Mitigation*: Ensure `@Transactional(rollbackOn = {BusinessException.class, Exception.class})` is declared where checked exceptions require rollback.

# Testing

### Validation Approach
Verification involves a combination of unit tests for service behavior, Mockito-based tests for JAX-RS resources, and container integration tests.

### Key Scenarios
1. **Configuration Resolution**:
   - Verify `ConfigurationServiceTest.java` passes without EJB container dependencies.
   - Test `getEffectiveConfigurationPayload` for cached and uncached retrieval.
   - Verify configuration section merging strategies (`INHERIT`, `REPLACE`, `MERGE`, `APPEND`, `LOCKED`).
2. **User Management & Security Context**:
   - Verify `UserService` creates, retrieves, and updates users under CDI injection.
   - Verify role and identity inspection using `@Inject SecurityContext`.
3. **Transaction Rollback & Exception Mapping**:
   - Verify throwing a `BusinessException` or `ConstraintViolationException` inside a transactional method properly triggers rollback and produces the expected JAX-RS JSON error response (`ErrorResponse`).
   - Verify `TransactionalExceptionMapper` correctly unwinds and handles `OptimisticLockException` (HTTP 409 Conflict) and `SecurityException` (HTTP 403 Forbidden).

### Test Suite Execution
- Run unit tests: `./gradlew test`
- Run code quality validation: `./gradlew spotlessCheck checkstyleMain spotbugsMain`

# Checklist Guidelines

### Guidelines for Managing `tasks.md`

When executing this plan or adding new tasks to the project, adhere to the following checklist guidelines:

1. **Marking Completion**:
   - Mark tasks with `[x]` as soon as the implementation and verification are complete.
   - Do not mark tasks as completed if quality checks (`spotlessCheck`, `checkstyleMain`, `spotbugsMain`) or tests fail.

2. **Phase & Iteration Integrity**:
   - Keep existing iterations and phases intact (e.g., `Iteration 1: Walking Skeleton`, `Iteration 2: Core Persistence`, etc.).
   - Add new migration tasks under the appropriate iteration/phase without removing completed legacy tasks.

3. **Traceability Links**:
   - Every new or modified task must stay linked to a specific plan item (e.g., `[DP 2.2]`) and User Story (e.g., `[US-11.2]`).
   - Follow the naming format: `- [ ] **Task X.Y.Z: Task Title**` with sub-bullets for technical details and links.

4. **Style Consistency**:
   - Maintain 2-space indentation and standard Markdown formatting matching existing entries in `tasks.md`.

# Delivery Steps

### ✓ Step 1: Migrate Business Services from @Stateless EJB to CDI @ApplicationScoped with @Transactional
Establish the CDI service paradigm and replace `@Stateless` EJB annotations in business services.

- Refactor `ConfigurationService.java`:
  - Remove `@Stateless` import and annotation (`jakarta.ejb.Stateless`).
  - Add `@ApplicationScoped` (`jakarta.enterprise.context.ApplicationScoped`) and `@Transactional` (`jakarta.transaction.Transactional`).
  - Verify that dependencies injected with `@Inject` (e.g., `ObjectMapper`, `Validator`, `ConfigurationVersionDao`, `ConfigurationPayloadDao`) resolve smoothly under the CDI container.
- Refactor `UserService.java`:
  - Remove `@Stateless` and `@Resource protected SessionContext sessionContext`.
  - Add `@ApplicationScoped` and `@Transactional`.
  - Replace EJB `SessionContext` with `@Inject SecurityContext securityContext` (`jakarta.security.enterprise.SecurityContext`) or `SecurityIdentity` for caller principal and role inspection.
- Execute service unit tests (`ConfigurationServiceTest.java`) to ensure mocking and invocation behavior remain intact.

### ✓ Step 2: Refactor Exception Model and JAX-RS Exception Mappers
Decouple exception classes and JAX-RS exception mappers from EJB-specific types.

- Update `BusinessException.java`:
  - Remove `jakarta.ejb.ApplicationException` import and the `@ApplicationException(rollback = true)` annotation.
  - Define declarative rollback behavior via `@Transactional(rollbackOn = BusinessException.class)` where required.
- Refactor/Replace `EJBExceptionMapper.java`:
  - Introduce `TransactionalExceptionMapper.java` (implementing `ExceptionMapper<TransactionalException>`) to extract root causes such as `OptimisticLockException` or `ConstraintViolationException` and map them to HTTP 409 Conflict / 400 Bad Request / 500 Internal Server Error.
  - Remove or retire `EJBExceptionMapper.java`.
- Update `RestApplication.java`:
  - Replace `resources.add(EJBExceptionMapper.class)` with `resources.add(TransactionalExceptionMapper.class)`.
- Verify JAX-RS response handling and test with `DeviceTypesResourceTest.java` and API integration tests.

### ✓ Step 3: Validation, Testing, and Task Checklist Documentation
Validate the migrated CDI beans with test suites and update task tracking documentation according to guidelines.

- Run full test suite:
  - Run `./gradlew test` to validate unit tests across all modules.
  - Run `./gradlew checkstyleMain spotbugsMain` to ensure code quality standards are satisfied.
- Update `tasks.md` (or `docs/tasks.md`):
  - Document the CDI migration tasks linked to architectural plan items and user stories.
  - Ensure task checklist instructions (marking `[x]`, keeping phases intact, linking to US/DP) are recorded.