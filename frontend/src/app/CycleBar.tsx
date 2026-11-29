import type { Subscription } from '../api';
import { dateShort } from '../lib/format';

/** Where a subscription is in its current period, and what happens at the end of it. */
export default function CycleBar({ subscription: item }: { subscription: Subscription }) {
  if (item.status === 'CANCELED') return <span className="sub">No further invoices</span>;
  if (item.status === 'PENDING') {
    return <div className="cycle cycle-waiting"><div className="cycle-track" /><div className="cycle-labels">Waiting for first payment</div></div>;
  }
  const start = Date.parse(item.currentPeriodStart);
  const end = Date.parse(item.currentPeriodEnd);
  const share = Math.min(1, Math.max(0, (Date.now() - start) / (end - start)));
  // The hourly billing job only renews ACTIVE subscriptions, so a past-due one has no next invoice.
  const late = item.status === 'PAST_DUE';
  const ending = !late && item.cancelAtPeriodEnd;
  const label = late ? 'Renewal paused until paid'
    : ending ? `Ends ${dateShort(item.currentPeriodEnd)}`
    : end <= Date.now() ? 'Renewal due' : `Next invoice ${dateShort(item.nextBillingDate)}`;
  return (
    <div className={`cycle${late ? ' cycle-late' : ending ? ' cycle-ending' : ''}`}>
      <div className="cycle-track"><div style={{ width: `${share * 100}%` }} /></div>
      <div className="cycle-labels"><span>{dateShort(item.currentPeriodStart)}</span><span>{label}</span></div>
    </div>
  );
}
