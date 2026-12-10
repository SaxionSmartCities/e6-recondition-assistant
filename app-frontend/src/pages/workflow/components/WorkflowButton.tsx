import React from 'react';

export interface WorkflowButtonProps extends React.ButtonHTMLAttributes<HTMLButtonElement> {
  children: React.ReactNode;
  variant?: 'filled' | 'outline' | 'light' | 'default' | 'danger' | 'warning';
  size?: 'xs' | 'sm' | 'md' | 'lg';
  color?: 'brand' | 'danger' | 'warning' | 'slate';
  disabled?: boolean;
  className?: string;
}

const variantStyles: Record<string, string> = {
  filled: 'bg-[var(--mantine-color-brand-6,#2a64ea)] text-white hover:bg-[var(--mantine-color-brand-7,#1d4ecc)] border border-transparent shadow-sm',
  outline: 'border border-[var(--mantine-color-brand-6,#2a64ea)] text-[var(--mantine-color-brand-6,#2a64ea)] hover:bg-[var(--mantine-color-brand-0,#eef4ff)] bg-transparent',
  light: 'bg-[var(--mantine-color-brand-0,#eef4ff)] text-[var(--mantine-color-brand-8,#183ea5)] hover:bg-[var(--mantine-color-brand-1,#dbe7fe)] border border-transparent',
  default: 'border border-slate-300 text-slate-700 bg-white hover:bg-slate-50 shadow-sm',
  danger: 'bg-[var(--mantine-color-danger-6,#dc2626)] text-white hover:bg-[var(--mantine-color-danger-7,#b91c1c)] border border-transparent shadow-sm',
  warning: 'bg-[var(--mantine-color-warning-0,#fffbeb)] text-[var(--mantine-color-warning-9,#78350f)] border border-[var(--mantine-color-warning-3,#fcd34d)] hover:bg-[var(--mantine-color-warning-1,#fef3c7)]',
};

const sizeStyles: Record<string, string> = {
  xs: 'text-xs px-2.5 py-1',
  sm: 'text-sm px-3 py-1.5',
  md: 'text-base px-4 py-2',
  lg: 'text-lg px-6 py-3 min-h-[48px]',
};

export function Button({
  children,
  type = 'button',
  variant = 'filled',
  size = 'md',
  color,
  disabled = false,
  className = '',
  ...props
}: WorkflowButtonProps) {
  const effectiveVariant = color === 'danger' ? 'danger' : color === 'warning' ? 'warning' : variant;
  const vClass = variantStyles[effectiveVariant] || variantStyles.filled;
  const sClass = sizeStyles[size] || sizeStyles.md;

  return (
    <button
      type={type}
      disabled={disabled}
      className={`font-semibold rounded-md transition-colors duration-150 inline-flex items-center justify-center cursor-pointer disabled:opacity-50 disabled:cursor-not-allowed disabled:pointer-events-none ${vClass} ${sClass} ${className}`}
      {...props}
    >
      {children}
    </button>
  );
}

export default Button;
