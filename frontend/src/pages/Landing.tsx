import { useState } from 'react';
import { Brand, Icon, ICONS } from '../components/ui';
import '../landing.css';

// Every statement on this page describes behaviour in the backend code. Keep it that way:
// no certifications, uptime figures, customer logos or testimonials that do not exist.

const ROLES = ['Administrator', 'Manager', 'Accountant'] as const;
type Level = 'full' | 'view' | 'none';
// Mirrors SecurityConfiguration.
const ACCESS: [string, Record<(typeof ROLES)[number], [Level, string]>][] = [
  ['Customers', { Administrator: ['view', 'View'], Manager: ['full', 'Add, edit, archive'], Accountant: ['none', 'No access'] }],
  ['Plans and prices', { Administrator: ['view', 'View'], Manager: ['full', 'Create and price'], Accountant: ['none', 'No access'] }],
  ['Subscriptions', { Administrator: ['view', 'View'], Manager: ['full', 'Start and cancel'], Accountant: ['none', 'No access'] }],
  ['Invoices', { Administrator: ['view', 'View'], Manager: ['view', 'View'], Accountant: ['view', 'View'] }],
  ['Stripe account', { Administrator: ['full', 'Connect'], Manager: ['view', 'View status'], Accountant: ['none', 'No access'] }],
  ['Team members', { Administrator: ['full', 'Add users'], Manager: ['none', 'No access'], Accountant: ['none', 'No access'] }],
  ['Activity log', { Administrator: ['none', 'No access'], Manager: ['view', 'View'], Accountant: ['none', 'No access'] }],
];

function AccessPanel() {
  const [role, setRole] = useState<(typeof ROLES)[number]>('Accountant');
  return (
    <div className="access">
      <div className="access-head">
        <h2>Try the access rules</h2>
        <p>Pick a role to see what it can open.</p>
      </div>
      <div className="access-roles" role="group" aria-label="Role">
        {ROLES.map(item => <button key={item} type="button" aria-pressed={role === item} onClick={() => setRole(item)}>{item}</button>)}
      </div>
      <ul aria-live="polite">
        {ACCESS.map(([area, levels]) => {
          const [level, label] = levels[role];
          return (
            <li key={area} className={`level-${level}`}>
              <span className="access-icon" key={level}><Icon path={level === 'none' ? ICONS.lock : ICONS.check} size={15} /></span>
              <span>{area}</span>
              <em>{label}</em>
            </li>
          );
        })}
      </ul>
      <p className="access-foot">Enforced by the server on every request, not just hidden in the menu.</p>
    </div>
  );
}

const PROTECTIONS = [
  { icon: ICONS.walls, title: 'Isolated workspaces', text: 'Your workspace is read from your signed session, never from what a browser sends. A record belonging to another company is simply not found.' },
  { icon: ICONS.people, title: 'Three roles, least access', text: 'Administrators set up the account, managers run billing, accountants read invoices. Each request is checked against the role.' },
  { icon: ICONS.lock, title: 'Protected sessions', text: 'Sign-in tokens live in HttpOnly, SameSite=Strict cookies that page scripts cannot read. They are short-lived, and refresh tokens are replaced on every use.' },
  { icon: ICONS.key, title: 'Passwords stay unreadable', text: 'Passwords are stored as BCrypt hashes. Reset links work once, expire after a short time, and sign out existing sessions when used.' },
  { icon: ICONS.card, title: 'Cards never touch Billflow', text: 'Your customers pay on Stripe’s hosted checkout, into your own Stripe account. Payment updates are accepted only with a valid Stripe signature.' },
  { icon: ICONS.list, title: 'A record of changes', text: 'Sign-ins, customer, plan and subscription changes, and confirmed payments are written to an activity log that managers can review.' },
];

const FLOW = [
  ['Start a subscription', 'Choose a customer and a plan. The first invoice is created at once.'],
  ['The link is emailed', 'Once Stripe is connected, your customer receives a secure payment link.'],
  ['They pay on Stripe', 'Checkout is hosted by Stripe and the money goes to your account.'],
  ['Billing updates itself', 'Stripe confirms, the invoice turns paid and the subscription becomes active.'],
];

const jump = (id: string) => () => document.getElementById(id)?.scrollIntoView({ behavior: 'smooth' });

export default function Landing({ signedIn }: { signedIn: boolean }) {
  return (
    <div className="landing">
      <div className="hero-band">
        <header className="landing-nav">
          <Brand />
          <nav aria-label="Page">
            <button type="button" onClick={jump('security')}>Security</button>
            <button type="button" onClick={jump('how')}>How it works</button>
          </nav>
          <div className="landing-nav-actions">
            {signedIn
              ? <a className="btn btn-light" href="#/app">Open workspace</a>
              : <><a className="nav-signin" href="#/sign-in">Sign in</a><a className="btn btn-light" href="#/register">Create workspace</a></>}
          </div>
        </header>
        <section className="hero">
          <div className="hero-copy">
            <h1>Subscription billing with the doors locked.</h1>
            <p>Invoice your customers on schedule and collect through your own Stripe account. Every workspace is isolated, every role is limited, and sensitive changes are recorded.</p>
            <div className="hero-actions">
              <a className="btn btn-mint" href={signedIn ? '#/app' : '#/register'}>{signedIn ? 'Open workspace' : 'Create your workspace'}</a>
              {!signedIn && <a className="btn btn-ghost" href="#/sign-in">Sign in</a>}
            </div>
            <ul className="hero-facts">
              <li><Icon path={ICONS.check} size={16} />Card details handled by Stripe</li>
              <li><Icon path={ICONS.check} size={16} />Passwords hashed with BCrypt</li>
              <li><Icon path={ICONS.check} size={16} />Tenant data kept separate</li>
            </ul>
          </div>
          <AccessPanel />
        </section>
      </div>

      <section className="section" id="security">
        <div className="section-head">
          <h2>How your workspace is protected</h2>
          <p>Specific measures built into the platform, in plain words.</p>
        </div>
        <div className="protections">
          {PROTECTIONS.map(item => (
            <article key={item.title}>
              <span><Icon path={item.icon} size={22} /></span>
              <h3>{item.title}</h3>
              <p>{item.text}</p>
            </article>
          ))}
        </div>
      </section>

      <section className="section section-tint" id="how">
        <div className="section-head">
          <h2>From subscription to paid invoice</h2>
          <p>Four steps, and you only do the first one.</p>
        </div>
        <ol className="flow">
          {FLOW.map(([title, text]) => <li key={title}><h3>{title}</h3><p>{text}</p></li>)}
        </ol>
      </section>

      <section className="closing">
        <h2>Set up your workspace</h2>
        <p>Create the workspace, connect Stripe, then add the manager who runs billing.</p>
        <a className="btn btn-mint" href={signedIn ? '#/app' : '#/register'}>{signedIn ? 'Open workspace' : 'Create your workspace'}</a>
      </section>
      <footer className="landing-footer"><Brand /><span>Multi-tenant subscription billing</span></footer>
    </div>
  );
}
