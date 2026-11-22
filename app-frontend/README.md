# RaFrontend

### App-server API configuration

`VITE_BACKEND_API_URL` takes precedence over `VITE_API_BASE_URL` when non-empty.
If neither is set, requests use the same origin and the Vite `/api` proxy in development
(`BACKEND_PROXY_TARGET` defaults to `http://localhost:8080` and the proxy adds `/ra`).
Either variable may specify an origin or deployment context (for example `https://host/ra`),
or the full API base ending in `/api/v1`; trailing slashes are removed and `/api/v1`
is added exactly once. `VITE_SERVICE_HUB_API_URL` independently configures the service hub.


