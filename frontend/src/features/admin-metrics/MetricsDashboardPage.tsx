import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { useApi } from '../../app/providers';
import { ErrorPanel } from '../../components/errorPanel';
import { PageShell } from '../../components/pageShell';

interface Point {
  date: string;
  value: number;
}

interface Series {
  name: string;
  points: Point[];
}

interface MetricsResponse {
  from: string;
  to: string;
  metrics: Series[];
}

const LABELS: Record<string, string> = {
  registrations_total: 'Registrations',
  listings_published_total: 'Listings published',
  bids_accepted_total: 'Bids accepted',
  orders_paid_total: 'Orders paid',
  banner_impressions_total: 'Banner impressions',
  banner_clicks_total: 'Banner clicks',
};

function label(name: string): string {
  return LABELS[name] ?? name;
}

/** FR-1204: aggregated counters per UTC day, no individual is identifiable. */
export function MetricsDashboardPage() {
  const api = useApi();
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');

  const params = new URLSearchParams();
  if (from) params.set('from', from);
  if (to) params.set('to', to);
  const suffix = params.toString() ? `?${params.toString()}` : '';

  const query = useQuery({
    queryKey: ['admin-metrics', from, to],
    queryFn: () => api.get<MetricsResponse>(`/api/v1/admin/metrics${suffix}`),
  });

  const days = query.data
    ? [...new Set(query.data.metrics.flatMap((series) => series.points.map((point) => point.date)))].sort()
    : [];

  const valueFor = (series: Series, day: string) =>
    series.points.find((point) => point.date === day)?.value ?? 0;

  return (
    <PageShell
      title="Metrics"
      description="Daily business counters. Each figure is an aggregate for the UTC day."
    >
      <form className="form form--inline" onSubmit={(event) => event.preventDefault()}>
        <div className="form__field">
          <label htmlFor="metrics-from">From</label>
          <input id="metrics-from" type="date" value={from} onChange={(event) => setFrom(event.target.value)} />
        </div>
        <div className="form__field">
          <label htmlFor="metrics-to">To</label>
          <input id="metrics-to" type="date" value={to} onChange={(event) => setTo(event.target.value)} />
        </div>
      </form>

      {query.isPending ? <p role="status">Loading metrics…</p> : null}
      {query.isError ? <ErrorPanel error={query.error} onRetry={() => void query.refetch()} /> : null}

      {query.isSuccess ? (
        days.length === 0 ? (
          <p>No activity in this range.</p>
        ) : (
          <table className="admin-table">
            <caption>
              {query.data.from} to {query.data.to}
            </caption>
            <thead>
              <tr>
                <th scope="col">Day</th>
                {query.data.metrics.map((series) => (
                  <th key={series.name} scope="col">
                    {label(series.name)}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {days.map((day) => (
                <tr key={day}>
                  <td>{day}</td>
                  {query.data.metrics.map((series) => (
                    <td key={series.name}>{valueFor(series, day)}</td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        )
      ) : null}
    </PageShell>
  );
}
