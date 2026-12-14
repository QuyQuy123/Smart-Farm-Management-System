import { beforeEach, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { DashboardLayout } from '../layouts/DashboardLayout';
import { ProfilePage } from '../features/profile/ProfilePage';

const state = vi.hoisted(() => ({ permissions: { 'dashboard.view': false } }));
vi.mock('../context/AuthContext', () => ({ useAuth: () => ({ user: { role: 'ROLE_ACCOUNTANT', email: 'accountant@farm.test' }, permissions: state.permissions }) }));
vi.mock('../components/AIChatbot/AIChatbot', () => ({ AIChatbot: () => null }));
vi.mock('../features/profile/UserProfileModal', () => ({ UserProfileModal: () => null }));
beforeEach(() => { state.permissions = { 'dashboard.view': false }; });

it('hides legacy overview navigation and back link after revocation and restores them after a grant', () => {
  const view = render(<MemoryRouter><DashboardLayout pageTitle="Hồ sơ">Content</DashboardLayout></MemoryRouter>);
  expect(screen.queryByRole('link', { name: /Tổng quan/ })).not.toBeInTheDocument();
  state.permissions = { 'dashboard.view': true };
  view.rerender(<MemoryRouter><DashboardLayout pageTitle="Hồ sơ">Content</DashboardLayout></MemoryRouter>);
  expect(screen.getByRole('link', { name: 'Tổng quan kế toán' })).toBeInTheDocument();
  state.permissions = { 'dashboard.view': false };
  view.rerender(<MemoryRouter><DashboardLayout pageTitle="Hồ sơ">Content</DashboardLayout></MemoryRouter>);
  expect(screen.queryByRole('link', { name: /Tổng quan/ })).not.toBeInTheDocument();
});

it('does not inject a forbidden overview link from the profile page actions', () => {
  render(<MemoryRouter><ProfilePage /></MemoryRouter>);
  expect(screen.queryByRole('link', { name: /Tổng quan/ })).not.toBeInTheDocument();
});
