import { afterEach, expect, it, vi } from 'vitest';
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import { workflowService } from '../../services/workflow.service';
import { EvidenceLinks } from './EvidenceLinks';

afterEach(() => { cleanup(); vi.restoreAllMocks(); vi.unstubAllEnvs(); });

it('shows public links for associated evidence and refreshes on revision change', async () => {
  vi.stubEnv('VITE_FILE_SYSTEM_URL', 'https://files.example.test/photos/');
  const evidence = vi.spyOn(workflowService, 'evidence').mockResolvedValue([
    { evidenceId: 'id', context: 'DEFECT', filePath: '/one.png' } as never,
  ]);
  const view = render(<EvidenceLinks jobId="job" revision={1} />);
  expect(await screen.findByRole('link')).toHaveAttribute('href', 'https://files.example.test/photos/one.png');
  expect(screen.getByText('Anyone with a photo link can access it.')).toBeInTheDocument();
  view.rerender(<EvidenceLinks jobId="job" revision={2} />);
  await waitFor(() => expect(evidence).toHaveBeenCalledTimes(2));
  expect(await screen.findByRole('link')).toBeInTheDocument();
});

it('reports lookup errors without preventing workflow actions', async () => {
  vi.spyOn(workflowService, 'evidence').mockRejectedValue(new Error('offline'));
  render(<EvidenceLinks jobId="job" revision={1} />);
  expect(await screen.findByRole('alert')).toHaveTextContent('Could not load associated photos.');
});