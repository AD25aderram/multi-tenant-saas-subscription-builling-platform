import { api } from '../api';
import { Empty, LoadState, PageHeader, useLoad, Button } from '../components/ui';
import { date, money, shortInvoice } from '../lib/format';
import { totals } from '../lib/billing';
import { useRole } from '../lib/session';
import { navigate } from '../router';
import CycleBar from './CycleBar';

// There is no dashboard endpoint: everything here is derived from the list endpoints.
export default function Dashboard() {
  const { isAdmin, isManager } = useRole();
  const view = useLoad(async () => {
    const [invoices, subscriptions, customers, plans, stripe] = await Promise.all(
      [api.invoices(), api.subscriptions(), api.customers(), api.plans(), api.stripeStatus()]);
    return { invoices, subscriptions, customers, plans, stripe };
  });
  const data = view.data;

  const waiting = data?.invoices.filter(item => item.status === 'OPEN' || item.status === 'OVERDUE') ?? [];
  const overdue = waiting.filter(item => item.status === 'OVERDUE');
  const count = (status: string) => data?.subscriptions.filter(item => item.status === status).length ?? 0;
  const horizon = Date.now() + 7 * 86400000;
  const upcoming = data?.subscriptions
    .filter(item => item.status === 'ACTIVE' && Date.parse(item.nextBillingDate) <= horizon)
    .sort((a, b) => Date.parse(a.nextBillingDate) - Date.parse(b.nextBillingDate)).slice(0, 6) ?? [];
  const amounts = (rows: typeof waiting) =>
    rows.length ? totals(rows).map(([currency, sum]) => <strong key={currency}>{money(sum, currency)}</strong>) : <strong>None</strong>;
  const plural = (n: number, word: string) => `${n} ${word}${n === 1 ? '' : 's'}`;

  const steps: { title: string; text: string; action: string; to: string }[] = [];
  if (data) {
    if (data.stripe.onboardingStatus !== 'COMPLETE' && isAdmin) {
      steps.push({ title: 'Connect your Stripe account', text: 'Payment links are emailed once Stripe can accept charges.', action: 'Open Stripe setup', to: '/app/stripe' });
    }
    if (data.customers.length === 0 && isAdmin) {
      steps.push({ title: 'Add a manager', text: 'Managers add customers, create plans and start subscriptions. You can only view them.', action: 'Add team member', to: '/app/team' });
    }
    if (isManager && data.customers.length === 0) steps.push({ title: 'Add your first customer', text: 'The person or company you will bill.', action: 'Open customers', to: '/app/customers' });
    if (isManager && !data.plans.some(plan => plan.active && plan.currentPrice)) steps.push({ title: 'Create a plan and give it a price', text: 'A subscription needs a price that is in effect today.', action: 'Open plans', to: '/app/plans' });
    if (isManager && data.subscriptions.length === 0) steps.push({ title: 'Start a subscription', text: 'The first invoice is created immediately.', action: 'Open subscriptions', to: '/app/subscriptions' });
  }

  return (
    <>
      <PageHeader title="Dashboard" />
      <LoadState {...view} hasData={Boolean(data)} />
      {data && (
        <>
          {steps.length > 0 && (
            <section aria-label="Setup">
              <ol className="steps">
                {steps.map(step => (
                  <li key={step.title} className="card card-pad">
                    <div><h3>{step.title}</h3><p>{step.text}</p></div>
                    <Button onClick={() => navigate(step.to)}>{step.action}</Button>
                  </li>
                ))}
              </ol>
            </section>
          )}
          {isManager && data.stripe.onboardingStatus !== 'COMPLETE' && (
            <div className="notice notice-warn">Stripe is not connected yet, so payment links are not being sent. Your administrator can connect it.</div>
          )}
          <section className="card summary" aria-label="Summary">
            <div><span>Waiting to be paid</span>{amounts(waiting)}<span>{plural(waiting.length, 'open or overdue invoice')}</span></div>
            <div className={overdue.length ? 'late' : ''}><span>Of which overdue</span>{amounts(overdue)}<span>{plural(overdue.length, 'invoice')}</span></div>
            <div><span>Active subscriptions</span><strong>{count('ACTIVE')}</strong><span>{count('PENDING')} pending, {count('PAST_DUE')} past due</span></div>
          </section>
          <div className="columns">
            <section className="card">
              <div className="card-pad"><h2>Overdue invoices</h2></div>
              {overdue.length === 0 ? <Empty title="Nothing is overdue" /> : (
                <div className="table-wrap">
                  <table>
                    <thead><tr><th>Invoice</th><th>Customer</th><th>Was due</th><th className="right">Amount</th></tr></thead>
                    <tbody>
                      {overdue.slice(0, 8).map(item => (
                        <tr key={item.id}>
                          <td className="nowrap" title={item.invoiceNumber}>{shortInvoice(item.invoiceNumber)}</td>
                          <td>{item.customerName}</td>
                          <td className="nowrap">{date(item.dueDate)}</td>
                          <td className="right">{money(item.totalMinor, item.currency)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
              {overdue.length > 8 && <div className="card-pad"><a href="#/app/invoices">See all invoices</a></div>}
            </section>
            <section className="card card-pad">
              <h2>Billing in the next 7 days</h2>
              {upcoming.length === 0 ? <p className="muted">No renewals due this week.</p> : (
                <div className="upcoming">
                  {upcoming.map(item => {
                    const price = item.scheduledPrice ?? item.currentPrice;
                    return (
                      <div key={item.id}>
                        <div className="upcoming-top"><a href={`#/app/subscriptions/${item.id}`}>{item.customerName}</a>
                          <span>{item.cancelAtPeriodEnd ? 'Ending' : money(price.amountMinor, price.currency)}</span></div>
                        <CycleBar subscription={item} />
                      </div>
                    );
                  })}
                </div>
              )}
            </section>
          </div>
        </>
      )}
    </>
  );
}
