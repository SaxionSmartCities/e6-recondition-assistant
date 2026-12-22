import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { MemoryRouter } from 'react-router-dom';
import Header from './Header';
import { theme } from '../../../theme/theme';

const auth = vi.hoisted(() => ({
  user: null as null | { name: string; email: string },
  login: vi.fn(),
  logout: vi.fn(),
}));
vi.mock('../../../context/useAuth', () => ({ default: () => auth, useAuth: () => auth }));

function renderHeader(path = '/') {
  return render(
    <MantineProvider theme={theme}>
      <MemoryRouter initialEntries={[path]}>
        <Header />
      </MemoryRouter>
    </MantineProvider>,
  );
}

afterEach(() => {
  cleanup();
  auth.user = null;
  vi.clearAllMocks();
});

describe('Header', () => {
  it('offers sign-in when not authenticated and does not render navigation links', () => {
    renderHeader();
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Sign In' }));
    expect(auth.login).toHaveBeenCalled();
  });

  it('renders application branding and user avatar without navigation links for signed-in user', () => {
    auth.user = { name: 'Test User', email: 'test.user@example.test' };
    renderHeader('/configurations/sets/1');
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Configurations' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Home' })).not.toBeInTheDocument();
  });

  it('shows the user and logs out from the user menu', async () => {
    auth.user = { name: 'Test User', email: 'test.user@example.test' };
    renderHeader();
    fireEvent.click(screen.getByRole('button', { name: 'Open user menu' }));
    expect(await screen.findByText('test.user@example.test')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('menuitem', { name: 'Log out' }));
    expect(auth.logout).toHaveBeenCalledWith({
      redirectUri: window.location.origin + (import.meta.env.BASE_URL || '/'),
    });
  });
});
