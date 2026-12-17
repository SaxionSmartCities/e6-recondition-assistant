import { describe, expect, it } from 'vitest';
import { fireEvent, render, screen, within } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import ConfigurationShell from './ConfigurationShell';

describe('ConfigurationShell vertical sidebar navigation', () => {
  function renderShell(initialUrl = '/configurations') {
    const router = createMemoryRouter(
      [
        {
          element: <ConfigurationShell />,
          children: [
            { path: '/', element: <div>Home Page Content</div> },
            { path: '/configurations', element: <div>Sets Page Content</div> },
            { path: '/configurations/devices', element: <div>Device Types Content</div> },
            { path: '/configurations/rules', element: <div>Rules Page Content</div> },
            { path: '/configurations/effective', element: <div>Effective Config Content</div> },
            { path: '/configurations/preview', element: <div>Preview Page Content</div> },
            { path: '/configurations/sets/:setId', element: <div>Set Details Content</div> },
          ],
        },
      ],
      { initialEntries: [initialUrl] },
    );

    render(
      <MantineProvider>
        <RouterProvider router={router} />
      </MantineProvider>,
    );

    return router;
  }

  it('renders home and all configuration navigation links in the sidebar and displays outlet content', () => {
    renderShell('/configurations');

    const nav = screen.getByRole('navigation', { name: 'Configurations' });
    expect(nav).toBeInTheDocument();

    expect(within(nav).getByRole('link', { name: 'Home' })).toHaveAttribute(
      'href',
      '/',
    );
    expect(within(nav).getByRole('link', { name: 'Configurations' })).toHaveAttribute(
      'href',
      '/configurations',
    );
    expect(within(nav).getByRole('link', { name: 'Device types' })).toHaveAttribute(
      'href',
      '/configurations/devices',
    );
    expect(within(nav).getByRole('link', { name: 'Device families' })).toHaveAttribute(
      'href',
      '/configurations/devices?view=families',
    );
    expect(within(nav).getByRole('link', { name: 'Rules' })).toHaveAttribute(
      'href',
      '/configurations/rules',
    );
    expect(within(nav).getByRole('link', { name: 'Effective configuration' })).toHaveAttribute(
      'href',
      '/configurations/effective',
    );
    expect(within(nav).getByRole('link', { name: 'Workflow preview' })).toHaveAttribute(
      'href',
      '/configurations/preview',
    );
    const apiDocsLink = within(nav).getByRole('link', { name: 'API documentation' });
    expect(apiDocsLink).toHaveAttribute('href', expect.stringContaining('/api-docs/index.html'));
    expect(apiDocsLink).toHaveAttribute('target', '_blank');
    expect(apiDocsLink).toHaveAttribute('rel', 'noopener noreferrer');

    expect(screen.getByText('Sets Page Content')).toBeInTheDocument();
  });

  it('sets active state on Configurations by default when at /configurations', () => {
    renderShell('/configurations');

    const configurationsLink = screen.getByRole('link', { name: 'Configurations' });
    expect(configurationsLink).toHaveAttribute('data-active', 'true');
    expect(configurationsLink).toHaveAttribute('aria-current', 'page');

    const deviceTypesLink = screen.getByRole('link', { name: 'Device types' });
    expect(deviceTypesLink).not.toHaveAttribute('data-active');
  });

  it('sets active state on Device types when at /configurations/devices', () => {
    renderShell('/configurations/devices');

    const deviceTypesLink = screen.getByRole('link', { name: 'Device types' });
    expect(deviceTypesLink).toHaveAttribute('data-active', 'true');
    expect(deviceTypesLink).toHaveAttribute('aria-current', 'page');

    const configurationsLink = screen.getByRole('link', { name: 'Configurations' });
    expect(configurationsLink).not.toHaveAttribute('data-active');
  });

  it('sets active state on Device families when ?view=families', () => {
    renderShell('/configurations/devices?view=families');

    const deviceFamiliesLink = screen.getByRole('link', { name: 'Device families' });
    expect(deviceFamiliesLink).toHaveAttribute('data-active', 'true');
    expect(deviceFamiliesLink).toHaveAttribute('aria-current', 'page');

    const deviceTypesLink = screen.getByRole('link', { name: 'Device types' });
    expect(deviceTypesLink).not.toHaveAttribute('data-active');
  });

  it('sets active state on Rules when at /configurations/rules', () => {
    renderShell('/configurations/rules');

    const rulesLink = screen.getByRole('link', { name: 'Rules' });
    expect(rulesLink).toHaveAttribute('data-active', 'true');
    expect(rulesLink).toHaveAttribute('aria-current', 'page');

    expect(screen.getByText('Rules Page Content')).toBeInTheDocument();
  });

  it('sets active state on Effective configuration when at /configurations/effective', () => {
    renderShell('/configurations/effective');

    const effectiveLink = screen.getByRole('link', { name: 'Effective configuration' });
    expect(effectiveLink).toHaveAttribute('data-active', 'true');
    expect(effectiveLink).toHaveAttribute('aria-current', 'page');

    expect(screen.getByText('Effective Config Content')).toBeInTheDocument();
  });

  it('sets active state on Workflow preview when at /configurations/preview', () => {
    renderShell('/configurations/preview');

    const previewLink = screen.getByRole('link', { name: 'Workflow preview' });
    expect(previewLink).toHaveAttribute('data-active', 'true');
    expect(previewLink).toHaveAttribute('aria-current', 'page');

    expect(screen.getByText('Preview Page Content')).toBeInTheDocument();
  });

  it('toggles sidebar collapsed state when collapse button is clicked', () => {
    renderShell('/configurations');

    const collapseButton = screen.getByRole('button', { name: 'Collapse sidebar' });
    expect(collapseButton).toBeInTheDocument();

    fireEvent.click(collapseButton);

    expect(screen.getByRole('button', { name: 'Expand sidebar' })).toBeInTheDocument();
  });
});
