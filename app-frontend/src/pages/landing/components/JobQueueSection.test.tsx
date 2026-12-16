import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen, fireEvent, within, waitFor } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { theme } from '../../../theme/theme';
import JobQueueSection from './JobQueueSection';
import { dashboardJob, escalatedJob } from '../test/dashboard-fixtures';

const renderWithTheme = (ui: React.ReactElement) => {
  return render(<MantineProvider theme={theme}>{ui}</MantineProvider>);
};

describe('JobQueueSection', () => {
  afterEach(() => vi.useRealTimers());

  const active = [dashboardJob({ jobId: 12345 })];
  const escalations = [escalatedJob({ jobId: 2 })];
  const completed = [
    dashboardJob({
      jobId: 3,
      deviceIdentifier: 'DEV-VAC-9030',
      status: 'COMPLETED',
      createdAt: '2026-11-11T09:00:00Z',
      lastActivityAt: '2026-11-11T10:35:00Z',
      currentSectionKey: null,
      currentSectionName: null,
    }),
  ];

  const renderSection = (props: Partial<React.ComponentProps<typeof JobQueueSection>> = {}) =>
    renderWithTheme(
      <JobQueueSection
        activeJobs={active}
        escalations={escalations}
        completedJobs={completed}
        currentPerspective="OPERATOR"
        onResumeJob={vi.fn()}
        onReviewEscalation={vi.fn()}
        {...props}
      />,
    );

  it('renders served job details and resumes an open job', () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date('2026-11-11T15:05:00Z'));
    const onResumeJob = vi.fn();
    renderSection({ onResumeJob });
    const panel = screen.getByRole('tabpanel');
    expect(within(panel).getByText('12345')).toBeInTheDocument();
    expect(within(panel).getByText('DEV-VAC-9021')).toBeInTheDocument();
    expect(within(panel).getByText('Type 17')).toBeInTheDocument();
    expect(within(panel).getByText('0204')).toBeInTheDocument();
    expect(within(panel).getByText('Functional test')).toBeInTheDocument();
    expect(within(panel).getByText('Alex Operator')).toBeInTheDocument();
    expect(within(panel).getByText('45m')).toBeInTheDocument();
    fireEvent.click(within(panel).getByRole('button', { name: /Resume/i }));
    expect(onResumeJob).toHaveBeenCalledWith(active[0]);
  });

  it('filters queue items by search query', async () => {
    renderSection();
    const search = screen.getByPlaceholderText(/Search by Job ID, Device Barcode/i);
    fireEvent.change(search, { target: { value: 'NONEXISTENT_BARCODE' } });
    await waitFor(
      () => {
        expect(screen.queryByText('12345')).not.toBeInTheDocument();
        expect(screen.getByText(/No active jobs/i)).toBeInTheDocument();
      },
      { timeout: 3000 },
    );
    fireEvent.change(search, { target: { value: 'functional' } });
    await waitFor(
      () => {
        expect(screen.getByText('12345')).toBeInTheDocument();
      },
      { timeout: 3000 },
    );
    fireEvent.change(search, { target: { value: 'alex' } });
    await waitFor(
      () => {
        expect(screen.getByText('12345')).toBeInTheDocument();
      },
      { timeout: 3000 },
    );
  });

  it('does not filter queue items when search query has fewer than 2 characters', async () => {
    renderSection();
    const search = screen.getByPlaceholderText(/Search by Job ID, Device Barcode/i);
    fireEvent.change(search, { target: { value: 'f' } });
    expect(screen.getByText('12345')).toBeInTheDocument();
  });

  it('uses the section key or an unavailable marker when the name is absent', () => {
    const jobs = [
      dashboardJob({ currentSectionName: null, currentSectionKey: 'inspection' }),
      dashboardJob({ jobId: 2, currentSectionName: null, currentSectionKey: null, operatorDisplayName: 'Op' }),
    ];
    renderSection({ activeJobs: jobs });
    const panel = screen.getByRole('tabpanel');
    expect(within(panel).getByText('inspection')).toBeInTheDocument();
    expect(within(panel).getByText('—')).toBeInTheDocument();
  });

  it('shows escalation cause, rule and time, and opens the review', () => {
    const onReviewEscalation = vi.fn();
    renderSection({ onReviewEscalation });
    fireEvent.click(screen.getByRole('tab', { name: /Escalations/i }));
    const panel = screen.getByRole('tabpanel');
    expect(within(panel).getByText('Safety gate failed')).toBeVisible();
    expect(within(panel).getByText('Insulation resistance above 2 MΩ')).toBeVisible();
    expect(within(panel).getByText(new Date('2026-11-11T14:10:00Z').toLocaleString())).toBeVisible();
    fireEvent.click(within(panel).getByRole('button', { name: /Review & Resolve/i }));
    expect(onReviewEscalation).toHaveBeenCalledWith(escalations[0]);
  });

  it('marks a missing escalation instead of inventing one', () => {
    renderSection({ escalations: [escalatedJob({ escalation: null })] });
    fireEvent.click(screen.getByRole('tab', { name: /Escalations/i }));
    expect(within(screen.getByRole('tabpanel')).getAllByText('—').length).toBeGreaterThan(0);
  });

  it('measures closed jobs until their last activity and offers details', () => {
    const onViewJobDetails = vi.fn();
    renderSection({ onViewJobDetails });
    fireEvent.click(screen.getByRole('tab', { name: /Completed/i }));
    const panel = screen.getByRole('tabpanel');
    expect(within(panel).getByText('1h 35m')).toBeVisible();
    fireEvent.click(within(panel).getByRole('button', { name: /Details/i }));
    expect(onViewJobDetails).toHaveBeenCalledWith(completed[0]);
  });

  it('labels the first-25 limit on each live queue', () => {
    renderSection();
    const notice = /first 25 jobs.*search/i;
    expect(within(screen.getByRole('tabpanel')).getByText(notice)).toBeVisible();
    fireEvent.click(screen.getByRole('tab', { name: /Escalations/i }));
    expect(within(screen.getByRole('tabpanel')).getByText(notice)).toBeVisible();
    fireEvent.click(screen.getByRole('tab', { name: /Completed/i }));
    expect(within(screen.getByRole('tabpanel')).getByText(notice)).toBeVisible();
  });

  it('renders device type name and device family name in tables when loaded', () => {
    renderSection({
      deviceTypes: [{ id: 17, displayName: 'Vacuum Deluxe 2000' }],
      deviceFamilies: [{ id: 204, displayName: 'Vacuum Cleaners' }],
    });
    const panel = screen.getByRole('tabpanel');
    expect(within(panel).getByText('Vacuum Deluxe 2000')).toBeInTheDocument();
    expect(within(panel).getByText('Vacuum Cleaners')).toBeInTheDocument();
    expect(within(panel).getByText('Type 17')).toBeInTheDocument();
    expect(within(panel).getByText('0204')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: /Escalations/i }));
    const escPanel = screen.getByRole('tabpanel');
    expect(within(escPanel).getByText('Vacuum Deluxe 2000')).toBeInTheDocument();
    expect(within(escPanel).getByText('Vacuum Cleaners')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: /Completed/i }));
    const compPanel = screen.getByRole('tabpanel');
    expect(within(compPanel).getByText('Vacuum Deluxe 2000')).toBeInTheDocument();
    expect(within(compPanel).getByText('Vacuum Cleaners')).toBeInTheDocument();
  });

  it('filters queue items by device type name or family name', async () => {
    renderSection({
      deviceTypes: [{ id: 17, displayName: 'Vacuum Deluxe 2000' }],
      deviceFamilies: [{ id: 204, displayName: 'Vacuum Cleaners' }],
    });
    const search = screen.getByPlaceholderText(/Search by Job ID, Device Barcode/i);
    fireEvent.change(search, { target: { value: 'Deluxe' } });
    await waitFor(() => {
      expect(screen.getByText('12345')).toBeInTheDocument();
    });

    fireEvent.change(search, { target: { value: 'Cleaners' } });
    await waitFor(() => {
      expect(screen.getByText('12345')).toBeInTheDocument();
    });
  });

  it('renders Technical Review tab with jobs in status REPAIR or TECH_REVIEW and resumes a job', () => {
    const repairJob = dashboardJob({ jobId: 501, deviceIdentifier: 'DEV-REP-501', status: 'REPAIR' });
    const techReviewJob = dashboardJob({ jobId: 502, deviceIdentifier: 'DEV-REV-502', status: 'TECH_REVIEW' });
    const onResumeJob = vi.fn();
    renderSection({
      activeJobs: [...active, repairJob, techReviewJob],
      onResumeJob,
    });
    const tab = screen.getByRole('tab', { name: /Technical Review/i });
    expect(tab).toBeInTheDocument();
    expect(within(tab).getByText('2')).toBeInTheDocument();

    fireEvent.click(tab);
    const panel = screen.getByRole('tabpanel');
    expect(within(panel).getByText('501')).toBeInTheDocument();
    expect(within(panel).getByText('502')).toBeInTheDocument();
    expect(within(panel).getByText('DEV-REP-501')).toBeInTheDocument();
    expect(within(panel).getByText('DEV-REV-502')).toBeInTheDocument();

    const resumeButtons = within(panel).getAllByRole('button', { name: /Resume/i });
    fireEvent.click(resumeButtons[0]);
    expect(onResumeJob).toHaveBeenCalledWith(repairJob);
  });

  it('renders empty message in Technical Review tab when no matching jobs exist', () => {
    renderSection({ activeJobs: active, escalations: [] });
    fireEvent.click(screen.getByRole('tab', { name: /Technical Review/i }));
    const panel = screen.getByRole('tabpanel');
    expect(within(panel).getByText(/No jobs requiring technical review or repair/i)).toBeInTheDocument();
  });

  it('accepts explicitly provided techReviewJobs and controlled activeTab', () => {
    const customJob = dashboardJob({ jobId: 999, deviceIdentifier: 'DEV-CUST-999', status: 'IN_REPAIR' });
    renderSection({
      techReviewJobs: [customJob],
      activeTab: 'techReview',
    });
    const panel = screen.getByRole('tabpanel');
    expect(within(panel).getByText('999')).toBeInTheDocument();
    expect(within(panel).getByText('DEV-CUST-999')).toBeInTheDocument();
  });

  it('normalizes techQueue activeTab to technical review tab', () => {
    const customJob = dashboardJob({ jobId: 998, deviceIdentifier: 'DEV-NORM-998', status: 'REPAIR' });
    renderSection({
      techReviewJobs: [customJob],
      activeTab: 'techQueue',
    });
    const panel = screen.getByRole('tabpanel');
    expect(within(panel).getByText('998')).toBeInTheDocument();
  });
});
