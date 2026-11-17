import React from 'react';

export interface WireframeCardProps extends React.HTMLAttributes<HTMLDivElement> {
  children?: React.ReactNode;
  title?: React.ReactNode;
  subtitle?: React.ReactNode;
  action?: React.ReactNode;
  highlight?: boolean;
  className?: string;
  tag?: React.ReactNode;
}
export const WireframeCard: React.FC<WireframeCardProps>;

export interface WireframeButtonProps extends React.ButtonHTMLAttributes<HTMLButtonElement> {
  children?: React.ReactNode;
  variant?: 'primary' | 'secondary' | 'outline' | 'danger';
  size?: 'normal' | 'lg';
  fullWidth?: boolean;
  onClick?: (e: React.MouseEvent<HTMLButtonElement>) => void;
  type?: 'button' | 'submit' | 'reset';
  disabled?: boolean;
  className?: string;
  ariaLabel?: string;
}
export const WireframeButton: React.FC<WireframeButtonProps>;

export interface WireframePageTitleProps {
  title: React.ReactNode;
  subtitle?: React.ReactNode;
  badge?: React.ReactNode;
  action?: React.ReactNode;
  breadcrumbs?: React.ReactNode;
  className?: string;
}
export const WireframePageTitle: React.FC<WireframePageTitleProps>;

export interface WireframeSectionProps extends React.HTMLAttributes<HTMLElement> {
  title?: React.ReactNode;
  description?: React.ReactNode;
  action?: React.ReactNode;
  children?: React.ReactNode;
  className?: string;
}
export const WireframeSection: React.FC<WireframeSectionProps>;

export interface WireframeInputProps extends React.InputHTMLAttributes<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement> {
  label?: string;
  id?: string;
  name?: string;
  type?: string;
  value?: any;
  onChange?: (e: any) => void;
  placeholder?: string;
  hint?: string;
  error?: string;
  required?: boolean;
  readOnly?: boolean;
  disabled?: boolean;
  className?: string;
  options?: Array<string | { value: string; label: string }>;
  rows?: number;
}
export const WireframeInput: React.FC<WireframeInputProps>;

export interface WireframeHeaderProps {
  activeRole?: string;
  userName?: string;
  onNavigate?: (screenId: string) => void;
  currentScreen?: string;
}
export const WireframeHeader: React.FC<WireframeHeaderProps>;

export interface WireframeSidebarProps {
  activeScreen?: string;
  onNavigate?: (screenId: string) => void;
  role?: string;
}
export const WireframeSidebar: React.FC<WireframeSidebarProps>;

export interface WireframeMobileNavigationProps {
  activeScreen?: string;
  onNavigate?: (screenId: string) => void;
  role?: string;
}
export const WireframeMobileNavigation: React.FC<WireframeMobileNavigationProps>;

export interface WireframeLayoutProps {
  children?: React.ReactNode;
  activeScreen?: string;
  onNavigate?: (screenId: string) => void;
  role?: string;
  onRoleChange?: (role: string) => void;
  viewportMode?: 'desktop' | 'mobile';
  onToggleViewport?: (mode: 'desktop' | 'mobile') => void;
  screensList?: Array<{ id: string; category: string; title: string }>;
}
export const WireframeLayout: React.FC<WireframeLayoutProps>;
