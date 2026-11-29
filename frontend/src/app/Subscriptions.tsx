import { useState } from 'react';
import { api, type Customer, type Plan, type Subscription } from '../api';
import { Button, Confirm, DataTable, Details, Drawer, Empty, errorText, Form, LoadState, Notice, PageHeader, SelectField, Status, useLoad } from '../components/ui';
import { cadence, date, money } from '../lib/format';
import { priceAt } from '../lib/billing';
import { useRole } from '../lib/session';
import { navigate } from '../router';
import CycleBar from './CycleBar';

function NewSubscription({ customers, plans, startFor, onClose, onSaved }: {
  customers: Customer[]; plans: Plan[]; startFor?: string; onClose: () => void; onSaved: () => void;
}) {
  const people = customers.filter(item => item.status === 'ACTIVE');
  const offers = plans.filter(item => item.active && priceAt(item, new Date()));
  const [planId, setPlanId] = useState(offers[0]?.id ?? '');
  const price = priceAt(offers.find(item => item.id === planId), new Date());
  const ready = people.length > 0 && offers.length > 0;
  return (
    <Drawer title="New subscription" onClose={onClose}>
      {!ready && <Notice tone="warn">You need an active customer and a plan with a price in effect today.</Notice>}
      <Form submitLabel="Start subscription" onCancel={onClose} disabled={!ready || !price} onSubmit={async data => {
        await api.validatePrice(planId, price!.id, new Date().toISOString());
        await api.subscribe({ customerId: data.customerId, planId, planPriceId: price!.id });
        onSaved();
        onClose();
      }}>
        <SelectField label="Customer" name="customerId" defaultValue={startFor ?? people[0]?.id}>
          {people.map(item => <option key={item.id} value={item.id}>{item.firstName} {item.lastName} ({item.email})</option>)}
        </SelectField>
        <SelectField label="Plan" name="planId" value={planId} onChange={event => setPlanId(event.target.value)}>
          {offers.map(item => <option key={item.id} value={item.id}>{item.name}, {cadence(item.billingInterval, item.intervalCount).toLowerCase()}</option>)}
        </SelectField>
        {price && <Details items={[['First invoice', money(price.amountMinor, price.currency)], ['Payment due', '7 days after it is created']]} />}
        <Notice>The subscription stays pending until the first payment is confirmed.</Notice>
      </Form>
    </Drawer>
  );
}

function SubscriptionDrawer({ subscriptionId, plans, onClose, onChanged }: {
  subscriptionId: string; plans: Plan[]; onClose: () => void; onChanged: () => void;
}) {
  const { isManager } = useRole();
  const view = useLoad(() => api.subscription(subscriptionId), subscriptionId);
  const [confirming, setConfirming] = useState(false);
  const [changing, setChanging] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const item = view.data;
  const refresh = () => { view.reload(); onChanged(); };

  async function run(action: () => Promise<unknown>) {
    setBusy(true);
    setError('');
    try { await action(); refresh(); setChanging(false); }
    catch (failure) { setError(errorText(failure)); }
    finally { setBusy(false); }
  }

  const live = item && (item.status === 'ACTIVE' || item.status === 'PAST_DUE');
  const plan = plans.find(candidate => candidate.id === item?.planId);
  const canReprice = item?.status === 'ACTIVE' && !item.cancelAtPeriodEnd && plan?.active;
  const next = item && priceAt(plan, new Date(item.currentPeriodEnd));
  const hasNewPrice = next && next.id !== item!.currentPrice.id && next.id !== item!.scheduledPrice?.id;
  const show = (value: Subscription['currentPrice']) => money(value.amountMinor, value.currency);

  return (
    <>
      <Drawer title={item ? `${item.customerName}, ${item.planName}` : 'Subscription'} onClose={onClose}>
        <LoadState {...view} hasData={Boolean(item)} />
        {item && (
          <>
            <CycleBar subscription={item} />
            <Details items={[
              ['Status', <Status key="s" value={item.status} />],
              ['Customer', <a key="c" href={`#/app/customers/${item.customerId}`}>{item.customerEmail}</a>],
              ['Price', show(item.currentPrice)],
              ...(item.scheduledPrice ? [['Next price', `${show(item.scheduledPrice)} from ${date(item.currentPeriodEnd)}`] as [string, string]] : []),
              ['Billing', cadence(item.billingInterval, item.intervalCount)],
              ['Started', date(item.startDate)],
              ['Current period', `${date(item.currentPeriodStart)} to ${date(item.currentPeriodEnd)}`],
            ]} />
            {item.status === 'PENDING' && <Notice>Waiting for the first payment. A pending subscription cannot be changed or canceled.</Notice>}
            {item.status === 'PAST_DUE' && (
              <Notice tone="warn">
                No renewal invoices are created while a subscription is past due.
                {item.cancelAtPeriodEnd && ' The scheduled cancellation will not run until it is paid; use Cancel now to stop it today.'}
              </Notice>
            )}
            {error && <Notice tone="error">{error}</Notice>}

            {isManager && canReprice && !changing && (
              hasNewPrice
                ? <Button variant="primary" onClick={() => setChanging(true)}>Change price at next renewal</Button>
                : <p className="muted">To change the price, first add a price to the plan that is in effect on {date(item.currentPeriodEnd)}.</p>
            )}
            {changing && next && (
              <Notice>
                <p>From {date(item.currentPeriodEnd)} the price becomes <strong>{show(next)}</strong>. The current period keeps {show(item.currentPrice)}.</p>
                <div className="form-actions">
                  <Button onClick={() => setChanging(false)}>Not now</Button>
                  <Button variant="primary" disabled={busy} onClick={() => run(async () => {
                    await api.validatePrice(item.planId, next.id, item.currentPeriodEnd);
                    await api.schedulePrice(item.id, next.id);
                  })}>Schedule price change</Button>
                </div>
              </Notice>
            )}
            {isManager && live && (
              <div className="action-list">
                {item.cancelAtPeriodEnd
                  ? <Button disabled={busy} onClick={() => run(() => api.cancelAtPeriodEnd(item.id, false))}>Keep subscription</Button>
                  : <Button disabled={busy} onClick={() => run(() => api.cancelAtPeriodEnd(item.id, true))}>Cancel at period end</Button>}
                <Button onClick={() => setConfirming(true)}>Cancel now</Button>
              </div>
            )}
          </>
        )}
      </Drawer>
      {confirming && item && (
        <Confirm title="Cancel this subscription now?" confirmLabel="Cancel subscription" onClose={() => setConfirming(false)}
          onConfirm={async () => { await api.cancelNow(item.id); refresh(); }}>
          Billing for {item.customerName} on {item.planName} stops immediately. A canceled subscription cannot be restarted.
          Invoices already issued stay as they are.
        </Confirm>
      )}
    </>
  );
}

export default function Subscriptions({ openId, startFor }: { openId?: string; startFor?: string }) {
  const { isManager } = useRole();
  const view = useLoad(async () => {
    const [subscriptions, customers, plans] = await Promise.all([api.subscriptions(), api.customers(), api.plans()]);
    return { subscriptions, customers, plans };
  });
  const [adding, setAdding] = useState(Boolean(startFor) && isManager);
  const create = isManager && <Button variant="primary" onClick={() => setAdding(true)}>New subscription</Button>;
  return (
    <>
      <PageHeader title="Subscriptions">{create}</PageHeader>
      <LoadState {...view} hasData={Boolean(view.data)} />
      {view.data && (
        <DataTable rows={view.data.subscriptions} searchLabel="Search customer or plan"
          searchOf={row => `${row.customerName} ${row.customerEmail} ${row.planName}`} statusOf={row => row.status}
          statuses={[['ACTIVE', 'Active'], ['PAST_DUE', 'Past due'], ['PENDING', 'Pending'], ['CANCELED', 'Canceled']]}
          onOpen={row => navigate(`/app/subscriptions/${row.id}`)}
          empty={<Empty title="No subscriptions yet">{create || 'A manager can start them.'}</Empty>}
          columns={[
            { header: 'Customer', cell: row => <><span className="strong">{row.customerName}</span><span className="sub">{row.customerEmail}</span></> },
            { header: 'Plan', cell: row => <>{row.planName}<span className="sub">{cadence(row.billingInterval, row.intervalCount)}</span></> },
            { header: 'Price', align: 'right', cell: row => <>{money(row.currentPrice.amountMinor, row.currentPrice.currency)}
              {row.scheduledPrice && <span className="sub">{money(row.scheduledPrice.amountMinor, row.scheduledPrice.currency)} next</span>}</> },
            { header: 'Billing cycle', cell: row => <CycleBar subscription={row} /> },
            { header: 'Status', cell: row => <><Status value={row.status} />
              {row.cancelAtPeriodEnd && row.status !== 'CANCELED' && <span className="sub">Cancels at period end</span>}</> },
          ]} />
      )}
      {view.data && openId && (
        <SubscriptionDrawer subscriptionId={openId} plans={view.data.plans} onChanged={view.reload}
          onClose={() => navigate('/app/subscriptions')} />
      )}
      {view.data && adding && (
        <NewSubscription customers={view.data.customers} plans={view.data.plans} startFor={startFor} onSaved={view.reload}
          onClose={() => { setAdding(false); if (startFor) navigate('/app/subscriptions', true); }} />
      )}
    </>
  );
}
