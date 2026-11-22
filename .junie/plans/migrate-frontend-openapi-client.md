---
sessionId: session-261120-223903-1nz6
---

# Requirements

### Scope
Replace handwritten app-server Axios and fetch requests with generated OpenAPI operations, called directly by frontend consumers. Preserve existing job mock fallback behavior and local category presets. Leave the unrelated service-hub API unchanged.

Align the landing UI with actual server contracts rather than inventing missing fields or sending unsupported parameters. Preserve Keycloak token refresh and error behavior.

# Technical Design

### Approach
`app-frontend/build.gradle` generates a `typescript-axios` client from `app-server/src/main/api-spec/reconditioner-api-v1.yaml`. Configure generated API instances with the existing authenticated Axios transport from `services/api.ts`; normalize the configured backend origin and `/api/v1` exactly once, retain the two existing environment variables' use cases and document precedence. Do not edit generated files.

Use `getUser('me')` directly: `UsersResource.getUser` already recognizes `me`. Replace the app-server part of `api.service.ts` while preserving its status message; retain its service-hub fetch. Use generated response `.data` and preserve HTTP error status handling.

In `pages/landing/LandingPage.tsx` and its components, call generated dashboard, jobs and device-type operations directly. Move the current stateful mock implementation into an explicitly named fallback helper, invoked on failed requests as today, including mutation behavior; do not make it the primary client interface. Update local display types and fixtures to use generated models where applicable.

The jobs API returns a paginated list and has `includeClosed`, not a status query: retrieve enough pages and filter locally by actual generated status values for active and completed queues. Intake must obtain a real device type ID through generated search and submit `deviceTypeId` and `deviceIdentifier`; handle its returned `StepAction` rather than assuming a fabricated intake response. Map escalation inputs to `EscalationResolution`, use generated decision values, and handle its real response. Display unavailable fields honestly; do not synthesize server data. Correct invalid OpenAPI schema declarations or server/spec discrepancies encountered during generation, without changing unrelated endpoints.

### Files
- Update `app-frontend/src/services/api.ts`, `api.service.ts`, `jobs.service.ts`, `models/landing.ts`, landing page and affected components; add a focused mock fallback module if needed.
- Update affected frontend tests and configuration documentation; adjust the OpenAPI specification and server only where a verified contract defect blocks generation or correct behavior.

### Architecture
```mermaid
graph LR
 UI[Frontend consumers] --> Client[Generated API client]
 Client --> Transport[Authenticated Axios transport]
 Transport --> Server[App server]
 UI --> Fallback[Mock fallback on failure]
```

# Testing

### Validation
Use Vitest mocks to cover generated calls, response payloads, pagination, status filtering, intake and escalation payloads, and both successful and failed mock fallback paths. Verify `/users/me`, refreshed bearer tokens, API base URL joining, and HTTP error messages. Update existing landing and authentication tests. Run frontend generation, build, lint and tests through the existing Gradle tasks; run relevant server tests if its contract changes.

# Delivery Steps

###   Step 1: Configure authenticated generated client
Frontend consumers can invoke generated app-server operations with the existing authentication behavior.
- Configure generated client instances using the existing Axios transport and normalized base URL.
- Migrate current-user calls in `api.ts` and `api.service.ts` to `getUser('me')`.
- Test token refresh, URL composition, user responses and error reporting.

###   Step 2: Migrate dashboard and queue reads
The landing page reads KPI, job and escalation data through generated operations and retains mock fallbacks.
- Replace handwritten app-server fetches with direct generated calls.
- Handle pagination, closed-job filtering and generated models; retain local presets and stateful fallback data.
- Update landing components and test real responses, filtering and failure fallbacks.

###   Step 3: Migrate intake and escalation actions
Intake and escalation actions use generated request and response contracts.
- Add device-type selection backed by generated search and submit valid intake data.
- Use generated escalation decisions and payloads; retain fallback mutations when requests fail.
- Update affected fixtures and tests, correct verified blocking specification defects, and run frontend generation, build, lint and tests.