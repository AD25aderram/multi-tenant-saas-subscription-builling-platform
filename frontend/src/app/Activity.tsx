import { useState } from 'react';
import { api, type AuditEntry } from '../api';
import { Button, Empty, LoadState, PageHeader, useLoad } from '../components/ui';
import { dateTime, humanize } from '../lib/format';

function pretty(value: string) {
  try { return JSON.stringify(JSON.parse(value), null, 2); } catch { return value; }
}

function Change({ entry }: { entry: AuditEntry }) {
  if (!entry.beforeState && !entry.afterState) return null;
  return (
    <details>
      <summary>Show values</summary>
      {entry.beforeState && <><span className="sub">Before</span><pre>{pretty(entry.beforeState)}</pre></>}
      {entry.afterState && <><span className="sub">After</span><pre>{pretty(entry.afterState)}</pre></>}
    </details>
  );
}

// The only list the server pages itself.
export default function Activity() {
  const [page, setPage] = useState(0);
  const view = useLoad(() => api.auditLogs(page, 25), String(page));
  const data = view.data;
  return (
    <>
      <PageHeader title="Activity log"><Button onClick={view.reload}>Refresh</Button></PageHeader>
      <LoadState {...view} hasData={Boolean(data)} />
      {data && (data.content.length === 0 ? <div className="card"><Empty title="No activity yet" /></div> : (
        <>
          <div className="card table-wrap">
            <table>
              <thead><tr><th>When</th><th>What happened</th><th>By</th><th>Record</th><th>Change</th></tr></thead>
              <tbody>
                {data.content.map(entry => (
                  <tr key={entry.id}>
                    <td className="nowrap">{dateTime(entry.createdAt)}</td>
                    <td className="strong">{humanize(entry.action)}</td>
                    <td>{entry.actorEmail || 'System'}</td>
                    <td>{entry.entityType}{entry.entityId && <span className="sub" title={entry.entityId}>{entry.entityId.slice(0, 8)}</span>}</td>
                    <td><Change entry={entry} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="pager">
            <span>Page {data.page + 1} of {Math.max(1, data.totalPages)}, {data.totalElements} entries</span>
            <Button small disabled={view.loading || page === 0} onClick={() => setPage(page - 1)}>Newer</Button>
            <Button small disabled={view.loading || page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>Older</Button>
          </div>
        </>
      ))}
    </>
  );
}
