---
sessionId: session-261122-150858-102s
---

# Requirements

### Goal and scope
Use generated authentication to add fresh Keycloak tokens to protected API calls without exposing access-token parameters in frontend service methods. Public calls remain unauthenticated. Cover users, device families, device types, jobs and their callers; retain `UsersService.whoAmI()` as `getUser('me')`.

Keep existing job mock fallbacks in a separate file for non-authentication failures. Propagate local authentication failures and backend `401`/`403` responses rather than returning mock success.

# Technical Design

### Current implementation
`app-frontend/src/services/api.ts` installs a global Axios authorization interceptor that also affects public requests and continues after refresh failure. The facades use explicit tokens, and `jobs.service.ts` catches errors and implements stateful mock fallbacks inline. The generated client currently does not invoke bearer authentication; `app-frontend/build.gradle` generates it from the shared server specification.

### Approach
- Update `app-server/src/main/api-spec/reconditioner-api-v1.yaml` to define the existing security requirement as HTTP bearer, retaining public overrides and separate OpenID Connect discovery metadata. Regenerate TypeScript and Java outputs; check emitted authentication and server compatibility rather than editing generated code. This shared-spec change is necessary despite the earlier frontend-only investigation scope.
- Configure `DefaultApi` in `app-frontend/src/services/api.ts` with `Configuration.accessToken` as an async Keycloak provider: verify authentication, refresh with `updateToken(30)`, recheck authentication and the latest nonempty token, and throw a distinguishable authentication error on failure. Never log or cache tokens. Remove the global authorization interceptor; use an Axios instance without a `baseURL` if required for generated base-path handling. Preserve `VITE_BACKEND_API_URL` precedence, `VITE_API_BASE_URL`, relative proxy behavior and `/api/v1` normalization.
- Remove explicit token arguments and `authOptions` from facades and callers, preserving response unwrapping and `whoAmI`. Let generated security metadata select which operations invoke the provider; public operations must not inherit authorization headers.
- Move mock constants, mutable mock state and fallback operations into `app-frontend/src/services/jobs-fallback.ts`; retain the existing fallback behavior and test reset capability. `JobsService` delegates only non-authentication errors to it, rethrowing provider errors and Axios `401`/`403` unchanged. Other failures retain existing mock behavior, including the risk of fabricated results.
- Update the existing integration plan and frontend README to describe the actual approach; update `tasks.md` if checklist items change, preserving story and plan links.

```mermaid
graph LR
 UI --> Services
 Services --> Generated[Generated API]
 Generated -->|secured| Provider[Keycloak token provider]
 Provider --> Keycloak
 Generated --> Axios
 Services -->|non-auth failure| Fallback[Job fallback module]
 Axios --> Server
```

### Risks
The shared security scheme may affect server generation and OpenAPI consumers; check generated server interfaces and compilation. Live cross-origin deployments need CORS permission for `Authorization`; report verification as unavailable if no suitable environment exists.

# Testing

### Verification
- Exercise generated requests with mocked Keycloak and an Axios adapter: protected calls use the refreshed or changed token exactly once; public calls neither request tokens nor send authorization.
- Verify unauthenticated, missing-token, refresh-failure and logout cases dispatch no protected request. Verify provider errors and backend `401`/`403` propagate without mutating mock state or returning fallback results.
- Test preserved non-authentication read and mutation fallbacks, reset behavior, facade signatures, filters, `whoAmI` and landing-page callers.
- Check both URL variables, precedence and normalized `/api/v1`; run frontend generation, tests, lint and build, plus server generation and compilation. Verify a live protected endpoint and CORS when available.

# Delivery Steps

### ✓ Step 1: Generate bearer-aware API contracts
Generated secured requests invoke bearer authentication while public operations remain public.

- Update the shared OpenAPI security scheme and retain separate discovery metadata.
- Regenerate frontend and server outputs; inspect secured and public generated operations and check server compilation.

### ✓ Step 2: Configure Keycloak-backed generated authentication
The generated client supplies fresh tokens only to protected requests and fails closed.

- Configure the async token provider and remove global authorization interception in `app-frontend/src/services/api.ts`.
- Preserve URL configuration and test generated request headers, token refresh, logout, failure paths and public operations.

### ✓ Step 3: Separate job fallback behavior and propagate auth failures
Job mock behavior lives separately and cannot mask authentication or authorization failures.

- Move fallback data, state and operations to `jobs-fallback.ts`; keep existing non-authentication fallbacks and reset behavior.
- Re-throw provider errors and `401`/`403` responses; test read and write paths and unchanged mock state on auth failures.

### ✓ Step 4: Migrate token-free facades and callers
Frontend service consumers no longer supply tokens and existing response contracts are preserved.

- Update user, device and job facades and `LandingPage.tsx` and other affected callers; preserve `UsersService.whoAmI()`.
- Update facade and page tests, frontend documentation and the existing integration plan; run frontend checks and report live verification limits.