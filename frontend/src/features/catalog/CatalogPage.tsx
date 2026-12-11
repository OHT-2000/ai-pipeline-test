import { useQuery } from '@tanstack/react-query';
import { useSearchParams } from 'react-router-dom';
import { useApi } from '../../app/providers';
import { ErrorPanel } from '../../components/errorPanel';
import { PageShell } from '../../components/pageShell';
import { ListingCard } from './ListingCard';
import type { CatalogListing } from './ListingCard';

interface CatalogPageView {
  items: CatalogListing[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

const SORTS = [
  ['newest', 'Newest'],
  ['ending_soon', 'Ending soon'],
  ['price_asc', 'Price: low to high'],
  ['price_desc', 'Price: high to low'],
] as const;

/** FR-601…FR-603: the filter state lives in the URL so a result page can be shared. */
export function CatalogPage() {
  const api = useApi();
  const [params, setParams] = useSearchParams();
  const query = params.get('query') ?? '';
  const category = params.get('category') ?? '';
  const saleMode = params.get('saleMode') ?? '';
  const sort = params.get('sort') ?? 'newest';
  const page = Number(params.get('page') ?? '1');

  const search = new URLSearchParams({ page: String(page), size: '20', sort });
  if (query) {
    search.set('query', query);
  }
  if (category) {
    search.set('category', category);
  }
  if (saleMode) {
    search.set('saleMode', saleMode);
  }

  const listings = useQuery({
    queryKey: ['catalog', search.toString()],
    queryFn: () => api.get<CatalogPageView>(`/api/v1/catalog/listings?${search.toString()}`),
  });

  const update = (key: string, value: string) => {
    const next = new URLSearchParams(params);
    if (value) {
      next.set(key, value);
    } else {
      next.delete(key);
    }
    next.delete('page');
    setParams(next);
  };

  return (
    <PageShell title="Browse listings" description="Auctions and fixed-price items from sellers on the marketplace.">
      <form className="form form--inline" onSubmit={(event) => event.preventDefault()}>
        <div className="form__field">
          <label htmlFor="catalog-query">Search</label>
          <input
            id="catalog-query"
            defaultValue={query}
            onChange={(event) => update('query', event.target.value)}
          />
        </div>
        <div className="form__field">
          <label htmlFor="catalog-sale-mode">Sale mode</label>
          <select
            id="catalog-sale-mode"
            value={saleMode}
            onChange={(event) => update('saleMode', event.target.value)}
          >
            <option value="">All</option>
            <option value="FIXED_PRICE">Fixed price</option>
            <option value="AUCTION">Auction</option>
          </select>
        </div>
        <div className="form__field">
          <label htmlFor="catalog-sort">Sort</label>
          <select id="catalog-sort" value={sort} onChange={(event) => update('sort', event.target.value)}>
            {SORTS.map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </select>
        </div>
      </form>

      {listings.isPending ? <p role="status">Loading listings…</p> : null}
      {listings.isError ? (
        <ErrorPanel error={listings.error} onRetry={() => void listings.refetch()} />
      ) : null}
      {listings.isSuccess && listings.data.items.length === 0 ? (
        <p>{query || category || saleMode ? 'No listings match these filters.' : 'No listings yet.'}</p>
      ) : null}
      {listings.isSuccess && listings.data.items.length > 0 ? (
        <>
          <p role="status">{listings.data.totalElements} listings</p>
          <ul className="listing-grid">
            {listings.data.items.map((listing) => (
              <ListingCard key={listing.id} listing={listing} />
            ))}
          </ul>
          {listings.data.totalPages > 1 ? (
            <nav aria-label="Pagination">
              {page > 1 ? (
                <button type="button" onClick={() => setParams({ ...Object.fromEntries(params), page: String(page - 1) })}>
                  Previous page
                </button>
              ) : null}
              <span>
                Page {listings.data.page} of {listings.data.totalPages}
              </span>
              {page < listings.data.totalPages ? (
                <button type="button" onClick={() => setParams({ ...Object.fromEntries(params), page: String(page + 1) })}>
                  Next page
                </button>
              ) : null}
            </nav>
          ) : null}
        </>
      ) : null}
    </PageShell>
  );
}
