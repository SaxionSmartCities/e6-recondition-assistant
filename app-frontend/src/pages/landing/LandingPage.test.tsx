import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { MantineProvider } from '@mantine/core';
import type Keycloak from 'keycloak-js';
import { theme } from '../../theme/theme';
import LandingPage from './LandingPage';
import OidcUser from '../../models/oidc-user';
import * as AuthModule from '../../context/useAuth';
import { jobsService, MOCK_KPI_STATS, MOCK_ACTIVE_JOBS, MOCK_ESCALATIONS, MOCK_RECENT_COMPLETED } from '../../services/jobs.service';
import { appServerApi } from '../../services/api';
import { workflowService } from '../../services/workflow.service';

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
    vi.spyOn(workflowService, 'list').mockResolvedValue([]);
    vi.spyOn(jobsService, 'getKpiStats').mockResolvedValue(MOCK_KPI_STATS);
    vi.spyOn(jobsService, 'getActiveJobs').mockResolvedValue(MOCK_ACTIVE_JOBS);
    vi.spyOn(jobsService, 'getEscalations').mockResolvedValue(MOCK_ESCALATIONS);
    vi.spyOn(jobsService, 'getRecentCompleted').mockResolvedValue(MOCK_RECENT_COMPLETED);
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

  it.each(['technician', 'supervisor', 'administrator', 'operator'])(
    'uses the authenticated %s role for escalation resolution',
    async (role) => {
      const user = new OidcUser({ name: 'Test User', roles: [role] });
      vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
        user, login: vi.fn(), logout: vi.fn(), register: vi.fn(), refresh: vi.fn(),
        loading: false, initialized: true, initAuth: vi.fn().mockResolvedValue(true),
        keycloak: {} as unknown as Keycloak, hasValidToken: vi.fn().mockReturnValue(true),
      });
      const resolve = vi.spyOn(appServerApi, 'resolveEscalation').mockRejectedValue({
        isAxiosError: true, response: { status: 403 },
      });
      renderLandingPage();
      await screen.findByText(/Completed Today/i);
      fireEvent.click(screen.getByRole('tab', { name: /Escalations/i }));
      const row = (await screen.findByText('JOB-2026-0884')).closest('tr')!;
      fireEvent.click(within(row).getByRole('button', { name: /Review & Resolve/i }));
      if (role === 'operator') {
        expect(screen.queryByRole('button', { name: /Confirm & Apply/i })).not.toBeInTheDocument();
        expect(resolve).not.toHaveBeenCalled();
      } else {
        fireEvent.change(screen.getByPlaceholderText(/Document technical reasoning/i), { target: { value: 'Verified repair' } });
        fireEvent.change(screen.getByLabelText('Instructions for operator (optional)'), { target: { value: '  Check the cable  ' } });
        fireEvent.click(screen.getByRole('button', { name: /Confirm & Apply/i }));
        await waitFor(() => expect(resolve).toHaveBeenCalledOnce());
        expect(resolve).toHaveBeenCalledWith(expect.anything(), expect.objectContaining({ operatorInstructions: 'Check the cable' }));
        expect(await screen.findByText(/Check your role and organization/i)).toBeInTheDocument();
      }
    },
  );
});
