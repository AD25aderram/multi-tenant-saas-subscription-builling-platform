import { useState } from 'react';
import { api, type Interval, type Plan } from '../api';
import { Button, Confirm, DataTable, Details, Drawer, Empty, errorText, Field, Form, LoadState, Notice, PageHeader, SelectField, Status, useLoad } from '../components/ui';
import { cadence, dateTime, money, toLocalInput } from '../lib/format';
import { useRole } from '../lib/session';

function PlanForm({ plan, onClose, onSaved }: { plan?: Plan; onClose: () => void; onSaved: () => void }) {
  return (
    <Drawer title={plan ? 'Edit plan' : 'Create plan'} onClose={onClose}>
      {plan && <Notice>Existing subscriptions keep the billing schedule they started with.</Notice>}
      <Form submitLabel={plan ? 'Save changes' : 'Create plan'} onCancel={onClose} onSubmit={async data => {
        const input = { name: data.name, description: data.description, billingInterval: data.billingInterval as Interval, intervalCount: Number(data.intervalCount) };
        await (plan ? api.updatePlan(plan.id, input) : api.createPlan(input));
        onSaved();
        onClose();
      }}>
        <Field label="Plan name" name="name" maxLength={100} defaultValue={plan?.name} required />
        <div className="field">
          <label htmlFor="plan-description">Description (optional)</label>
          <textarea id="plan-description" name="description" rows={3} defaultValue={plan?.description ?? ''} />
        </div>
        <div className="field-row">
          <SelectField label="Billing unit" name="billingInterval" defaultValue={plan?.billingInterval ?? 'MONTHLY'}>
            <option value="DAILY">Day</option><option value="WEEKLY">Week</option><option value="MONTHLY">Month</option><option value="YEARLY">Year</option>
          </SelectField>
          <Field label="Bill every" name="intervalCount" type="number" min={1} step={1} defaultValue={plan?.intervalCount ?? 1} required hint="Number of units" />
        </div>
      </Form>
    </Drawer>
  );
}

function PriceForm({ plan, onClose, onSaved }: { plan: Plan; onClose: () => void; onSaved: () => void }) {
  // The backend requires a new price to start after the most recently added one.
  const latest = plan.prices[0];
  const now = new Date();
  const earliest = latest && Date.parse(latest.effectiveFrom) >= now.getTime() - 60000
    ? new Date(Date.parse(latest.effectiveFrom) + 60000) : now;
  return (
    <Drawer title={`Add a price to ${plan.name}`} onClose={onClose}>
      <Notice>Prices are never edited. Each change adds a new version, so past invoices keep their amount.</Notice>
      <Form submitLabel="Add price" onCancel={onClose} onSubmit={async data => {
        await api.addPrice(plan.id, {
          amount: data.amount,
          currency: data.currency,
          effectiveFrom: new Date(data.effectiveFrom).toISOString(),
          effectiveUntil: data.effectiveUntil ? new Date(data.effectiveUntil).toISOString() : null,
        });
        onSaved();
        onClose();
      }}>
        <div className="field-row">
          <Field label="Amount" name="amount" type="number" min={0} step="any" inputMode="decimal" required />
          <SelectField label="Currency" name="currency" defaultValue={latest?.currency ?? 'USD'}>
            {Intl.supportedValuesOf('currency').map(code => <option key={code}>{code}</option>)}
          </SelectField>
        </div>
        <Field label="Effective from" name="effectiveFrom" type="datetime-local" defaultValue={toLocalInput(earliest)} required hint="In your local time." />
        <Field label="Effective until (optional)" name="effectiveUntil" type="datetime-local" />
      </Form>
    </Drawer>
  );
}

function PriceCheck({ plan }: { plan: Plan }) {
  const [result, setResult] = useState<{ ok: boolean; text: string } | null>(null);
  return (
    <>
      <h3>Check a price for a date</h3>
      <Form submitLabel="Check" onSubmit={async data => {
        setResult(null);
        try {
          await api.validatePrice(plan.id, data.priceId, new Date(data.at).toISOString());
          setResult({ ok: true, text: 'This price applies at that time.' });
        } catch (error) {
          setResult({ ok: false, text: errorText(error) });
        }
      }}>
        <div className="field-row">
          <SelectField label="Price" name="priceId">
            {plan.prices.map(price => <option key={price.id} value={price.id}>{money(price.amountMinor, price.currency)} from {dateTime(price.effectiveFrom)}</option>)}
          </SelectField>
          <Field label="At" name="at" type="datetime-local" defaultValue={toLocalInput(new Date())} required />
        </div>
      </Form>
      {result && <Notice tone={result.ok ? 'success' : 'warn'}>{result.text}</Notice>}
    </>
  );
}

type Task = 'create' | 'edit' | 'price' | 'deactivate' | null;

export default function Plans() {
  const { isManager } = useRole();
  const view = useLoad(api.plans);
  const [openId, setOpenId] = useState<string | null>(null);
  const [task, setTask] = useState<Task>(null);
  const plan = view.data?.find(item => item.id === openId);
  const close = () => setTask(null);
  const create = isManager && <Button variant="primary" onClick={() => { setOpenId(null); setTask('create'); }}>Create plan</Button>;
  return (
    <>
      <PageHeader title="Plans">{create}</PageHeader>
      <LoadState {...view} hasData={Boolean(view.data)} />
      {view.data && (
        <DataTable rows={view.data} searchLabel="Search plans" searchOf={row => `${row.name} ${row.description ?? ''}`}
          statusOf={row => (row.active ? 'ACTIVE' : 'INACTIVE')} statuses={[['ACTIVE', 'Active'], ['INACTIVE', 'Inactive']]}
          onOpen={row => setOpenId(row.id)}
          empty={<Empty title="No plans yet">{create || 'A manager can create them.'}</Empty>}
          columns={[
            { header: 'Plan', cell: row => <><span className="strong">{row.name}</span><span className="sub">{row.description}</span></> },
            { header: 'Billing', cell: row => cadence(row.billingInterval, row.intervalCount) },
            { header: 'Current price', align: 'right', cell: row => row.currentPrice ? money(row.currentPrice.amountMinor, row.currentPrice.currency) : <span className="muted">None in effect</span> },
            { header: 'Status', cell: row => <Status value={row.active ? 'ACTIVE' : 'INACTIVE'} /> },
          ]} />
      )}

      {plan && !task && (
        <Drawer title={plan.name} onClose={() => setOpenId(null)}>
          {plan.description && <p className="muted">{plan.description}</p>}
          <Details items={[
            ['Status', <Status key="s" value={plan.active ? 'ACTIVE' : 'INACTIVE'} />],
            ['Billing', cadence(plan.billingInterval, plan.intervalCount)],
            ['Current price', plan.currentPrice ? money(plan.currentPrice.amountMinor, plan.currentPrice.currency) : 'None in effect'],
          ]} />
          {isManager && (
            <div className="form-actions">
              {plan.active && <Button onClick={() => setTask('deactivate')}>Deactivate</Button>}
              <Button onClick={() => setTask('edit')}>Edit</Button>
              {plan.active && <Button variant="primary" onClick={() => setTask('price')}>Add price</Button>}
            </div>
          )}
          <h3>Price history</h3>
          {plan.prices.length === 0 ? <p className="muted">No prices yet.</p> : (
            <ul className="price-list">
              {plan.prices.map(price => (
                <li key={price.id}>
                  <span className="strong">{money(price.amountMinor, price.currency)}</span>
                  <span className="sub">From {dateTime(price.effectiveFrom)}{price.effectiveUntil ? ` until ${dateTime(price.effectiveUntil)}` : ''}</span>
                </li>
              ))}
            </ul>
          )}
          {plan.active && plan.prices.length > 0 && <PriceCheck key={plan.id} plan={plan} />}
        </Drawer>
      )}
      {task === 'create' && <PlanForm onClose={close} onSaved={view.reload} />}
      {task === 'edit' && plan && <PlanForm plan={plan} onClose={close} onSaved={view.reload} />}
      {task === 'price' && plan && <PriceForm plan={plan} onClose={close} onSaved={view.reload} />}
      {task === 'deactivate' && plan && (
        <Confirm title={`Deactivate ${plan.name}?`} confirmLabel="Deactivate plan" onClose={close}
          onConfirm={async () => { await api.deactivatePlan(plan.id); view.reload(); }}>
          No new subscriptions or prices can be added, and the plan cannot be reactivated. Existing subscriptions continue to bill.
        </Confirm>
      )}
    </>
  );
}
