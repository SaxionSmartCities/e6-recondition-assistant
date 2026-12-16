import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { MemoryRouter } from 'react-router-dom';
import { AxiosError } from 'axios';
import type Keycloak from 'keycloak-js';
import type { WorkflowDashboardJob } from '@api/model';
import * as AuthModule from '../../../context/useAuth';
import OidcUser from '../../../models/oidc-user';
import { workflowService } from '../../../services/workflow.service';
import { dashboardJob } from '../test/dashboard-fixtures';
import AssignedWorkflowJobs, {
  isJobAssignedToUser,
  sortJobsDescending,
} from './AssignedWorkflowJobs';

vi.mock('react-i18next', () => ({
  useTranslation: () => ({ t: (key: string, defaultVal?: string) => defaultVal ?? key }),
}));

const mockAuth = (user: OidcUser | null) =>
  vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
    user,
    login: vi.fn(),
    logout: vi.fn(),
    register: vi.fn(),
    refresh: vi.fn(),
    loading: false,
    initialized: true,
    initAuth: vi.fn().mockResolvedValue(true),
    keycloak: {} as unknown as Keycloak,
    hasValidToken: vi.fn().mockReturnValue(user != null),
  });

beforeEach(() => {
  mockAuth(new OidcUser({ name: 'Alex Operator', email: 'alex@example.org', roles: ['operator'] }));
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

function renderAssignedJobs(props = {}) {
  return render(
    <MemoryRouter>
      <MantineProvider>
        <AssignedWorkflowJobs {...props} />
      </MantineProvider>
    </MemoryRouter>,
  );
}

describe('isJobAssignedToUser and sortJobsDescending helpers', () => {
  it('matches by user name or email case-insensitively', () => {
    const user = new OidcUser({ name: 'Alex Operator', email: 'alex@example.org' });
    const jobAlex = dashboardJob({ operatorDisplayName: 'alex operator' });
    const jobOther = dashboardJob({ operatorDisplayName: 'Maria Operator' });
    const jobEmail = dashboardJob({ operatorDisplayName: 'ALEX@EXAMPLE.ORG' });
    const jobNull = dashboardJob({ operatorDisplayName: null });

    expect(isJobAssignedToUser(jobAlex, user)).toBe(true);
    expect(isJobAssignedToUser(jobEmail, user)).toBe(true);
    expect(isJobAssignedToUser(jobOther, user)).toBe(false);
    expect(isJobAssignedToUser(jobNull, user)).toBe(false);
    expect(isJobAssignedToUser(jobAlex, null)).toBe(false);
  });

  it('sorts jobs descending by creation time and job ID', () => {
    const j1 = dashboardJob({ jobId: 1, createdAt: '2026-01-01T10:00:00Z' });
    const j2 = dashboardJob({ jobId: 2, createdAt: '2026-01-02T10:00:00Z' });
    const j3 = dashboardJob({ jobId: 3, createdAt: '2026-01-02T10:00:00Z' });

    const sorted = sortJobsDescending([j1, j2, j3]);
    expect(sorted.map((j) => j.jobId)).toEqual([3, 2, 1]);
  });
});

describe('AssignedWorkflowJobs component', () => {
  it('renders rich dashboard jobs filtered by the logged in user without tabs', async () => {
    const jobs: WorkflowDashboardJob[] = [
      dashboardJob({
        jobId: 101,
        operatorDisplayName: 'Alex Operator',
        deviceIdentifier: 'DEV-VAC-101',
        deviceTypeId: 17,
        deviceFamilyId: 204,
        createdAt: '2026-01-02T10:00:00Z',
        status: 'IN_PROGRESS',
      }),
      dashboardJob({
        jobId: 102,
        operatorDisplayName: 'Maria Operator',
        deviceIdentifier: 'DEV-VAC-102',
        createdAt: '2026-01-03T10:00:00Z',
        status: 'IN_PROGRESS',
      }),
      dashboardJob({
        jobId: 100,
        operatorDisplayName: 'Alex Operator',
        deviceIdentifier: 'DEV-VAC-100',
        createdAt: '2026-01-01T10:00:00Z',
        status: 'COMPLETED',
      }),
    ];

    renderAssignedJobs({
      jobs,
      deviceTypes: [{ id: 17, displayName: 'Vacuum Deluxe 2000' }],
      deviceFamilies: [{ id: 204, displayName: 'Vacuum Cleaners' }],
    });

    // Verifies no tabs are used
    expect(screen.queryByRole('tablist')).not.toBeInTheDocument();
    expect(screen.queryByRole('tab')).not.toBeInTheDocument();

    // Verifies jobs for Alex are shown, Maria's job is filtered out
    expect(screen.getByText('DEV-VAC-101')).toBeInTheDocument();
    expect(screen.getByText('DEV-VAC-100')).toBeInTheDocument();
    expect(screen.queryByText('DEV-VAC-102')).not.toBeInTheDocument();

    // Verifies rich dashboard fields: device type name, family name, and UNU badge
    expect(screen.getAllByText('Vacuum Deluxe 2000')).toHaveLength(2);
    expect(screen.getAllByText('Vacuum Cleaners')).toHaveLength(2);
    expect(screen.getAllByText('0204')).toHaveLength(2);

    // Verifies order: most recent at top (jobId 101 from Jan 2 before jobId 100 from Jan 1)
    const rows = screen.getAllByRole('row');
    // Header is row 0; row 1 should be 101, row 2 should be 100
    expect(rows[1]).toHaveTextContent('101');
    expect(rows[1]).toHaveTextContent('DEV-VAC-101');
    expect(rows[2]).toHaveTextContent('100');
    expect(rows[2]).toHaveTextContent('DEV-VAC-100');

    // Verifies action buttons
    expect(screen.getByRole('button', { name: /Resume/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Details/i })).toBeInTheDocument();
  });

  it('fetches dashboard jobs when not passed via props and filters them', async () => {
    const active = [
      dashboardJob({ jobId: 201, operatorDisplayName: 'Alex Operator', deviceIdentifier: 'DEV-ACT-201' }),
      dashboardJob({ jobId: 202, operatorDisplayName: 'Other Operator', deviceIdentifier: 'DEV-OTHER-202' }),
    ];
    const completed = [
      dashboardJob({ jobId: 200, status: 'COMPLETED', operatorDisplayName: 'Alex Operator', deviceIdentifier: 'DEV-CMP-200' }),
    ];

    vi.spyOn(workflowService, 'getActiveJobs').mockResolvedValue(active);
    vi.spyOn(workflowService, 'getRecentCompleted').mockResolvedValue(completed);
    vi.spyOn(workflowService, 'getEscalations').mockResolvedValue([]);

    renderAssignedJobs();

    expect(await screen.findByText('DEV-ACT-201')).toBeInTheDocument();
    expect(screen.getByText('DEV-CMP-200')).toBeInTheDocument();
    expect(screen.queryByText('DEV-OTHER-202')).not.toBeInTheDocument();
  });

  it('shows empty message when no jobs are assigned to the current user', async () => {
    renderAssignedJobs({ jobs: [] });
    expect(await screen.findByText(/No assigned workflow jobs\./i)).toBeInTheDocument();
  });

  it('reports server errors and retries', async () => {
    const error = new AxiosError('failed', undefined, undefined, undefined, {
      status: 500,
      statusText: 'Internal Error',
      headers: {},
      config: { headers: {} as never },
      data: {},
    });
    const getActive = vi.spyOn(workflowService, 'getActiveJobs').mockRejectedValueOnce(error).mockResolvedValueOnce([]);
    vi.spyOn(workflowService, 'getRecentCompleted').mockResolvedValue([]);
    vi.spyOn(workflowService, 'getEscalations').mockResolvedValue([]);

    renderAssignedJobs();

    expect(await screen.findByRole('alert')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Retry/i }));
    await waitFor(() => expect(getActive).toHaveBeenCalledTimes(2));
    expect(await screen.findByText(/No assigned workflow jobs\./i)).toBeInTheDocument();
  });

  it('triggers onRefresh or refetches when refresh button is clicked', async () => {
    const onRefresh = vi.fn();
    renderAssignedJobs({ jobs: [], onRefresh });

    fireEvent.click(screen.getByRole('button', { name: /Refresh/i }));
    expect(onRefresh).toHaveBeenCalledTimes(1);
  });

  it('paginates when assigned jobs exceed page size', async () => {
    const jobs = Array.from({ length: 30 }, (_, i) =>
      dashboardJob({
        jobId: i + 1,
        operatorDisplayName: 'Alex Operator',
        deviceIdentifier: `DEV-${i + 1}`,
        createdAt: new Date(2026, 0, i + 1).toISOString(),
      }),
    );

    renderAssignedJobs({ jobs });

    // 30 jobs sorted descending: page 0 has jobs 30 down to 6 (25 items)
    expect(screen.getByText('DEV-30')).toBeInTheDocument();
    expect(screen.queryByText('DEV-5')).not.toBeInTheDocument();

    const nextBtn = screen.getByRole('button', { name: /Next/i });
    expect(nextBtn).toBeEnabled();
    fireEvent.click(nextBtn);

    // Page 1 has jobs 5 down to 1
    expect(screen.getByText('DEV-5')).toBeInTheDocument();
    expect(screen.queryByText('DEV-30')).not.toBeInTheDocument();
    expect(nextBtn).toBeDisabled();

    const prevBtn = screen.getByRole('button', { name: /Previous/i });
    fireEvent.click(prevBtn);
    expect(screen.getByText('DEV-30')).toBeInTheDocument();
  });

  it('invokes onResume and onViewDetails handlers when action buttons are clicked', () => {
    const onResume = vi.fn();
    const onViewDetails = vi.fn();

    const jobs = [
      dashboardJob({ jobId: 10, status: 'IN_PROGRESS', operatorDisplayName: 'Alex Operator' }),
      dashboardJob({ jobId: 11, status: 'COMPLETED', operatorDisplayName: 'Alex Operator' }),
    ];

    renderAssignedJobs({ jobs, onResume, onViewDetails });

    fireEvent.click(screen.getByRole('button', { name: /Resume/i }));
    expect(onResume).toHaveBeenCalledWith(expect.objectContaining({ jobId: 10 }));

    fireEvent.click(screen.getByRole('button', { name: /Details/i }));
    expect(onViewDetails).toHaveBeenCalledWith(expect.objectContaining({ jobId: 11 }));
  });
});
