import { useState } from 'react';
import type { ReactNode } from 'react';
import { api, type Session } from '../api';
import { Brand, Button, Field, Form, Icon, ICONS, Notice, SelectField } from '../components/ui';
import { remembered } from '../lib/session';
import { navigate } from '../router';

function AuthLayout({ title, intro, children }: { title: string; intro: ReactNode; children: ReactNode }) {
  return (
    <div className="auth">
      <aside className="auth-side">
        <a href="#/"><Brand /></a>
        <div>
          <h2>Your billing data stays yours.</h2>
          <ul>
            {['Each workspace is isolated from every other', 'Access is limited by role', 'Card details are handled by Stripe, not Billflow']
              .map(line => <li key={line}><Icon path={ICONS.check} size={16} />{line}</li>)}
          </ul>
        </div>
        <span />
      </aside>
      <main className="auth-main">
        <div className="auth-box">
          <h1>{title}</h1>
          <p>{intro}</p>
          {children}
        </div>
      </main>
    </div>
  );
}

export function SignIn({ onSignedIn, notice }: { onSignedIn: (session: Session) => void; notice?: string }) {
  const known = remembered.get();
  return (
    <AuthLayout title="Sign in" intro="Use your workspace slug and account details.">
      {notice && <Notice tone="warn">{notice}</Notice>}
      <Form submitLabel="Sign in" wide onSubmit={async data => {
        const session = await api.signIn(data as { tenantSlug: string; email: string; password: string });
        remembered.set(data.tenantSlug.trim().toLowerCase(), data.email.trim());
        onSignedIn(session);
      }}>
        <Field label="Workspace slug" name="tenantSlug" defaultValue={known.slug} autoComplete="organization" required />
        <Field label="Email" name="email" type="email" defaultValue={known.email} autoComplete="username" required />
        <Field label="Password" name="password" type="password" autoComplete="current-password" required />
      </Form>
      <div className="auth-links">
        <a href="#/forgot-password">Forgot your password?</a>
        <a href="#/register">Create a workspace</a>
      </div>
    </AuthLayout>
  );
}

const COUNTRIES = 'AD AE AF AG AL AM AO AR AT AU AZ BA BB BD BE BF BG BH BI BJ BN BO BR BS BT BW BY BZ CA CD CF CG CH CI CL CM CN CO CR CU CV CY CZ DE DJ DK DM DO DZ EC EE EG ER ES ET FI FJ FM FR GA GB GD GE GH GM GN GQ GR GT GW GY HK HN HR HT HU ID IE IL IN IQ IR IS IT JM JO JP KE KG KH KI KM KN KP KR KW KZ LA LB LC LI LK LR LS LT LU LV LY MA MC MD ME MG MH MK ML MM MN MR MT MU MV MW MX MY MZ NA NE NG NI NL NO NP NR NZ OM PA PE PG PH PK PL PS PT PW PY QA RO RS RU RW SA SB SC SD SE SG SI SK SL SM SN SO SR SS ST SV SY SZ TD TG TH TJ TL TM TN TO TR TT TV TW TZ UA UG US UY UZ VA VC VE VN VU WS YE ZA ZM ZW'.split(' ');
const regionNames = new Intl.DisplayNames(['en'], { type: 'region' });
const currencyNames = new Intl.DisplayNames(['en'], { type: 'currency' });

export function Register() {
  const [done, setDone] = useState<{ slug: string; email: string } | null>(null);
  const browserZone = Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC';
  const zones = [...new Set(['UTC', browserZone, ...Intl.supportedValuesOf('timeZone')])];
  if (done) {
    return (
      <AuthLayout title="Workspace created" intro={<>Your workspace <strong>{done.slug}</strong> is ready, with <strong>{done.email}</strong> as administrator.</>}>
        <Notice tone="success">Sign in, connect Stripe, then add a manager to run billing.</Notice>
        <Button variant="primary" onClick={() => navigate('/sign-in')}>Continue to sign in</Button>
      </AuthLayout>
    );
  }
  return (
    <AuthLayout title="Create your workspace" intro="Set up your business and its first administrator.">
      <Form submitLabel="Create workspace" wide onSubmit={async ({ confirmPassword, ...data }) => {
        if (data.password !== confirmPassword) throw new Error('The two passwords do not match.');
        await api.register(data as unknown as Parameters<typeof api.register>[0]);
        const slug = data.tenantSlug.trim().toLowerCase();
        const email = data.adminEmail.trim().toLowerCase();
        remembered.set(slug, email);
        setDone({ slug, email });
      }}>
        <Field label="Business name" name="tenantName" maxLength={150} autoComplete="organization" required />
        <Field label="Workspace slug" name="tenantSlug" maxLength={63} pattern="[a-zA-Z0-9]+(-[a-zA-Z0-9]+)*" placeholder="your-company"
          hint="You type this to sign in. Letters, numbers and single hyphens." required />
        <Field label="Business email" name="tenantEmail" type="email" maxLength={254} required />
        <div className="field-row">
          <SelectField label="Country" name="country" required defaultValue="">
            <option value="" disabled>Choose…</option>
            {COUNTRIES.map(code => [regionNames.of(code)!, code]).sort().map(([name, code]) => <option key={code} value={code}>{name}</option>)}
          </SelectField>
          <SelectField label="Currency" name="currency" required defaultValue="">
            <option value="" disabled>Choose…</option>
            {Intl.supportedValuesOf('currency').map(code => <option key={code} value={code}>{code}, {currencyNames.of(code)}</option>)}
          </SelectField>
        </div>
        <SelectField label="Timezone" name="timezone" required defaultValue={browserZone}>
          {zones.map(zone => <option key={zone}>{zone}</option>)}
        </SelectField>
        <Field label="Administrator email" name="adminEmail" type="email" maxLength={254} autoComplete="username" required />
        <div className="field-row">
          <Field label="Password" name="password" type="password" minLength={8} autoComplete="new-password" required hint="At least 8 characters." />
          <Field label="Confirm password" name="confirmPassword" type="password" minLength={8} autoComplete="new-password" required />
        </div>
      </Form>
      <div className="auth-links"><a href="#/sign-in">Already have a workspace? Sign in</a></div>
    </AuthLayout>
  );
}

export function ForgotPassword() {
  const [message, setMessage] = useState('');
  const known = remembered.get();
  return (
    <AuthLayout title="Reset your password" intro="If your workspace and email match an account, we email a reset link.">
      {message ? <Notice tone="success">{message}</Notice> : (
        <Form submitLabel="Send reset link" wide onSubmit={async data => {
          setMessage((await api.requestPasswordReset(data as { tenantSlug: string; email: string })).message);
        }}>
          <Field label="Workspace slug" name="tenantSlug" defaultValue={known.slug} required />
          <Field label="Email" name="email" type="email" defaultValue={known.email} required />
        </Form>
      )}
      <div className="auth-links"><a href="#/sign-in">Back to sign in</a></div>
    </AuthLayout>
  );
}

export function ResetPassword({ token, onDone }: { token: string; onDone: () => void }) {
  const [done, setDone] = useState(false);
  // Keep the token in memory and take it out of the address bar and history.
  const [secret] = useState(token);
  if (token) window.history.replaceState(null, '', '#password-reset');
  return (
    <AuthLayout title="Choose a new password" intro="Reset links expire and work only once.">
      {done ? <Notice tone="success">Password changed. Sign in with the new one.</Notice>
        : !secret ? <Notice tone="error">This page needs the link from your reset email. Request a new one below.</Notice>
        : (
          <Form submitLabel="Save new password" wide onSubmit={async data => {
            if (data.newPassword !== data.confirm) throw new Error('The two passwords do not match.');
            await api.completePasswordReset({ token: secret, newPassword: data.newPassword });
            setDone(true);
            onDone();
          }}>
            <Field label="New password" name="newPassword" type="password" minLength={8} autoComplete="new-password" required />
            <Field label="Confirm new password" name="confirm" type="password" minLength={8} autoComplete="new-password" required />
          </Form>
        )}
      <div className="auth-links"><a href="#/sign-in">Sign in</a><a href="#/forgot-password">Request another link</a></div>
    </AuthLayout>
  );
}
