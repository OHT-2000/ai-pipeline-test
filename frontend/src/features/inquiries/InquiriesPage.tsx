import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useApi } from '../../app/providers';
import { PageShell } from '../../components/pageShell';
import type { InquiryPage } from './types';

export function InquiriesPage() {
  const api = useApi();
  const [role, setRole] = useState<'buyer' | 'seller'>('buyer');
  const threads = useQuery({
    queryKey: ['inquiries', role],
    queryFn: () => api.get<InquiryPage>(`/api/v1/inquiries?role=${role}&page=1&size=50`),
  });

  return (
    <PageShell title="Your inquiries" description="Conversations stay inside the marketplace.">
      <div role="group" aria-label="Inquiry view" className="tabs">
        <button type="button" aria-pressed={role === 'buyer'} onClick={() => setRole('buyer')}>
          As buyer
        </button>
        <button type="button" aria-pressed={role === 'seller'} onClick={() => setRole('seller')}>
          As seller
        </button>
      </div>

      {threads.isPending ? <p role="status">Loading inquiries…</p> : null}
      {threads.isError ? <p role="alert">Inquiries are unavailable right now.</p> : null}
      {threads.data && threads.data.items.length === 0 ? <p>No conversations yet.</p> : null}
      {threads.data && threads.data.items.length > 0 ? (
        <ul className="inquiry-list">
          {threads.data.items.map((thread) => (
            <li key={thread.id}>
              <Link to={`/inquiries/${thread.id}`}>{thread.listingTitle}</Link>
              <span>{role === 'buyer' ? thread.seller.displayName : thread.buyer.displayName}</span>
              <span>{thread.status === 'CLOSED' ? 'Closed' : 'Open'}</span>
              <span>{thread.messages.length} messages</span>
            </li>
          ))}
        </ul>
      ) : null}
    </PageShell>
  );
}
