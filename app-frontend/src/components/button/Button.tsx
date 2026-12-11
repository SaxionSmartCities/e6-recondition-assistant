import React from 'react';
import classes from './Button.module.css';
import { Button as MantineButton, ButtonProps as MantineButtonProps } from '@mantine/core';

export interface ButtonProps extends React.ButtonHTMLAttributes<HTMLButtonElement> {
  children: React.ReactNode;
  type?: 'button' | 'submit' | 'reset';
  variant?: 'primary' | 'secondary' | 'danger' | 'other' | 'tertiary';
  size?: 'sm' | 'md' | 'lg';
  onClick?: (event: React.MouseEvent<HTMLButtonElement>) => void;
  disabled?: boolean;
  hidden?: boolean;
  className?: string;
}

const variantColorMap: Record<string, string> = {
  primary: 'brand',
  secondary: 'secondary',
  tertiary: 'tertiary',
  danger: 'danger',
  other: 'secondary',
};

function Button({
  children,
  type = 'button',
  variant = 'primary',
  size = 'md',
  onClick,
  disabled = false,
  hidden = false,
  className = '',
  ...rest
}: ButtonProps) {
  if (hidden) {
    return null;
  }

  const mantineSize = size === 'sm' ? 'sm' : size === 'lg' ? 'lg' : 'md';
  const color = variantColorMap[variant] || 'brand';

  return (
    <MantineButton
      type={type}
      color={color}
      size={mantineSize}
      disabled={disabled}
      onClick={onClick}
      fw={600}
      className={[variant === 'secondary' ? classes.secondary : '', className].filter(Boolean).join(' ') || undefined}
      {...(rest as MantineButtonProps)}
    >
      {children}
    </MantineButton>
  );
}

export default Button;
