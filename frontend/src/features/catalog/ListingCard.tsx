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
  const ended = listing.saleMode === 'AUCTION' && listing.timeRemainingSeconds <= 0;
  return (
    <li className="listing-card">
      <Link to={`/listings/${listing.id}`} tabIndex={-1} aria-hidden="true">
        <div
          className={
            listing.primaryImageUrl
              ? 'listing-card__image'
              : 'listing-card__image listing-card__image--empty'
          }
        >
          {listing.primaryImageUrl ? (
            <img src={listing.primaryImageUrl} alt="" loading="lazy" />
          ) : null}
        </div>
      </Link>
      <div className="listing-card__body">
        <p className="listing-card__category">{listing.category.name}</p>
        <h2>
          <Link to={`/listings/${listing.id}`}>{listing.title}</Link>
        </h2>
        {amount ? <p className="listing-card__price">{formatMoney(amount)}</p> : null}
        {listing.saleMode === 'AUCTION' ? (
          <p className="listing-card__auction">
            {ended
              ? 'Auction ended'
              : `${listing.bidCount} bid${listing.bidCount === 1 ? '' : 's'} · ${formatRemaining(listing.timeRemainingSeconds)}`}
          </p>
        ) : (
          <span className="badge">Buy now</span>
        )}
        <p className="listing-card__seller">
          {listing.seller.displayName}
          {listing.seller.city ? `, ${listing.seller.city}` : ''}
        </p>
      </div>
    </li>
  );
}
