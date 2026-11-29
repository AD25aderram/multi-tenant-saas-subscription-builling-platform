import { useState } from 'react';
import { api, type Invoice } from '../api';
import { Button, DataTable, Details, Drawer, Empty, LoadState, Notice, PageHeader, Status, useLoad } from '../components/ui';
import { date, money, shortInvoice } from '../lib/format';

function CopyNumber({ value }: { value: string }) {
  const [label, setLabel] = useState('Copy number');
  return (
    <Button small onClick={async () => {
      // The clipboard API exists only on HTTPS and localhost.
      try { await navigator.clipboard.writeText(value); setLabel('Copied'); }
      catch { setLabel('Select the number to copy it'); }
    }}>{label}</Button>
  );
}

// The API has no single-invoice endpoint, so the panel shows the row already loaded.
export default function Invoices() {
  const view = useLoad(api.invoices);
  const [open, setOpen] = useState<Invoice | null>(null);
  return (
    <>
      <PageHeader title="Invoices"><Button onClick={view.reload}>Refresh</Button></PageHeader>
      <p className="muted" style={{ margin: 0 }}>Invoices are created by subscriptions. Payment links are emailed automatically once Stripe is connected.</p>
      <LoadState {...view} hasData={Boolean(view.data)} />
      {view.data && (
        <DataTable rows={view.data} searchLabel="Search number or customer"
          searchOf={row => `${row.invoiceNumber} ${row.customerName}`} statusOf={row => row.status}
          statuses={[['OPEN', 'Open'], ['OVERDUE', 'Overdue'], ['PAID', 'Paid'], ['VOID', 'Void']]}
          onOpen={setOpen}
          empty={<Empty title="No invoices yet">The first one appears when a subscription starts.</Empty>}
          columns={[
            { header: 'Invoice', cell: row => <span className="strong nowrap" title={row.invoiceNumber}>{shortInvoice(row.invoiceNumber)}</span> },
            { header: 'Customer', cell: row => row.customerName },
            { header: 'Issued', cell: row => <span className="nowrap">{date(row.issuedAt)}</span> },
            { header: 'Due', cell: row => <span className="nowrap">{date(row.dueDate)}</span> },
            { header: 'Amount', align: 'right', cell: row => money(row.totalMinor, row.currency) },
            { header: 'Status', cell: row => <Status value={row.status} /> },
          ]} />
      )}
      {open && (
        <Drawer title={`Invoice ${shortInvoice(open.invoiceNumber)}`} onClose={() => setOpen(null)}>
          <Details items={[
            ['Status', <Status key="s" value={open.status} />],
            ['Customer', open.customerName],
            ['Amount', money(open.totalMinor, open.currency)],
            ['Issued', date(open.issuedAt)],
            ['Due', date(open.dueDate)],
            ['Billing period', `${date(open.periodStart)} to ${date(open.periodEnd)}`],
          ]} />
          <div><span className="sub">Full invoice number</span><code>{open.invoiceNumber}</code></div>
          <div><CopyNumber key={open.id} value={open.invoiceNumber} /></div>
          {(open.status === 'OPEN' || open.status === 'OVERDUE') && (
            <Notice>The status changes to paid when Stripe confirms the payment.</Notice>
          )}
        </Drawer>
      )}
    </>
  );
}
