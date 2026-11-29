---
sessionId: session-261120-104749-rw8p
---

# Requirements

### Overview & Goals
The objective of this enhancement is to transition `worker-reconditioner` from fragile, untyped manual JSON tree parsing to contract-first, compile-time verified communication with `app-server`. By establishing secure OAuth2 client-credentials authentication against Keycloak and wiring the OpenAPI-generated Java REST client directly into `ReconditionerActivitiesImpl`, the system eliminates runtime schema drift, reduces defect probability, and streamlines ongoing maintenance overhead.

### Scope
- **In Scope**:
  - Keycloak Service Account configuration guidelines for Machine-to-Machine (M2M) communication.
  - Implementation of a resilient OAuth2 token management component in `worker-reconditioner` supporting caching and token refresh before expiry.
  - Configuration of OpenAPI-generated `ApiClient` and `DeviceTypesApi` with dynamic Bearer token injection.
  - Refactoring `ReconditionerActivitiesImpl` to replace manual `readTree` traversal with typed `DeviceTypesApi` calls.
  - Model transformation from OpenAPI DTOs (`nl.saxion.e6.recondition.api.v1.model.ConfigurationVersion`) to Temporal workflow domain records (`WorkflowConfig`).
  - Unit and integration testing for token management, API client invocation, and activity execution.
- **Out of Scope**:
  - Direct modifications to the OpenAPI specification (`reconditioner-api-v1.yaml`).
  - Altering the `app-server` JWT verification logic (`KeycloakJwtUserMapper` / `SecurityIdentityFactory`).
  - Modifying Temporal workflow orchestration logic (`ReconditionerWorkflowImpl`).

### User Stories
- **As a Temporal Worker**, I want to securely authenticate with `app-server` using a valid Keycloak service token so that I can fetch device configurations without authentication rejections.
- **As a System Maintainer**, I want activity HTTP communication to use generated, strongly typed OpenAPI models so that API contract breaking changes are caught immediately at compile time.
- **As a Workflow Engine**, I want configuration payloads cleanly mapped into lightweight, immutable workflow records so that workflow determinism and history replay performance remain optimal.

### Functional Requirements
1. **Machine-to-Machine Authentication**:
   - The worker must authenticate against Keycloak's OpenID Connect token endpoint using the `client_credentials` grant type.
   - Credentials (`KEYCLOAK_AUTH_SERVER_URL`, `KEYCLOAK_REALM`, `KEYCLOAK_CLIENT_ID`, `KEYCLOAK_CLIENT_SECRET`) must be configurable via environment variables or MicroProfile configuration.
2. **Token Lifecycle & Caching**:
   - The worker must cache access tokens in memory and reuse them for subsequent requests until near expiration (e.g. 30-60 seconds before `expires_in`).
   - Expired or invalid tokens must be automatically refreshed upon detection.
3. **Typed API Consumption**:
   - `ReconditionerActivitiesImpl.loadEffectiveConfiguration` must invoke the generated `DeviceTypesApi.getEffectiveConfiguration(deviceTypeId, organizationId)` endpoint.
   - The generated `ApiClient` must automatically attach the current Bearer token in the `Authorization` header for all requests.
4. **Anti-Corruption Layer (ACL) Mapping**:
   - The returned `ConfigurationVersion` OpenAPI model must be mapped into `WorkflowConfig`, `WorkflowSectionConfig`, and `WorkflowRuleConfig` records.
   - Sections must be sorted according to their `sortOrder`.

### Non-Functional Requirements
- **Reliability & Fault Tolerance**: Transient token acquisition or API failures must throw meaningful exceptions to leverage Temporal's activity retry policy.
- **Security**: Client secrets must never be logged or hardcoded.
- **Performance**: In-memory token caching prevents unnecessary HTTP handshakes on every activity execution.
- **Code Quality**: Adhere to project standards (Checkstyle, Spotless Google Java Format, SpotBugs, and minimum 80% JaCoCo coverage).

# Technical Design

### Current Implementation
In `ReconditionerActivitiesImpl.java`:
- The activity manually constructs raw HTTP requests using `ClientBuilder.newClient()` and hardcoded URLs (`String.format("%s/device-types/%d/effective-configuration", ...)`).
- Responses are received as raw JSON strings and manually traversed via `ObjectMapper.readTree(json)` with string keys (`"configurationSections"`, `"sectionDefinition"`, `"rules"`).
- No authentication header is sent, which causes authorization failures when `app-server` enforces Keycloak JWT verification via MicroProfile JWT (`mp.jwt.verify.issuer`).

### Key Decisions
1. **OAuth2 Client Credentials Grant**:
   - *Decision*: Use M2M `client_credentials` grant type in Keycloak with a dedicated service account.
   - *Rationale*: Temporal workers run asynchronously in background processes without user interaction, making client credentials the standard, secure, and robust pattern for automated service authentication.
2. **Dynamic Bearer Token Injection via Client Request Filter**:
   - *Decision*: Attach a Jakarta REST `ClientRequestFilter` (or configure OpenAPI `ApiClient` auth) to inject `Authorization: Bearer <token>` on every request.
   - *Rationale*: Centralizes authentication logic, ensures token validity across all endpoints, and avoids manual header manipulation in business logic.
3. **Separation of API DTOs and Temporal Workflow Records**:
   - *Decision*: Maintain the translation step from OpenAPI `ConfigurationVersion` to `WorkflowConfig` records using MapStruct.
   - *Rationale*: Preserves Temporal workflow determinism, prevents API schema fluctuations from contaminating workflow histories, and ensures payload serialization remains lean and stable.

### Proposed Changes

#### 1. Token Service (`KeycloakTokenService.java`)
- Implements `getAccessToken()` using standard Jakarta REST client to call Keycloak's token endpoint:
  - URL: `${KEYCLOAK_AUTH_SERVER_URL}/realms/${KEYCLOAK_REALM}/protocol/openid-connect/token`
  - Body (form-urlencoded): `grant_type=client_credentials&client_id=...&client_secret=...`
- Caches the token alongside `expiryTime = Instant.now().plusSeconds(expiresIn - bufferSeconds)`.

#### 2. OpenAPI Client Configuration & Producer (`ApiClientProducer.java`)
- Creates and configures `nl.saxion.e6.recondition.api.v1.ApiClient`.
- Sets base path from `APP_SERVER_URL`.
- Registers a `ClientRequestFilter` that retrieves an active token from `KeycloakTokenService` and sets the `Authorization` header.
- Produces `DeviceTypesApi` for injection into activities.

#### 3. Activity Implementation Refactoring (`ReconditionerActivitiesImpl.java`)
- Injects `DeviceTypesApi` and `WorkflowConfigMapper`.
- Replaces `loadEffectiveConfiguration` implementation:
  ```java
  @Override
  public WorkflowConfig loadEffectiveConfiguration(Long deviceTypeId, Long organizationId) {
    if (deviceTypeId == null) {
      throw new IllegalArgumentException("deviceTypeId must not be null");
    }
    try {
      ConfigurationVersion apiModel = deviceTypesApi.getEffectiveConfiguration(deviceTypeId, organizationId);
      return workflowConfigMapper.toWorkflowConfig(apiModel);
    } catch (ApiException e) {
      logger.error("Failed to load effective configuration: HTTP {} - {}", e.getCode(), e.getResponseBody());
      throw new RuntimeException("Error loading configuration: " + e.getMessage(), e);
    }
  }
  ```
- Removes the legacy `parseWorkflowConfig` JSON tree traversal method.

#### 4. Model Mapper (`WorkflowConfigMapper.java`)
- Translates `ConfigurationVersion` OpenAPI DTOs to `WorkflowConfig`, `ConfigurationSection` to `WorkflowSectionConfig`, and `Rule` to `WorkflowRuleConfig`.
- Handles sort order and null safety deterministically.

### Data Models / Contracts
```
+-------------------------------------------------------------+
| OpenAPI DTO: ConfigurationVersion (Generated)               |
+-------------------------------------------------------------+
| - id: Long                                                  |
| - versionNumber: Integer                                    |
| - schemaVersion: String                                     |
| - configurationSections: List<ConfigurationSection>         |
+-------------------------------------------------------------+
                               |
                               v (Mapped by WorkflowConfigMapper)
+-------------------------------------------------------------+
| Temporal Record: WorkflowConfig (common module)             |
+-------------------------------------------------------------+
| - configurationVersionId: Long                              |
| - versionNumber: int                                        |
| - schemaVersion: String                                     |
| - sections: List<WorkflowSectionConfig>                     |
+-------------------------------------------------------------+
```

### Architecture Diagram
```mermaid
graph TD
    subgraph Keycloak [Keycloak IAM Server]
        TokenEndpoint[Token Endpoint: /openid-connect/token]
    end

    subgraph Worker [worker-reconditioner]
        TokenService[KeycloakTokenService]
        ApiClient[OpenAPI ApiClient + AuthFilter]
        DeviceApi[DeviceTypesApi]
        Activities[ReconditionerActivitiesImpl]
        Mapper[WorkflowConfigMapper]
    end

    subgraph AppServer [app-server / WildFly]
        SecurityFilter[MP-JWT / KeycloakJwtUserMapper]
        DeviceResource[DeviceTypesResource]
    end

    subgraph Temporal [Temporal Workflow Engine]
        Workflow[ReconditionerWorkflow]
    end

    TokenService -->|1. Client Credentials Grant| TokenEndpoint
    TokenEndpoint -.->|2. JWT Access Token| TokenService
    Activities -->|3. loadEffectiveConfiguration| DeviceApi
    DeviceApi --> ApiClient
    ApiClient -->|4. Bearer JWT + GET /device-types/{id}/effective-config| SecurityFilter
    SecurityFilter --> DeviceResource
    DeviceResource -.->|5. JSON (ConfigurationVersion)| ApiClient
    ApiClient -.->|6. ConfigurationVersion DTO| DeviceApi
    DeviceApi -.-> Activities
    Activities -->|7. Map DTO to Record| Mapper
    Mapper -.->|8. WorkflowConfig Record| Activities
    Activities -.->|9. Return Record| Workflow
```

### Risks & Mitigations
- **Token Expiry during High Load**:
  - *Risk*: A token expires mid-request causing 401 Unauthorized errors.
  - *Mitigation*: Implement a proactive refresh buffer (e.g. 60 seconds before expiration) in `KeycloakTokenService`.
- **API Spec Mismatch**:
  - *Risk*: Discrepancies between OpenAPI generator client settings and app-server JAX-RS representations.
  - *Mitigation*: Both `app-server` and `worker-reconditioner` generate code from the exact same single source of truth (`reconditioner-api-v1.yaml`).
- **Network / Keycloak Downtime**:
  - *Risk*: Temporary network partitions to Keycloak cause activity failures.
  - *Mitigation*: Leverage Temporal's built-in activity retry policies with exponential backoff.

# Testing

### Validation Approach
Verification focuses on ensuring secure, authenticated communication, robust token lifecycle handling, and accurate mapping from generated OpenAPI DTOs to workflow domain records.

### Key Scenarios
1. **Successful Authenticated Fetch**:
   - Token service acquires a new Bearer token from Keycloak.
   - `DeviceTypesApi` successfully transmits the token in the `Authorization` header.
   - `app-server` returns HTTP 200 with `ConfigurationVersion`.
   - `WorkflowConfigMapper` maps the response into an ordered `WorkflowConfig`.
2. **Token Caching & Proactive Renewal**:
   - Subsequent calls reuse the cached token without issuing new requests to Keycloak.
   - Advancing clock past expiration threshold triggers automatic token renewal.
3. **MapStruct Model Integrity**:
   - All section definitions, rule definitions, and metadata entries map correctly into immutable records with accurate ordering.
4. **Error Handling & Temporal Retries**:
   - HTTP 401/403 errors (e.g., revoked credentials) or 404/500 responses propagate as exceptions for Temporal activity retry handling.

### Test Changes
- **Unit Tests**:
  - `KeycloakTokenServiceTest.java`: Verify OAuth2 token acquisition, JSON deserialization, cache hits, proactive renewal, and error handling.
  - `WorkflowConfigMapperTest.java`: Test complete mapping permutations (nested sections, rules, metadata maps, null safety, sorting).
  - `ReconditionerActivitiesTest.java`: Update to mock `DeviceTypesApi` and `WorkflowConfigMapper`, testing successful loads, null IDs, and `ApiException` scenarios.
- **Static Analysis & Coverage**:
  - Run `./gradlew qualityCheck` across `workers:worker-reconditioner` to ensure Checkstyle, Spotless, SpotBugs, and 80%+ JaCoCo coverage compliance.

# Delivery Steps

### ✓ Step 1: Configure Keycloak Service Account and Client Credentials
A dedicated Keycloak service client is configured with service account roles and token endpoints to authorize the Temporal worker activities.

- Define a Keycloak client (e.g., `worker-reconditioner-client`) in the target realm with `Service Accounts Enabled` (OAuth2 `client_credentials` grant).
- Assign required realm and resource roles (such as reconditioner execution and configuration read permissions) to the service account user.
- Verify token claim generation so that issuer, subject, roles, and organization claims match the format expected by `KeycloakJwtUserMapper` in `app-server`.
- Externalize client credentials (`KEYCLOAK_AUTH_SERVER_URL`, `KEYCLOAK_REALM`, `KEYCLOAK_CLIENT_ID`, `KEYCLOAK_CLIENT_SECRET`) via environment variables and configuration properties.

### ✓ Step 2: Implement OAuth2 Token Management Service
A robust OAuth2 token retrieval and caching service provides valid Bearer tokens with proactive expiry management.

- Implement `KeycloakTokenService` in `worker-reconditioner` using Jakarta REST client to request access tokens from `{keycloak_url}/realms/{realm}/protocol/openid-connect/token`.
- Add thread-safe in-memory caching of the access token, tracking expiration timestamps (`expires_in`) with a safety margin (e.g., 30-60 seconds) to trigger token renewal before expiration.
- Implement error handling and backoff strategies for token retrieval failures to prevent cascading errors across Temporal activities.
- Create unit tests for `KeycloakTokenService` validating token acquisition, caching, renewal, and authentication failure scenarios.

### ✓ Step 3: Configure OpenAPI ApiClient with Dynamic Bearer Authentication
The OpenAPI generated ApiClient is configured with dynamic Bearer token injection and CDI producer integration.

- Configure `ApiClient` and `DeviceTypesApi` instances with the target `APP_SERVER_URL` base path.
- Attach a Jakarta REST `ClientRequestFilter` (or `HttpBearerAuth` provider) to the `ApiClient` that dynamically attaches `Authorization: Bearer <token>` fetched from `KeycloakTokenService`.
- Create a CDI producer (`ApiClientProducer.java`) in `worker-reconditioner` to inject configured `DeviceTypesApi` instances into activity implementations.
- Ensure proper resource cleanup and connection pooling on the underlying HTTP client.

### ✓ Step 4: Refactor ReconditionerActivitiesImpl and Implement Model Mapping
ReconditionerActivitiesImpl is refactored from raw JSON parsing to strongly-typed OpenAPI client calls with MapStruct mapping.

- Update `ReconditionerActivitiesImpl.java` to inject `DeviceTypesApi` and replace raw `client.target(...)` HTTP execution and `objectMapper.readTree(...)` parsing.
- Call `deviceTypesApi.getEffectiveConfiguration(deviceTypeId, organizationId)` to retrieve the typed `ConfigurationVersion` OpenAPI DTO.
- Implement a dedicated MapStruct mapper `WorkflowConfigMapper.java` to translate OpenAPI models (`ConfigurationVersion`, `ConfigurationSection`, `Rule`) into clean domain records (`WorkflowConfig`, `WorkflowSectionConfig`, `WorkflowRuleConfig`).
- Preserve error handling and logging semantics, translating HTTP client exceptions into appropriate Temporal activity failures.

### ✓ Step 5: Verify End-to-End Activity Execution and Test Coverage
The end-to-end communication, authentication filter, and activity execution are verified with comprehensive unit and integration tests.

- Update `ReconditionerActivitiesTest.java` with mock `DeviceTypesApi` and mapper validations to verify successful mapping and error propagation.
- Add integration tests validating HTTP header decoration and Bearer token propagation with mock HTTP servers.
- Verify Temporal workflow execution with `TestWorkflowEnvironment` ensuring deterministic replay and state compatibility with the new mapping layer.
- Execute `./gradlew qualityCheck` to verify code formatting, Checkstyle, SpotBugs, and 80%+ JaCoCo test coverage.