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
  it('offers sign-in and hides navigation without a user', () => {
    renderHeader();
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Sign In' }));
    expect(auth.login).toHaveBeenCalled();
  });

  it('marks the active navigation link for a signed-in user', () => {
    auth.user = { name: 'Test User', email: 'test.user@example.test' };
    renderHeader('/configurations/sets/1');
    expect(screen.getByRole('link', { name: 'Configurations' })).toHaveAttribute('aria-current', 'page');
    expect(screen.getByRole('link', { name: 'Home' })).not.toHaveAttribute('aria-current');
  });

  it('shows the user and logs out from the user menu', async () => {
    auth.user = { name: 'Test User', email: 'test.user@example.test' };
    renderHeader();
    fireEvent.click(screen.getByRole('button', { name: 'Open user menu' }));
    expect(await screen.findByText('test.user@example.test')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('menuitem', { name: 'Log out' }));
    expect(auth.logout).toHaveBeenCalledWith({ redirectUri: window.location.origin });
  });
});
