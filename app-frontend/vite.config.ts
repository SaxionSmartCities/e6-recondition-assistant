
import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';
import path from 'path';

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '');
  const frontendPort = parseInt(env.VITE_PORT || env.PORT || '3020', 10);
  const proxyTarget = env.BACKEND_PROXY_TARGET || 'http://localhost:8080';

  return {
    plugins: [
      react(),
      // Custom plugin to watch public directory changes
      {
        name: 'watch-public-folder',
        handleHotUpdate({ file, server }) {
          if (file.includes('/public/') || file.includes('\\public\\')) {
            server.ws.send({
              type: 'full-reload',
              path: '*',
            });
          }
        },
      },
    ],
    resolve: {
      alias: {
        '@api': path.resolve(__dirname, './build/generated')
      }
    },
    server: {
      port: frontendPort,
      watch: {
        // Ensure Vite's file watcher does not ignore the public folder
        ignored: ['!**/public/**'],
      },
      proxy: {
        '/api': {
          target: proxyTarget,
          ws: false,
          changeOrigin: true,
          secure: false,
          // Rewrites '/api/v1/...' -> '/ra/api/v1/...' for WildFly ra.war deployment
          rewrite: (path) => `/ra${path}`,
        },
        '/api-docs': {
          target: proxyTarget,
          ws: false,
          changeOrigin: true,
          secure: false,
          rewrite: (path) => `/ra${path}`,
        },
      },
    },
    test: {
      globals: true,
      environment: 'jsdom',
      setupFiles: './src/test/setup.ts',
      testTimeout: 30000,
    },
  };
});
