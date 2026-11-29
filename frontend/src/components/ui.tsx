import { useCallback, useEffect, useId, useRef, useState } from 'react';
import type { ButtonHTMLAttributes, FormEvent, InputHTMLAttributes, ReactNode } from 'react';
import { ApiError } from '../api/client';

export const errorText = (error: unknown) => (error instanceof ApiError ? error.message : 'Something went wrong. Try again.');

/** Load data on mount and whenever `key` changes; keeps old data visible while reloading. */
export function useLoad<T>(loader: () => Promise<T>, key = '') {
  const [state, setState] = useState<{ data?: T; error?: string; loading: boolean }>({ loading: true });
  const [version, setVersion] = useState(0);
  const latest = useRef(loader);
  latest.current = loader;
  useEffect(() => {
    let current = true;
    setState(previous => ({ data: previous.data, loading: true }));
    latest.current().then(
      data => current && setState({ data, loading: false }),
      error => current && setState({ error: errorText(error), loading: false }),
    );
    return () => { current = false; };
  }, [key, version]);
  const reload = useCallback(() => setVersion(value => value + 1), []);
  return { ...state, reload };
}

type ButtonProps = ButtonHTMLAttributes<HTMLButtonElement> & { variant?: 'primary' | 'quiet' | 'danger' | 'link'; small?: boolean };
export function Button({ variant = 'quiet', small, className = '', ...props }: ButtonProps) {
  return <button type="button" className={`btn btn-${variant}${small ? ' btn-small' : ''} ${className}`} {...props} />;
}

type FieldProps = InputHTMLAttributes<HTMLInputElement> & { label: string; hint?: ReactNode };
export function Field({ label, hint, ...props }: FieldProps) {
  const id = useId();
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <input id={id} aria-describedby={hint ? `${id}-hint` : undefined} {...props} />
      {hint && <small id={`${id}-hint`}>{hint}</small>}
    </div>
  );
}

export function SelectField({ label, hint, children, ...props }:
  React.SelectHTMLAttributes<HTMLSelectElement> & { label: string; hint?: ReactNode }) {
  const id = useId();
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <select id={id} {...props}>{children}</select>
      {hint && <small>{hint}</small>}
    </div>
  );
}

export const Notice = ({ tone = 'info', children }: { tone?: 'info' | 'error' | 'success' | 'warn'; children: ReactNode }) =>
  <div className={`notice notice-${tone}`} role={tone === 'error' ? 'alert' : 'status'}>{children}</div>;

/** A form that disables itself while saving and shows the server's message if it fails. */
export function Form({ onSubmit, submitLabel, children, onCancel, wide, disabled }: {
  onSubmit: (data: Record<string, string>) => Promise<void>; submitLabel: string; children: ReactNode;
  onCancel?: () => void; wide?: boolean; disabled?: boolean;
}) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = Object.fromEntries(new FormData(event.currentTarget)) as Record<string, string>;
    setBusy(true);
    setError('');
    try { await onSubmit(data); }
    catch (failure) { setError(failure instanceof ApiError || !(failure instanceof Error) ? errorText(failure) : failure.message); }
    finally { setBusy(false); }
  }
  return (
    <form onSubmit={submit} className="form">
      {children}
      {error && <Notice tone="error">{error}</Notice>}
      <div className="form-actions">
        {onCancel && <Button onClick={onCancel}>Cancel</Button>}
        <Button type="submit" variant="primary" disabled={busy || disabled} className={wide ? 'btn-wide' : ''}>
          {busy ? 'Working…' : submitLabel}
        </Button>
      </div>
    </form>
  );
}

function Dialog({ title, onClose, children, kind }: { title: string; onClose: () => void; children: ReactNode; kind: 'drawer' | 'modal' }) {
  const ref = useRef<HTMLDialogElement>(null);
  const id = useId();
  useEffect(() => {
    const dialog = ref.current!;
    const opener = document.activeElement as HTMLElement | null;
    if (!dialog.open) dialog.showModal();
    return () => { dialog.close(); opener?.focus?.(); };
  }, []);
  return (
    <dialog ref={ref} className={kind} aria-labelledby={id}
      onCancel={event => { event.preventDefault(); onClose(); }}
      onMouseDown={event => { if (event.target === ref.current) onClose(); }}>
      <div className="dialog-body">
        <header>
          <h2 id={id}>{title}</h2>
          <button type="button" className="icon-btn" onClick={onClose} aria-label="Close">×</button>
        </header>
        {children}
      </div>
    </dialog>
  );
}
export const Drawer = (props: { title: string; onClose: () => void; children: ReactNode }) => <Dialog kind="drawer" {...props} />;

export function Confirm({ title, children, confirmLabel, onConfirm, onClose }: {
  title: string; children: ReactNode; confirmLabel: string; onConfirm: () => Promise<void>; onClose: () => void;
}) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  async function confirm() {
    setBusy(true);
    setError('');
    try { await onConfirm(); onClose(); }
    catch (failure) { setError(errorText(failure)); setBusy(false); }
  }
  return (
    <Dialog kind="modal" title={title} onClose={onClose}>
      <p>{children}</p>
      {error && <Notice tone="error">{error}</Notice>}
      <div className="form-actions">
        <Button onClick={onClose}>Keep as is</Button>
        <Button variant="danger" onClick={confirm} disabled={busy}>{busy ? 'Working…' : confirmLabel}</Button>
      </div>
    </Dialog>
  );
}

const STATUS: Record<string, [string, string]> = {
  PAID: ['good', 'Paid'], ACTIVE: ['good', 'Active'], COMPLETE: ['good', 'Complete'], SUCCEEDED: ['good', 'Succeeded'],
  OPEN: ['wait', 'Open'], PENDING: ['wait', 'Pending'],
  OVERDUE: ['bad', 'Overdue'], PAST_DUE: ['bad', 'Past due'],
  VOID: ['off', 'Void'], CANCELED: ['off', 'Canceled'], ARCHIVED: ['off', 'Archived'], INACTIVE: ['off', 'Inactive'],
  DRAFT: ['off', 'Draft'], NOT_STARTED: ['off', 'Not started'],
};
export function Status({ value }: { value: string }) {
  const [tone, label] = STATUS[value] ?? ['off', value];
  return <span className={`status status-${tone}`}>{label}</span>;
}

export const PageHeader = ({ title, children }: { title: string; children?: ReactNode }) =>
  <div className="page-header"><h1>{title}</h1><div className="page-actions">{children}</div></div>;

export const Empty = ({ title, children }: { title: string; children?: ReactNode }) =>
  <div className="empty"><strong>{title}</strong>{children && <div>{children}</div>}</div>;

export function LoadState({ loading, error, hasData, reload }: { loading: boolean; error?: string; hasData: boolean; reload: () => void }) {
  if (error) return <Notice tone="error">{error} <Button variant="link" onClick={reload}>Try again</Button></Notice>;
  if (loading && !hasData) return <div className="skeleton" role="status" aria-label="Loading"><i /><i /><i /></div>;
  return null;
}

export interface Column<T> { header: string; cell: (row: T) => ReactNode; align?: 'right' }

/** Search, status tabs and paging all run in the browser: the list endpoints return everything. */
export function DataTable<T extends { id: string }>({ rows, columns, statusOf, statuses, searchOf, searchLabel, onOpen, empty }: {
  rows: T[]; columns: Column<T>[]; statusOf?: (row: T) => string; statuses?: [string, string][];
  searchOf: (row: T) => string; searchLabel: string; onOpen?: (row: T) => void; empty: ReactNode;
}) {
  const [status, setStatus] = useState('');
  const [query, setQuery] = useState('');
  const [page, setPage] = useState(0);
  const size = 15;
  if (rows.length === 0) return <div className="card">{empty}</div>;
  const needle = query.trim().toLowerCase();
  const filtered = rows.filter(row => (!status || statusOf?.(row) === status) && searchOf(row).toLowerCase().includes(needle));
  const pages = Math.max(1, Math.ceil(filtered.length / size));
  const current = Math.min(page, pages - 1);
  return (
    <>
      <div className="toolbar">
        <div className="tabs" role="group" aria-label="Filter by status">
          {statuses && [['', 'All'] as [string, string], ...statuses].map(([value, label]) => (
            <button key={value} type="button" aria-pressed={status === value} onClick={() => { setStatus(value); setPage(0); }}>
              {label} <span>{value ? rows.filter(row => statusOf?.(row) === value).length : rows.length}</span>
            </button>
          ))}
        </div>
        <input type="search" className="search" aria-label={searchLabel} placeholder={searchLabel} value={query}
          onChange={event => { setQuery(event.target.value); setPage(0); }} />
      </div>
      <div className="card table-wrap">
        <table>
          <thead><tr>{columns.map(column => <th key={column.header} className={column.align}>{column.header}</th>)}</tr></thead>
          <tbody>
            {filtered.slice(current * size, (current + 1) * size).map(row => (
              <tr key={row.id} className={onOpen ? 'clickable' : ''} onClick={onOpen ? () => onOpen(row) : undefined}>
                {columns.map((column, index) => (
                  <td key={column.header} className={column.align}>
                    {index === 0 && onOpen
                      ? <button type="button" className="row-open" onClick={event => { event.stopPropagation(); onOpen(row); }}>{column.cell(row)}</button>
                      : column.cell(row)}
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
        {filtered.length === 0 && <Empty title="Nothing matches">Clear the search or choose another status.</Empty>}
      </div>
      {pages > 1 && (
        <div className="pager">
          <span>Page {current + 1} of {pages}</span>
          <Button small disabled={current === 0} onClick={() => setPage(current - 1)}>Previous</Button>
          <Button small disabled={current + 1 >= pages} onClick={() => setPage(current + 1)}>Next</Button>
        </div>
      )}
    </>
  );
}

export function Details({ items }: { items: [string, ReactNode][] }) {
  return <dl className="details">{items.map(([term, value]) => <div key={term}><dt>{term}</dt><dd>{value}</dd></div>)}</dl>;
}

export const Icon = ({ path, size = 20 }: { path: string; size?: number }) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8"
    strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d={path} /></svg>
);
export const ICONS = {
  shield: 'M12 3l8 3v6c0 4.5-3.2 8-8 9.5C7.2 20 4 16.500 4 12V6z',
  lock: 'M7 11V8a5 5 0 0 1 10 0v3M5 11h14v10H5z',
  check: 'M5 12.5l4.5 4.5L19 7.5',
  walls: 'M3 4h7v16H3zM14 4h7v16h-7z',
  key: 'M14 10a4 4 0 1 0-3.500 4L9 16H7v2H4v-3l6-6',
  card: 'M3 6h18v12H3zM3 10h18',
  list: 'M9 6h11M9 12h11M9 18h11M4 6h.01M4 12h.01M4 18h.01',
  people: 'M9 11a3.500 3.500 0 1 0 0-7 3.500 3.500 0 0 0 0 7zM3 20c0-3.300 2.700-6 6-6s6 2.700 6 6M16 4.500a3.500 3.500 0 0 1 0 6.500M17.500 14.500c2.100.8 3.500 2.900 3.500 5.500',
  menu: 'M4 7h16M4 12h16M4 17h16',
};

export const Brand = () => (
  <span className="brand"><span className="brand-mark"><Icon path={ICONS.shield} size={18} /></span>Billflow</span>
);
