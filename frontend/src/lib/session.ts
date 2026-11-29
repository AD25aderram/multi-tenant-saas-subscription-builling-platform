import { createContext, useContext } from 'react';
import type { Role, Session } from '../api';

export const ROLE_LABEL: Record<Role, string> = {
  TENANT_ADMIN: 'Administrator', TENANT_MANAGER: 'Manager', TENANT_ACCOUNTANT: 'Accountant',
};

export const SessionContext = createContext<Session | null>(null);

export function useRole() {
  const role = useContext(SessionContext)?.user_role;
  return { role, isAdmin: role === 'TENANT_ADMIN', isManager: role === 'TENANT_MANAGER' };
}

// /api/auth/me returns only the user id and role, so the workspace slug typed at sign-in is
// remembered here. It is a convenience label only; nothing depends on it.
export const remembered = {
  get(): { slug: string; email: string } {
    try { return { slug: '', email: '', ...JSON.parse(localStorage.getItem('billflow.workspace') ?? '{}') }; }
    catch { return { slug: '', email: '' }; }
  },
  set(slug: string, email: string) {
    try { localStorage.setItem('billflow.workspace', JSON.stringify({ slug, email })); } catch { /* storage blocked */ }
  },
};
