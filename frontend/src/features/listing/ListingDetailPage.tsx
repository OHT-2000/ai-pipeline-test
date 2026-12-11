import { useParams } from 'react-router-dom';
import { PageShell } from '../../components/pageShell';

export function ListingDetailPage() {
  const { id } = useParams<{ id: string }>();
  return (
    <PageShell title="Listing" description="Listing details are delivered by FEAT-005 and FEAT-006.">
      <p>
        Requested listing: <code>{id ?? 'unknown'}</code>
      </p>
    </PageShell>
  );
}
