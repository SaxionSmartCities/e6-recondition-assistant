import { defineConfig, mergeConfig } from 'vite';
import { fileURLToPath } from 'node:url';
import base from '../../../vite.config';

// Test-only identity substitution; all API traffic still uses the real proxy.
export default defineConfig(env => mergeConfig(base(env), {
  resolve: {
    alias: [{ find: /^keycloak-js$/, replacement: fileURLToPath(new URL('./keycloak-stub.ts', import.meta.url)) }],
  },
}));
