// Mantine's base styles must load before any component CSS modules (imported via App) so those can override them.
import '@mantine/core/styles.css';
import React, { Suspense } from 'react';
import App from './App';
import { createRoot } from 'react-dom/client';
import './index.css';
import './assets/css/custom.css';
import './assets/css/sidebar-colors.css';
import { MantineProvider } from '@mantine/core';
import { theme } from './theme/theme';
import './i18n'; // <-- Initialize i18n configuration here

const container = document.getElementById('root');
if (container) {
  const root = createRoot(container);
  root.render(
    <React.StrictMode>
      <MantineProvider theme={theme} defaultColorScheme="auto">
        <Suspense fallback={<div>Loading...</div>}>
          <App />
        </Suspense>
      </MantineProvider>
    </React.StrictMode>,
  );
}
