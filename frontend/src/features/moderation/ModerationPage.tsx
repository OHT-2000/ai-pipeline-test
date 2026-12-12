import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useApi } from '../../app/providers';
import { PageShell } from '../../components/pageShell';
import { ApiError } from '../../lib/errors';
import type { ReportPage, ReportView } from './types';

export function ModerationPage() {
  const api = useApi();
  const queryClient = useQueryClient();
  const [notice, setNotice] = useState<string | null>(null);
  const [failure, setFailure] = useState<string | null>(null);

  const reports = useQuery({
    queryKey: ['moderation-reports', 'OPEN'],
    queryFn: () => api.get<ReportPage>('/api/v1/moderation/reports?status=OPEN&page=1&size=50'),
  });

  const after = (message: string) => {
    setFailure(null);
    setNotice(message);
    void queryClient.invalidateQueries({ queryKey: ['moderation-reports'] });
  };

  const resolve = useMutation({
    mutationFn: ({ id, outcome }: { id: string; outcome: 'ACTIONED' | 'DISMISSED' }) =>
      api.post<ReportView>(`/api/v1/moderation/reports/${id}/resolve`, { outcome, notes: 'Reviewed' }),
    onSuccess: (_report, variables) =>
      after(variables.outcome === 'DISMISSED' ? 'Report dismissed.' : 'Report actioned.'),
    onError: (error) =>
      setFailure(error instanceof ApiError ? error.userMessage : 'The report could not be resolved.'),
  });

  const hide = useMutation({
    mutationFn: (report: ReportView) =>
      api.post<{ listingId: string; status: string }>(
        `/api/v1/moderation/listings/${report.listingId}/hide`,
        { reasonCode: report.reasonCode, notes: `Hidden from report ${report.id}` },
      ),
    onSuccess: () => after('Listing hidden.'),
    onError: (error) =>
      setFailure(error instanceof ApiError ? error.userMessage : 'The listing could not be hidden.'),
  });

  const busy = resolve.isPending || hide.isPending;

  return (
    <PageShell title="Moderation" description="Open reports, newest first.">
      {reports.isPending ? <p role="status">Loading reports…</p> : null}
      {reports.isError ? <p role="alert">Reports are unavailable right now.</p> : null}
      {notice ? <p role="status">{notice}</p> : null}
      {failure ? (
        <p role="alert" className="form__error">
          {failure}
        </p>
      ) : null}

      {reports.data && reports.data.items.length === 0 ? <p>No open reports.</p> : null}

      {reports.data && reports.data.items.length > 0 ? (
        <ul className="report-list">
          {reports.data.items.map((report) => (
            <li key={report.id}>
              <h2>{report.listingTitle}</h2>
              <p>
                {report.reasonCode} · reported by {report.reporterName} on{' '}
                <time dateTime={report.createdAt}>{new Date(report.createdAt).toLocaleString()}</time>
              </p>
              {report.details ? <p>{report.details}</p> : null}
              <div className="report-list__actions">
                <button type="button" disabled={busy} onClick={() => hide.mutate(report)}>
                  Hide listing
                </button>
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => resolve.mutate({ id: report.id, outcome: 'ACTIONED' })}
                >
                  Action report
                </button>
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => resolve.mutate({ id: report.id, outcome: 'DISMISSED' })}
                >
                  Dismiss
                </button>
              </div>
            </li>
          ))}
        </ul>
      ) : null}
    </PageShell>
  );
}
