import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { useApi } from '../../app/providers';
import { ErrorPanel } from '../../components/errorPanel';
import { PageShell } from '../../components/pageShell';
import { formatRemaining } from '../catalog/ListingCard';
import type { CatalogListing } from '../catalog/ListingCard';
import { formatMoney } from '../../lib/money';
import type { Money } from '../../lib/money';

interface ListingDetailView extends Omit<CatalogListing, 'seller'> {
  status: string;
  description: string;
  condition: string;
  images: string[];
  seller: {
    id: string;
    displayName: string;
    city: string | null;
    contact: { email: string | null; phone: string | null } | null;
  };
  auction: {
    currentHighBid: Money | null;
    bidCount: number;
    endsAt: string | null;
    timeRemainingSeconds: number;
    reserveMet: boolean;
  } | null;
  canBid: boolean;
  canBuyNow: boolean;
}

/** FR-604…FR-608: anonymous visitors can inspect everything except contact details and actions. */
export function ListingDetailPage() {
  const { id } = useParams<{ id: string }>();
  const api = useApi();
  const listing = useQuery({
    queryKey: ['listing', id],
    queryFn: () => api.get<ListingDetailView>(`/api/v1/catalog/listings/${id}`),
    enabled: Boolean(id),
  });

  if (listing.isPending) {
    return (
      <PageShell title="Listing">
        <p role="status">Loading listing…</p>
      </PageShell>
    );
  }
  if (listing.isError) {
    return (
      <PageShell title="Listing">
        <ErrorPanel error={listing.error} onRetry={() => void listing.refetch()} />
      </PageShell>
    );
  }

  const item = listing.data;
  const price = item.saleMode === 'AUCTION' ? item.auction?.currentHighBid ?? item.price : item.price;
  const ended = item.auction ? item.auction.timeRemainingSeconds <= 0 : item.status === 'SOLD';

  return (
    <PageShell title={item.title} description={`${item.category.name} · ${item.condition}`}>
      {item.status === 'SOLD' ? <p role="status">This item has been sold.</p> : null}
      {item.images.length > 0 ? (
        <ul className="image-gallery">
          {item.images.map((url) => (
            <li key={url}>
              <img src={url} alt="" />
            </li>
          ))}
        </ul>
      ) : (
        <p>No photos yet.</p>
      )}

      {price ? <p className="listing-detail__price">{formatMoney(price)}</p> : null}
      {item.auction ? (
        <p className="listing-detail__auction">
          {item.auction.bidCount} bid{item.auction.bidCount === 1 ? '' : 's'} ·{' '}
          {ended ? 'Ended' : formatRemaining(item.auction.timeRemainingSeconds)}
          {item.auction.reserveMet ? ' · reserve met' : ''}
        </p>
      ) : null}

      <p>{item.description}</p>

      <section aria-labelledby="seller-heading">
        <h2 id="seller-heading">Seller</h2>
        <p>
          {item.seller.displayName}
          {item.seller.city ? `, ${item.seller.city}` : ''}
        </p>
        {item.seller.contact ? (
          <p>
            {item.seller.contact.email ? <a href={`mailto:${item.seller.contact.email}`}>{item.seller.contact.email}</a> : null}
            {item.seller.contact.phone ? <span> · {item.seller.contact.phone}</span> : null}
          </p>
        ) : (
          <p>
            <Link to="/login">Log in to ask the seller</Link>
          </p>
        )}
      </section>

      {!ended ? (
        <div className="listing-detail__actions">
          {item.saleMode === 'AUCTION' ? (
            <button type="button" disabled={!item.canBid}>
              {item.canBid ? 'Place a bid' : 'Log in to bid'}
            </button>
          ) : null}
          {item.canBuyNow ? (
            <button type="button">Buy now</button>
          ) : item.saleMode === 'FIXED_PRICE' ? (
            <Link to="/login">Log in to buy</Link>
          ) : null}
        </div>
      ) : null}
    </PageShell>
  );
}
