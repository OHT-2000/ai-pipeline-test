import { Link } from 'react-router-dom';
import { formatMoney } from '../../lib/money';
import type { Money } from '../../lib/money';

export interface CatalogListing {
  id: string;
  title: string;
  primaryImageUrl: string | null;
  saleMode: string;
  price: Money | null;
  currentHighBid: Money | null;
  bidCount: number;
  endsAt: string | null;
  timeRemainingSeconds: number;
  reserveMet: boolean;
  seller: { id: string; displayName: string; city: string | null; contact: null };
  category: { slug: string; name: string };
}

export function formatRemaining(seconds: number): string {
  if (seconds <= 0) {
    return 'Ended';
  }
  const days = Math.floor(seconds / 86400);
  const hours = Math.floor((seconds % 86400) / 3600);
  const minutes = Math.floor((seconds % 3600) / 60);
  if (days > 0) {
    return `${days}d ${hours}h left`;
  }
  if (hours > 0) {
    return `${hours}h ${minutes}m left`;
  }
  return `${minutes}m left`;
}

export function ListingCard({ listing }: { listing: CatalogListing }) {
  const amount = listing.saleMode === 'AUCTION' ? listing.currentHighBid ?? listing.price : listing.price;
  return (
    <li className="listing-card">
      {listing.primaryImageUrl ? (
        <img src={listing.primaryImageUrl} alt="" className="listing-card__image" />
      ) : null}
      <h2>
        <Link to={`/listings/${listing.id}`}>{listing.title}</Link>
      </h2>
      <p className="listing-card__category">{listing.category.name}</p>
      {amount ? <p className="listing-card__price">{formatMoney(amount)}</p> : null}
      {listing.saleMode === 'AUCTION' ? (
        <p className="listing-card__auction">
          {listing.bidCount} bid{listing.bidCount === 1 ? '' : 's'} · {formatRemaining(listing.timeRemainingSeconds)}
        </p>
      ) : null}
      <p className="listing-card__seller">
        {listing.seller.displayName}
        {listing.seller.city ? `, ${listing.seller.city}` : ''}
      </p>
    </li>
  );
}
