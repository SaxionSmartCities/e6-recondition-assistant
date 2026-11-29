import { describe, it, expect } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import LanguageSwitcher from './LanguageSwitcher';

describe('LanguageSwitcher', () => {
  it('renders language switch buttons', () => {
    render(<LanguageSwitcher />);
    expect(screen.getByRole('button', { name: /nederlands/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /english/i })).toBeInTheDocument();
  });

  it('switches language on button click', () => {
    render(<LanguageSwitcher />);
    const nlButton = screen.getByRole('button', { name: /nederlands/i });
    fireEvent.click(nlButton);
    expect(nlButton).toBeDisabled();

    const enButton = screen.getByRole('button', { name: /english/i });
    expect(enButton).not.toBeDisabled();
    fireEvent.click(enButton);
    expect(enButton).toBeDisabled();
  });
});
