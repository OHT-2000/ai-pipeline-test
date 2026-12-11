import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { useApi } from '../../app/providers';
import { ErrorPanel } from '../../components/errorPanel';
import { PageShell } from '../../components/pageShell';
import { formatMoney } from '../../lib/money';
import type { Money } from '../../lib/money';

export interface ListingSummary {
  id: string;
  title: string;
  price: Money;
}

export interface ListingPage {
  items: ListingSummary[];
  page: number;
  size: number;
  totalItems: number;
}

export function CatalogPage() {
  const api = useApi();
  const query = useQuery({
    queryKey: ['catalog', 1],
    queryFn: () => api.get<ListingPage>('/api/v1/catalog/listings?page=1&size=20'),
  });

  return (
    <PageShell
      title="Browse listings"
      description="Auctions and fixed-price items from sellers on the marketplace."
    >
      {query.isPending ? <p role="status">Loading listings…</p> : null}
      {query.isError ? <ErrorPanel error={query.error} onRetry={() => void query.refetch()} /> : null}
      {query.isSuccess ? (
        query.data.items.length === 0 ? (
          <p>No listings yet.</p>
        ) : (
          <ul className="listing-grid">
            {query.data.items.map((listing) => (
              <li key={listing.id} className="listing-card">
                <h2>
                  <Link to={`/listings/${listing.id}`}>{listing.title}</Link>
                </h2>
                <p>{formatMoney(listing.price)}</p>
              </li>
            ))}
          </ul>
        )
      ) : null}
    </PageShell>
  );
}
