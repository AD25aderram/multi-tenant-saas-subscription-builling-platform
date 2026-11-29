import { useEffect, useRef, useState } from 'react';
import { api, type StripeStatus } from '../api';
import { Button, Details, errorText, LoadState, Notice, PageHeader, Status, useLoad } from '../components/ui';
import { useRole } from '../lib/session';

/** `returned` is set when Stripe has just sent the administrator back here. */
export default function Stripe({ returned }: { returned: string | null }) {
  const { isAdmin } = useRole();
  const view = useLoad(api.stripeStatus);
  const [synced, setSynced] = useState<StripeStatus | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');
  const status = synced ?? view.data;

  async function run(action: () => Promise<void>) {
    setBusy(true);
    setError('');
    setMessage('');
    try { await action(); }
    catch (failure) { setError(errorText(failure)); }
    finally { setBusy(false); }
  }
  const synchronize = () => run(async () => {
    setSynced(await api.stripeSynchronize());
    setMessage('Status updated from Stripe.');
  });
  const onboard = () => run(async () => {
    const { url } = await api.stripeOnboarding();
    if (!url.startsWith('https://')) throw new Error('Unexpected onboarding address');
    window.location.assign(url);
  });

  const synchronizedOnReturn = useRef(false);
  useEffect(() => {
    if (returned === 'complete' && isAdmin && !synchronizedOnReturn.current) {
      synchronizedOnReturn.current = true;
      void synchronize();
    }
  }, [returned, isAdmin]);

  const yes = (value: boolean) => (value ? 'Yes' : 'Not yet');
  const complete = status?.onboardingStatus === 'COMPLETE';
  return (
    <>
      <PageHeader title="Stripe account">
        {isAdmin && status?.stripeAccountId && <Button disabled={busy} onClick={synchronize}>Refresh from Stripe</Button>}
        {isAdmin && status && !complete && (
          <Button variant="primary" disabled={busy} onClick={onboard}>{status.stripeAccountId ? 'Continue setup on Stripe' : 'Connect Stripe'}</Button>
        )}
      </PageHeader>
      {returned === 'refresh' && !complete && <Notice tone="warn">The Stripe setup link expired. Choose “Continue setup on Stripe” to get a new one.</Notice>}
      {error && <Notice tone="error">{error}</Notice>}
      {message && <Notice tone="success">{message}</Notice>}
      <LoadState {...view} hasData={Boolean(status)} />
      {status && (
        <section className="card card-pad" style={{ maxWidth: 640 }}>
          <h2>{complete ? 'Ready to collect payments' : 'Setup is not finished'}</h2>
          <p className="muted">
            {complete ? 'Payment links are sent for open invoices, and money goes to this account.'
              : isAdmin ? 'Complete Stripe’s setup so your customers can be sent payment links.'
              : 'Only an administrator can connect or update the Stripe account.'}
          </p>
          <Details items={[
            ['Setup', <Status key="s" value={status.onboardingStatus} />],
            ['Account', status.stripeAccountId ? <code key="a">{status.stripeAccountId}</code> : 'Not connected'],
            ['Can accept charges', yes(status.chargesEnabled)],
            ['Can receive payouts', yes(status.payoutsEnabled)],
            ['Business details submitted', yes(status.detailsSubmitted)],
            ['Stripe requirements', status.requirementsStatus === 'ACTION_REQUIRED' ? 'Action needed' : status.stripeAccountId ? 'Nothing pending' : 'Not checked'],
          ]} />
        </section>
      )}
    </>
  );
}
