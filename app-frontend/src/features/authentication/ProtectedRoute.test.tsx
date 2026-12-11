import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { toast } from 'react-toastify';
import ProtectedRoute from './ProtectedRoute';
import { theme } from '../../theme/theme';

const auth = vi.hoisted(() => ({
  user: null as null | { name: string },
  loading: false,
  initialized: true,
  keycloak: { authenticated: false },
  login: vi.fn(),
}));
vi.mock('../../context/useAuth', () => ({ default: () => auth, useAuth: () => auth }));
vi.mock('react-toastify', () => ({ toast: { error: vi.fn() } }));

function renderAt(path: string) {
  return render(
    <MantineProvider theme={theme}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/" element={<p>Landing</p>} />
          <Route element={<ProtectedRoute />}>
            <Route path="/workflow-jobs" element={<p>Protected</p>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </MantineProvider>,
  );
}

afterEach(() => {
  cleanup();
  auth.user = null;
  auth.loading = false;
  auth.initialized = true;
  auth.keycloak.authenticated = false;
  vi.clearAllMocks();
});

describe('ProtectedRoute', () => {
  it('renders the child route for a signed-in user', () => {
    auth.user = { name: 'Test User' };
    auth.keycloak.authenticated = true;
    renderAt('/workflow-jobs');
    expect(screen.getByText('Protected')).toBeInTheDocument();
    expect(auth.login).not.toHaveBeenCalled();
  });

  it('waits without redirecting while authentication initializes', () => {
    auth.initialized = false;
    renderAt('/workflow-jobs');
    expect(screen.queryByText('Protected')).not.toBeInTheDocument();
    expect(auth.login).not.toHaveBeenCalled();
  });

  it('sends a signed-out visitor to the login and back to the requested page', () => {
    renderAt('/workflow-jobs?jobId=7#top');
    expect(screen.queryByText('Protected')).not.toBeInTheDocument();
    expect(auth.login).toHaveBeenCalledWith({
      redirectUri: `${window.location.origin}/workflow-jobs?jobId=7#top`,
    });
  });

  it('sends a session without an application user to the landing page', () => {
    auth.keycloak.authenticated = true;
    renderAt('/workflow-jobs');
    expect(screen.getByText('Landing')).toBeInTheDocument();
    expect(auth.login).not.toHaveBeenCalled();
    expect(toast.error).toHaveBeenCalledWith('Your account has no access to this application.');
  });
});
