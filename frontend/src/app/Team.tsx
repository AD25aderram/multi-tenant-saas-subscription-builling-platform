import { useRef, useState } from 'react';
import { api, type Role } from '../api';
import { Field, Form, Notice, PageHeader, SelectField } from '../components/ui';
import { ROLE_LABEL } from '../lib/session';

// The API can add a user but cannot list them, so only this visit's additions are shown.
export default function Team() {
  const [added, setAdded] = useState<{ userId: string; email: string; role: Role }[]>([]);
  const form = useRef<HTMLDivElement>(null);
  return (
    <>
      <PageHeader title="Team" />
      <div className="columns">
        <section className="card card-pad" ref={form}>
          <h2>Add a team member</h2>
          <p className="muted">Choose a temporary password and share it with them privately. They can change it with “Forgot your password?” if email is configured.</p>
          <Form submitLabel="Add team member" onSubmit={async data => {
            const user = await api.createUser(data as unknown as { email: string; password: string; role: Role });
            setAdded(list => [user, ...list]);
            form.current?.querySelector('form')?.reset();
          }}>
            <Field label="Email" name="email" type="email" maxLength={254} autoComplete="off" required />
            <Field label="Temporary password" name="password" type="password" minLength={8} autoComplete="new-password" required hint="At least 8 characters." />
            <SelectField label="Role" name="role" defaultValue="TENANT_MANAGER">
              <option value="TENANT_MANAGER">Manager: runs customers, plans and subscriptions</option>
              <option value="TENANT_ACCOUNTANT">Accountant: views invoices only</option>
            </SelectField>
          </Form>
        </section>
        <section className="card card-pad">
          <h2>Added just now</h2>
          {added.length === 0 ? <p className="muted">People you add during this visit appear here. A full team list is not available.</p>
            : added.map(user => <Notice key={user.userId} tone="success">{user.email} added as {ROLE_LABEL[user.role].toLowerCase()}.</Notice>)}
        </section>
      </div>
    </>
  );
}
