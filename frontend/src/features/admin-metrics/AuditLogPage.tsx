import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { useApi } from '../../app/providers';
import { ErrorPanel } from '../../components/errorPanel';
import { PageShell } from '../../components/pageShell';

interface AuditEntry {
  id: string;
  actorId: string | null;
  actorName: string | null;
  action: string;
  targetType: string;
  targetId: string | null;
  reasonCode: string | null;
  notes: string | null;
  createdAt: string;
}

interface AuditPage {
  items: AuditEntry[];
  page: number;
  size: number;
  totalItems: number;
}

const PAGE_SIZE = 20;

/** FR-1205: read-only view of what moderators and admins did. */
export function AuditLogPage() {
  const api = useApi();
  const [targetType, setTargetType] = useState('');
  const [applied, setApplied] = useState('');
  const [page, setPage] = useState(1);

  const query = useQuery({
    queryKey: ['admin-audit', applied, page],
    queryFn: () =>
      api.get<AuditPage>(
        `/api/v1/admin/audit?page=${page}&size=${PAGE_SIZE}${applied ? `&targetType=${encodeURIComponent(applied)}` : ''}`,
      ),
  });

  const lastPage = query.data ? Math.max(1, Math.ceil(query.data.totalItems / PAGE_SIZE)) : 1;

  return (
    <PageShell title="Audit log" description="Who changed what, newest first.">
      <form
        className="form form--inline"
        onSubmit={(event) => {
          event.preventDefault();
          setPage(1);
          setApplied(targetType.trim());
        }}
      >
        <div className="form__field">
          <label htmlFor="audit-target">Target type</label>
          <input
            id="audit-target"
            value={targetType}
            onChange={(event) => setTargetType(event.target.value)}
            placeholder="LISTING"
          />
        </div>
        <button type="submit">Filter</button>
      </form>

      {query.isPending ? <p role="status">Loading the audit log…</p> : null}
      {query.isError ? <ErrorPanel error={query.error} onRetry={() => void query.refetch()} /> : null}

      {query.isSuccess ? (
        query.data.items.length === 0 ? (
          <p>No entries match.</p>
        ) : (
          <>
            <table className="admin-table">
              <caption>{query.data.totalItems} entries</caption>
              <thead>
                <tr>
                  <th scope="col">When</th>
                  <th scope="col">Actor</th>
                  <th scope="col">Action</th>
                  <th scope="col">Target</th>
                  <th scope="col">Notes</th>
                </tr>
              </thead>
              <tbody>
                {query.data.items.map((entry) => (
                  <tr key={entry.id}>
                    <td>{new Date(entry.createdAt).toLocaleString()}</td>
                    <td>{entry.actorName ?? entry.actorId ?? 'system'}</td>
                    <td>{entry.action}</td>
                    <td>
                      {entry.targetType}
                      {entry.targetId ? ` ${entry.targetId}` : ''}
                    </td>
                    <td>{entry.notes ?? entry.reasonCode ?? ''}</td>
                  </tr>
                ))}
              </tbody>
            </table>
            <p>
              <button type="button" className="link-button" disabled={page === 1} onClick={() => setPage(page - 1)}>
                Previous page
              </button>
              <button type="button" className="link-button" disabled={page >= lastPage} onClick={() => setPage(page + 1)}>
                Next page
              </button>
            </p>
          </>
        )
      ) : null}
    </PageShell>
  );
}
