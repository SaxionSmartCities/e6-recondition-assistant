import { describe, it, expect } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import LanguageSwitcher from './LanguageSwitcher';
import { theme } from '../../theme/theme';

const renderSwitcher = () => render(<MantineProvider theme={theme}><LanguageSwitcher /></MantineProvider>);

describe('LanguageSwitcher', () => {
  it('renders a language option per supported language', () => {
    renderSwitcher();
    expect(screen.getByRole('radio', { name: /nederlands/i })).toBeInTheDocument();
    expect(screen.getByRole('radio', { name: /english/i })).toBeInTheDocument();
  });

  it('switches language on selection', () => {
    renderSwitcher();
    const nlOption = screen.getByRole('radio', { name: /nederlands/i });
    fireEvent.click(nlOption);
    expect(nlOption).toBeChecked();

    const enOption = screen.getByRole('radio', { name: /english/i });
    expect(enOption).not.toBeChecked();
    fireEvent.click(enOption);
    expect(enOption).toBeChecked();
    expect(nlOption).not.toBeChecked();
  });
});
