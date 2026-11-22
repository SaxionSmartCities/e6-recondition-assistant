---
sessionId: session-261120-222528-m41i
---

# Requirements

### Goal
Make the generated `app-frontend` OpenAPI client send the current Keycloak access token on secured `app-server` requests, including after token refresh.

### Scope
- Configure generated bearer authentication without editing generated files.
- Connect the existing `whoAmI` helper to the configured client as a concrete integration point. It currently has no discovered callers, so this alone does not change a visible screen.
- Preserve public OpenAPI operations and the existing Vite proxy/direct backend URL behavior.
- Leave the separate handwritten `jobs.service.ts` and `api.service.ts` requests and their mock fallbacks unchanged; migrating those flows is a separate task.
- The checklist instructions already exist in root `tasks.md`; preserve them and link any new or modified checklist items to the relevant user story and development-plan item.

# Technical Design

### Current implementation
- The attached generated `DefaultApi` marks secured operations as `Bearer-only` but never invokes `setBearerAuthToObject`; supplying `Configuration.accessToken` alone currently has no effect.
- `app-server/src/main/api-spec/reconditioner-api-v1.yaml` defines `Bearer-only` as `openIdConnect`, with public device operations overriding security via `security: []`. The same specification generates frontend and Java server code.
- `app-frontend/src/services/api.ts` has a separate Axios interceptor that refreshes Keycloak tokens, but the generated client is not currently instantiated by frontend services. `AuthProvider.tsx` initializes Keycloak and handles token expiration.

### Design
- Change the shared `Bearer-only` scheme to OpenAPI HTTP bearer (`type: http`, `scheme: bearer`, `bearerFormat: JWT`), retaining the existing global security reference and public overrides. Preserve the discovery URL as a separate documented OpenID Connect scheme so its metadata remains available. Regenerate and verify the actual emitted TypeScript invokes the bearer helper only for secured operations; check Java server generation for compatibility.
- Add `app-frontend/src/services/openapi.ts` exporting one configured `DefaultApi`. Supply `Configuration.accessToken` as an async callback that verifies Keycloak is authenticated, awaits `keycloak.updateToken(30)`, then returns the latest nonempty token. Reject secured requests on missing authentication, missing token, or refresh failure; never log tokens or persist them separately.
- Give this client its own Axios instance without the existing authorization interceptor or an Axios `baseURL`, preventing duplicate authentication and avoiding the generated `createRequestFunction` behavior that omits `Configuration.basePath` when `axios.defaults.baseURL` is set. Set `basePath` to the normalized `VITE_API_BASE_URL` origin/prefix plus `/api/v1`; an empty setting uses the existing relative Vite proxy route. Document that the variable excludes `/api/v1`.
- Change `whoAmI` in `app-frontend/src/services/api.ts` to call `DefaultApi.getUser('me')`, preserving its `Promise<User>` result and existing response unwrapping. Keep the existing Axios instance for any remaining consumers.
- Document client usage and the shared-spec security change in the frontend documentation, noting that Swagger/OpenAPI consumers must supply an access token and may use the separate discovery metadata.

### Request flow
```mermaid
graph LR
  Spec[OpenAPI bearer scheme] --> Client[Generated DefaultApi]
  Keycloak --> Provider[Async token provider]
  Provider --> Client
  Client --> Axios[Dedicated Axios instance]
  Axios --> Server[App server]
```

### Risks
The shared security-scheme change can alter generated server annotations or external OpenAPI consumer behavior; compare generation and compile the server, and report any incompatibility rather than silently changing server authorization. Cross-origin deployments must allow the `Authorization` header in CORS; verify when an appropriate running environment is available.

# Testing

### Automated verification
- Regenerate both clients from the shared specification; assert a secured generated request calls the token provider and sends exactly `Authorization: Bearer <current token>`, while a public device request sends no authorization header and does not request a token.
- In Vitest, mock Keycloak and use a controlled Axios adapter to verify refresh uses the post-refresh token, subsequent requests use a changed token, and unauthenticated, missing-token, and refresh-failure paths send no request. Verify logout cannot reuse an old token.
- Test `whoAmI` delegation and response compatibility, plus relative proxy and configured backend base paths without duplicated or missing `/api/v1`.
- Run frontend generation, tests, lint and build, and server generation and compilation using the Windows Gradle wrapper. If available, exercise a protected endpoint against a configured Keycloak/server deployment and verify expected CORS and authentication behavior.

# Delivery Steps

###   Step 1: Generate bearer-aware API contracts
The shared API specification generates bearer-aware TypeScript requests without changing public endpoint security.

- Update `app-server/src/main/api-spec/reconditioner-api-v1.yaml` to use HTTP bearer for the existing security requirement while retaining separate discovery metadata.
- Regenerate the TypeScript and Java outputs; confirm secured methods invoke the bearer helper and public device methods do not.
- Compile the generated server interfaces and investigate any compatibility changes.

###   Step 2: Connect the generated client to Keycloak
The configured generated client obtains a fresh Keycloak token for every secured request.

- Add `app-frontend/src/services/openapi.ts` with a dedicated Axios instance, normalized API base path, and async Keycloak token provider.
- Reject requests on missing authentication or refresh failure without exposing token values.
- Add Vitest coverage for request headers, refreshed and changed tokens, logout, failure paths, public operations, and base paths.

###   Step 3: Use and document the configured client
The existing `whoAmI` helper uses the authenticated generated client without changing its return contract.

- Update `app-frontend/src/services/api.ts` to delegate `whoAmI` to `getUser('me')` and retain response unwrapping.
- Add helper-level regression tests and document generated-client usage, endpoint scope, and configuration.
- Run frontend generation, tests, lint and build, and the server compilation checks; verify a real protected endpoint if the required services are available.