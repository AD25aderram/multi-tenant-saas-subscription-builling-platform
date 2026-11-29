import { useEffect, useState } from 'react';
import type { Role } from '../api';
import { Brand, Button, Icon, ICONS } from '../components/ui';
import { remembered, ROLE_LABEL, useRole } from '../lib/session';
import { navigate } from '../router';
import Activity from './Activity';
import Customers from './Customers';
import Dashboard from './Dashboard';
import Invoices from './Invoices';
import Plans from './Plans';
import Stripe from './Stripe';
import Subscriptions from './Subscriptions';
import Team from './Team';

const EVERY: Role[] = ['TENANT_ADMIN', 'TENANT_MANAGER', 'TENANT_ACCOUNTANT'];
const BILLING: Role[] = ['TENANT_ADMIN', 'TENANT_MANAGER'];

// Which role may open which screen. Mirrors SecurityConfiguration; the server is the real guard.
const PAGES: { path: string; label: string; roles: Role[]; group: number }[] = [
  { path: '', label: 'Dashboard', roles: BILLING, group: 0 },
  { path: 'customers', label: 'Customers', roles: BILLING, group: 0 },
  { path: 'plans', label: 'Plans', roles: BILLING, group: 0 },
  { path: 'subscriptions', label: 'Subscriptions', roles: BILLING, group: 0 },
  { path: 'invoices', label: 'Invoices', roles: EVERY, group: 0 },
  { path: 'stripe', label: 'Stripe account', roles: BILLING, group: 1 },
  { path: 'team', label: 'Team', roles: ['TENANT_ADMIN'], group: 1 },
  { path: 'activity', label: 'Activity log', roles: ['TENANT_MANAGER'], group: 1 },
];

export default function Shell({ parts, query, onSignOut }: { parts: string[]; query: URLSearchParams; onSignOut: () => void }) {
  const role = useRole().role!;
  const [open, setOpen] = useState(false);
  const allowed = PAGES.filter(page => page.roles.includes(role));
  const [path = '', recordId] = parts;
  const page = allowed.find(item => item.path === path);
  const home = allowed[0]?.path ?? 'invoices';

  useEffect(() => {
    if (!page) navigate(home ? `/app/${home}` : '/app', true);
    else document.title = `${page.label} | Billflow`;
    setOpen(false);
    return () => { document.title = 'Billflow | Secure subscription billing'; };
  }, [page, home, recordId]);

  const link = (item: (typeof PAGES)[number]) => (
    <a key={item.path} href={item.path ? `#/app/${item.path}` : '#/app'} aria-current={item.path === path ? 'page' : undefined}>{item.label}</a>
  );
  const second = allowed.filter(item => item.group === 1);

  return (
    <div className="shell">
      <aside className={`sidebar${open ? ' open' : ''}`}>
        <div className="sidebar-head">
          <a href="#/"><Brand /></a>
          <button type="button" className="icon-btn menu-btn" aria-label="Menu" aria-expanded={open} onClick={() => setOpen(!open)}>
            <Icon path={ICONS.menu} />
          </button>
        </div>
        <nav className="nav" aria-label="Main">
          {allowed.filter(item => item.group === 0).map(link)}
          {second.length > 0 && <hr />}
          {second.map(link)}
        </nav>
        <div className="who">
          <strong>{remembered.get().slug || 'Your workspace'}</strong>
          <small>{ROLE_LABEL[role]}</small>
          <Button variant="link" onClick={onSignOut}>Sign out</Button>
        </div>
      </aside>
      <main className="main" key={`${path}/${recordId ?? ''}`}>
        {!page ? null
          : path === 'customers' ? <Customers customerId={recordId} />
          : path === 'plans' ? <Plans />
          : path === 'subscriptions' ? <Subscriptions openId={recordId} startFor={query.get('new') ?? undefined} />
          : path === 'invoices' ? <Invoices />
          : path === 'stripe' ? <Stripe returned={query.get('return')} />
          : path === 'team' ? <Team />
          : path === 'activity' ? <Activity />
          : <Dashboard />}
      </main>
    </div>
  );
}
