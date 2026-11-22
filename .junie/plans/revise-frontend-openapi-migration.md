---
sessionId: session-261122-142157-1t83
---

# Requirements

### Scope
Revise the existing migration plan to use generated app-server operations behind the existing service facade. Preserve Keycloak refresh, service-hub behavior, local category presets, and stateful job mock fallbacks, including mutations. Align landing UI and requests with real server contracts rather than fabricated fields.

This proposal is for approval; do not implement the migration until the user explicitly authorizes it.

# Technical Design

### Current state and corrections
- `app-frontend/build.gradle` already generates a `typescript-axios` client from `app-server/src/main/api-spec/reconditioner-api-v1.yaml`; generated files are build outputs.
- `LandingPage.tsx` calls `jobs.service.ts`, which currently uses handwritten fetches and maintains fallback state. `api.ts` provides the Keycloak-refreshing Axios instance; `api.service.ts` also has an unrelated service-hub fetch.
- Contrary to the attached plan, the current spec exposes `status`, `executionStatus`, and `executionState`, not `includeClosed`. `JobService.listJobs` interprets `offset` as a page index despite the spec's ambiguous wording. Empty escalation lists may fail because `listJobs` returns null data and `listEscalations` streams it.

### Approach
Configure generated API instances with the authenticated Axios transport and normalize the backend origin and `/api/v1` once. Preserve and document the intended precedence of `VITE_BACKEND_API_URL` and `VITE_API_BASE_URL`; verify proxy and absolute URL behavior. Migrate both current-user paths to generated `getUser('me')`, preserving HTTP status messages and the service-hub call.

Keep `JobsService` as the facade: it invokes generated operations, unwraps response data, maps contracts to UI needs, and owns fallback decisions. Preserve mock state in that service or a focused helper. Use supported server filters and paginate according to verified server behavior; apply any remaining filtering locally using actual generated statuses. Handle nullable or empty pages and avoid fabricating unavailable fields. Verify ordering before calling results recent.

Use generated device-type search for a real numeric ID, and submit `StartJobRequest` with `deviceTypeId` and `deviceIdentifier`. Map escalation controls to generated `EscalationResolution` (`decision`, `justificationText`, optional numeric `supervisorId`); consume `StepAction` from both mutations. Preserve fallback mutation behavior without pretending that fabricated IDs are real server device types. Correct specification or server defects only when verified to block the migration, including the empty escalation case if reproduced.

### Files
- Update `app-frontend/src/services/api.ts`, `api.service.ts`, `jobs.service.ts`, `models/landing.ts`, `pages/landing/LandingPage.tsx`, relevant landing components, tests, and configuration documentation; add a fallback helper only if useful.
- Modify `app-server/src/main/api-spec/reconditioner-api-v1.yaml` or server implementation/tests only for verified blocking contract defects.
- When maintaining the project checklist, use the existing root `tasks.md`: mark completed tasks `[x]`, retain phases, link new or changed tasks to a user story and plan item, and follow existing formatting. The requested `docs/tasks.md` is not present.

### Architecture
```mermaid
graph LR
 UI[Landing UI] --> Facade[JobsService]
 Facade --> Client[Generated client]
 Facade --> Fallback[Stateful mock fallback]
 Client --> Transport[Authenticated Axios]
 Transport --> Server[App server]
```

# Testing

### Validation
Update `jobs.service.test.ts`, `LandingPage.test.tsx`, and authentication-related tests to cover generated payloads and responses, supported filters, pagination including empty and multiple pages, fallback reads and mutations, device selection, and escalation decisions. Verify refreshed bearer tokens, `/users/me`, URL joining, HTTP status errors, and unchanged service-hub behavior. Run `./gradlew.bat :app-frontend:openApiGenerate :app-frontend:npmBuild :app-frontend:npmLint :app-frontend:npmTest`; run relevant server tests if server contracts change.

# Delivery Steps

### ✓ Step 1: Configure authenticated generated clients
Generated app-server clients share the existing authenticated transport.
- Configure generated API instances and normalize base URLs without duplicating `/api/v1`.
- Migrate current-user calls in `api.ts` and `api.service.ts`, preserving service-hub behavior and error messages.
- Test token refresh, URL composition, user responses, and errors; document environment-variable precedence.

### ✓ Step 2: Migrate dashboard and queue reads through JobsService
Landing data is served by generated operations with preserved stateful fallback reads.
- Replace handwritten app-server requests in `jobs.service.ts` with generated dashboard and queue calls.
- Use supported filters, verify page-index behavior, handle pagination and empty data, and align landing models and components with actual response fields.
- Preserve local category presets and fallback state; test real responses, filtering, pagination, and failed requests.
- Reproduce and correct any blocking empty-escalation or pagination contract defects with relevant server tests.

### ✓ Step 3: Migrate intake and escalation actions
Intake and escalation use generated contracts while preserving fallback mutations.
- Add generated device-type search and submit a selected real ID and device identifier.
- Map escalation decisions and justification to the generated request and handle returned `StepAction` for both mutations.
- Update affected landing components, fixtures, and tests for success and fallback paths.
- Run frontend generation, build, lint, and tests; update the root checklist consistently if maintenance is needed.