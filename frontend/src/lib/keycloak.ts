import Keycloak, { type KeycloakConfig } from 'keycloak-js';

const KEYCLOAK_URL: string = import.meta.env.VITE_KEYCLOAK_URL || 'http://localhost:8090';
const KEYCLOAK_REALM: string = (import.meta.env.VITE_KEYCLOAK_REALM as string) || 'realm';
const KEYCLOAK_CLIENT_ID: string = import.meta.env.VITE_KEYCLOAK_CLIENT_ID || 'my-client_id';

export const keycloakConfig: KeycloakConfig = {
  url: KEYCLOAK_URL,
  realm: KEYCLOAK_REALM,
  clientId: KEYCLOAK_CLIENT_ID,
};

export const keycloak: Keycloak = new Keycloak(keycloakConfig);

export default keycloak;
