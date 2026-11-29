import { useState } from 'react';
import { api, type Customer, type CustomerInput } from '../api';
import { Button, Confirm, DataTable, Details, Drawer, Empty, Field, Form, LoadState, PageHeader, Status, useLoad } from '../components/ui';
import { cadence, money } from '../lib/format';
import { useRole } from '../lib/session';
import { navigate } from '../router';
import CycleBar from './CycleBar';

const fullName = (customer: Customer) => `${customer.firstName} ${customer.lastName}`;

function CustomerForm({ customer, onClose, onSaved }: { customer?: Customer; onClose: () => void; onSaved: () => void }) {
  return (
    <Drawer title={customer ? 'Edit customer' : 'Add customer'} onClose={onClose}>
      <Form submitLabel={customer ? 'Save changes' : 'Add customer'} onCancel={onClose} onSubmit={async data => {
        const input = data as unknown as CustomerInput;
        await (customer ? api.updateCustomer(customer.id, input) : api.createCustomer(input));
        onSaved();
        onClose();
      }}>
        <div className="field-row">
          <Field label="First name" name="firstName" maxLength={100} defaultValue={customer?.firstName} required />
          <Field label="Last name" name="lastName" maxLength={100} defaultValue={customer?.lastName} required />
        </div>
        <Field label="Email" name="email" type="email" maxLength={254} defaultValue={customer?.email} required hint="Payment links are sent here." />
        <Field label="Phone (optional)" name="phone" type="tel" maxLength={30} defaultValue={customer?.phone ?? ''} />
        <Field label="Company (optional)" name="companyName" maxLength={150} defaultValue={customer?.companyName ?? ''} />
      </Form>
    </Drawer>
  );
}

function CustomerDetail({ customerId }: { customerId: string }) {
  const { isManager } = useRole();
  const view = useLoad(async () => {
    const [customer, subscriptions] = await Promise.all([api.customer(customerId), api.subscriptions()]);
    return { customer, subscriptions: subscriptions.filter(item => item.customerId === customerId) };
  }, customerId);
  const [editing, setEditing] = useState(false);
  const [archiving, setArchiving] = useState(false);
  const customer = view.data?.customer;
  return (
    <>
      <div><a href="#/app/customers">Back to customers</a></div>
      <PageHeader title={customer ? fullName(customer) : 'Customer'}>
        {isManager && customer && <Button onClick={() => setEditing(true)}>Edit</Button>}
        {isManager && customer?.status === 'ACTIVE' && <>
          <Button onClick={() => setArchiving(true)}>Archive</Button>
          <Button variant="primary" onClick={() => navigate(`/app/subscriptions?new=${customer.id}`)}>New subscription</Button>
        </>}
      </PageHeader>
      <LoadState {...view} hasData={Boolean(customer)} />
      {view.data && customer && (
        <div className="columns">
          <section className="card">
            <div className="card-pad"><h2>Subscriptions</h2></div>
            {view.data.subscriptions.length === 0 ? <Empty title="No subscriptions" /> : (
              <div className="table-wrap">
                <table>
                  <thead><tr><th>Plan</th><th className="right">Price</th><th>Billing cycle</th><th>Status</th></tr></thead>
                  <tbody>
                    {view.data.subscriptions.map(item => (
                      <tr key={item.id}>
                        <td><a href={`#/app/subscriptions/${item.id}`}>{item.planName}</a><span className="sub">{cadence(item.billingInterval, item.intervalCount)}</span></td>
                        <td className="right">{money(item.currentPrice.amountMinor, item.currentPrice.currency)}</td>
                        <td><CycleBar subscription={item} /></td>
                        <td><Status value={item.status} /></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
          <section className="card card-pad">
            <h2>Details</h2>
            <Details items={[
              ['Status', <Status key="s" value={customer.status} />], ['Email', customer.email],
              ['Phone', customer.phone || 'Not given'], ['Company', customer.companyName || 'Not given'],
            ]} />
          </section>
        </div>
      )}
      {editing && customer && <CustomerForm customer={customer} onClose={() => setEditing(false)} onSaved={view.reload} />}
      {archiving && customer && (
        <Confirm title={`Archive ${fullName(customer)}?`} confirmLabel="Archive customer" onClose={() => setArchiving(false)}
          onConfirm={async () => { await api.archiveCustomer(customer.id); view.reload(); }}>
          Billing history is kept. You cannot start new subscriptions for an archived customer, and archiving cannot be undone.
          Existing subscriptions are not canceled by this; cancel them first if billing should stop.
        </Confirm>
      )}
    </>
  );
}

export default function Customers({ customerId }: { customerId?: string }) {
  return customerId ? <CustomerDetail customerId={customerId} /> : <CustomerList />;
}

function CustomerList() {
  const { isManager } = useRole();
  const view = useLoad(api.customers);
  const [adding, setAdding] = useState(false);
  const add = isManager && <Button variant="primary" onClick={() => setAdding(true)}>Add customer</Button>;
  return (
    <>
      <PageHeader title="Customers">{add}</PageHeader>
      <LoadState {...view} hasData={Boolean(view.data)} />
      {view.data && (
        <DataTable rows={view.data} searchLabel="Search name, email or company"
          searchOf={row => `${fullName(row)} ${row.email} ${row.companyName ?? ''}`}
          statusOf={row => row.status} statuses={[['ACTIVE', 'Active'], ['ARCHIVED', 'Archived']]}
          onOpen={row => navigate(`/app/customers/${row.id}`)}
          empty={<Empty title="No customers yet">{add || 'A manager can add them.'}</Empty>}
          columns={[
            { header: 'Customer', cell: row => <><span className="strong">{fullName(row)}</span><span className="sub">{row.email}</span></> },
            { header: 'Company', cell: row => row.companyName || '' },
            { header: 'Phone', cell: row => row.phone || '' },
            { header: 'Status', cell: row => <Status value={row.status} /> },
          ]} />
      )}
      {adding && <CustomerForm onClose={() => setAdding(false)} onSaved={view.reload} />}
    </>
  );
}
