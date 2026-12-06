/// <reference types="vite/client" />

declare module '*.png';
declare module '*.jpg';
declare module '*.svg';

interface ImportMetaEnv {
  readonly VITE_API_BASE_URL?: string;
  readonly VITE_BACKEND_API_URL?: string;
  readonly VITE_SERVICE_HUB_API_URL?: string;
  readonly VITE_KEYCLOAK_URL?: string;
  readonly VITE_KEYCLOAK_REALM?: string;
  readonly VITE_KEYCLOAK_CLIENT_ID?: string;
  readonly VITE_FILE_SYSTEM_URL?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
