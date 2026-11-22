import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { MantineProvider } from '@mantine/core';
import type Keycloak from 'keycloak-js';
import { theme } from '../../theme/theme';
import LandingPage from './LandingPage';
import OidcUser from '../../models/oidc-user';
import * as AuthModule from '../../context/useAuth';
import { jobsService } from '../../services/jobs.service';
import { appServerApi } from '../../services/api';

const mockNavigate = vi.fn();
vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual('react-router-dom');
  return {
    ...actual,
    useNavigate: () => mockNavigate,
  };
});

const renderLandingPage = () => {
  return render(
    <MemoryRouter>
      <MantineProvider theme={theme}>
        <LandingPage />
      </MantineProvider>
    </MemoryRouter>,
  );
};

describe('LandingPage Integration', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    vi.spyOn(appServerApi, 'getShopKpiStats').mockRejectedValue(new Error('offline'));
    vi.spyOn(appServerApi, 'listJobs').mockRejectedValue(new Error('offline'));
    vi.spyOn(appServerApi, 'listEscalations').mockRejectedValue(new Error('offline'));
    jobsService.resetMockData();
  });

  it('renders LandingHero for unauthenticated visitors', () => {
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: null,
      login: vi.fn(),
      logout: vi.fn(),
      register: vi.fn(),
      refresh: vi.fn(),
      loading: false,
      initialized: true,
      initAuth: vi.fn().mockResolvedValue(true),
      keycloak: {} as unknown as Keycloak,
      hasValidToken: vi.fn().mockReturnValue(false),
    });

    renderLandingPage();

    expect(
      screen.getByText(/Standardized, Traceable & Guided Reconditioning/i),
    ).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Sign In via Keycloak IAM/i })).toBeInTheDocument();
    expect(screen.queryByText(/Perspective:/i)).not.toBeInTheDocument();
  });

  it('renders operator dashboard when logged in as operator', async () => {
    const getKpiStats = vi.spyOn(jobsService, 'getKpiStats');
    const getActiveJobs = vi.spyOn(jobsService, 'getActiveJobs');
    const getEscalations = vi.spyOn(jobsService, 'getEscalations');
    const getRecentCompleted = vi.spyOn(jobsService, 'getRecentCompleted');
    const operatorUser = new OidcUser({
      name: 'Maria Operator',
      email: 'maria@recondition.org',
      roles: ['operator'],
    });

    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: operatorUser,
      login: vi.fn(),
      logout: vi.fn(),
      register: vi.fn(),
      refresh: vi.fn(),
      loading: false,
      initialized: true,
      initAuth: vi.fn().mockResolvedValue(true),
      keycloak: { token: 'mock-token' } as unknown as Keycloak,
      hasValidToken: vi.fn().mockReturnValue(true),
    });

    renderLandingPage();

    await waitFor(() => {
      expect(screen.getByText(/Maria Operator/i)).toBeInTheDocument();
    });

    expect(screen.getByText(/Active Jobs/i)).toBeInTheDocument();
    expect(await screen.findByText(/Completed Today/i)).toBeInTheDocument();
    expect(getKpiStats).toHaveBeenCalledWith();
    expect(getActiveJobs).toHaveBeenCalledWith();
    expect(getEscalations).toHaveBeenCalledWith();
    expect(getRecentCompleted).toHaveBeenCalledWith();

    const scanButtons = screen.getAllByRole('button', { name: /Scan \/ Intake Device/i });
    expect(scanButtons.length).toBeGreaterThan(0);
  });

  it('renders supervisor dashboard with escalation priority when logged in as supervisor', async () => {
    const supervisorUser = new OidcUser({
      name: 'Elena Supervisor',
      email: 'elena@recondition.org',
      roles: ['supervisor', 'operator'],
    });

    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: supervisorUser,
      login: vi.fn(),
      logout: vi.fn(),
      register: vi.fn(),
      refresh: vi.fn(),
      loading: false,
      initialized: true,
      initAuth: vi.fn().mockResolvedValue(true),
      keycloak: { token: 'mock-token' } as unknown as Keycloak,
      hasValidToken: vi.fn().mockReturnValue(true),
    });

    renderLandingPage();

    await waitFor(() => {
      expect(screen.getByText(/Elena Supervisor/i)).toBeInTheDocument();
    });

    expect(await screen.findByText(/Escalations Pending/i)).toBeInTheDocument();
    const reviewBtn = screen.getByRole('button', { name: /Review & Resolve/i });
    expect(reviewBtn).toBeInTheDocument();
  });

  it('opens quick intake modal when scan intake action is clicked', async () => {
    const operatorUser = new OidcUser({
      name: 'Maria Operator',
      email: 'maria@recondition.org',
      roles: ['operator'],
    });

    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: operatorUser,
      login: vi.fn(),
      logout: vi.fn(),
      register: vi.fn(),
      refresh: vi.fn(),
      loading: false,
      initialized: true,
      initAuth: vi.fn().mockResolvedValue(true),
      keycloak: { token: 'mock-token' } as unknown as Keycloak,
      hasValidToken: vi.fn().mockReturnValue(true),
    });

    renderLandingPage();

    await waitFor(() => {
      expect(screen.getByText(/Maria Operator/i)).toBeInTheDocument();
    });

    const scanButtons = screen.getAllByRole('button', { name: /Scan \/ Intake Device/i });
    fireEvent.click(scanButtons[0]);

    await waitFor(() => {
      expect(screen.getByText('Quick Device Intake')).toBeInTheDocument();
    });
  });
});
