import { useQuery } from '@tanstack/react-query';
import { useApi } from '../../app/providers';
import { formatMoney } from '../../lib/money';
import type { Money } from '../../lib/money';

interface PublicBid {
  amount: Money;
  placedAt: string;
  bidderDisplayName: string;
}

interface BidPage {
  items: PublicBid[];
  totalElements: number;
}

/** RULE-602: the server sends masked names, so the page never sees a full identity. */
export function BidHistory({ listingId }: { listingId: string }) {
  const api = useApi();
  const bids = useQuery({
    queryKey: ['bids', listingId],
    queryFn: () => api.get<BidPage>(`/api/v1/catalog/listings/${listingId}/bids?page=1&size=20`),
  });

  if (bids.isPending) {
    return <p role="status">Loading bids…</p>;
  }
  if (bids.isError) {
    return <p>Bid history is unavailable right now.</p>;
  }
  if (bids.data.items.length === 0) {
    return <p>No bids yet.</p>;
  }
  return (
    <section aria-labelledby="bids-heading">
      <h2 id="bids-heading">Bids</h2>
      <ol className="bid-history">
        {bids.data.items.map((bid) => (
          <li key={`${bid.placedAt}-${bid.amount.amountMinor}`}>
            <strong>{formatMoney(bid.amount)}</strong> by {bid.bidderDisplayName}{' '}
            <time dateTime={bid.placedAt}>{new Date(bid.placedAt).toLocaleString()}</time>
          </li>
        ))}
      </ol>
    </section>
  );
}
