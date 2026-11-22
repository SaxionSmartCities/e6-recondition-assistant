---
sessionId: session-261120-222528-m41i
---

# Keycloak OpenAPI integration

This plan is superseded by `revise-keycloak-integration.md`, which covers the
shared HTTP bearer scheme, generated Keycloak authentication, token-free service
facades and callers, and separate job fallbacks that propagate authentication errors.

The generated client is configured in `app-frontend/src/services/api.ts`. Protected
operations refresh Keycloak tokens and fail closed; public operations do not request
tokens. Both backend URL environment variables and the relative proxy are supported.
See the revised plan for verification and delivery status.
