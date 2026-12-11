import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useApi } from '../../app/providers';
import { PageShell } from '../../components/pageShell';
import { ApiError, messageForCode } from '../../lib/errors';

interface Category {
  id: string;
  slug: string;
  name: string;
}

interface ListingSummary {
  id: string;
  title: string;
  status: string;
  version: number;
  price: { amountMinor: number; currency: string } | null;
  images: { id: string; previewUrl: string; primary: boolean }[];
}

interface ListingPage {
  items: ListingSummary[];
  page: number;
  size: number;
  totalItems: number;
}

const EMPTY_FORM = {
  title: '',
  description: '',
  categoryId: '',
  condition: 'GOOD',
  saleMode: 'FIXED_PRICE',
  price: '',
  auctionEndsAt: '',
  auctionStart: '',
  auctionIncrement: '',
};

export function SellPage() {
  const api = useApi();
  const queryClient = useQueryClient();
  const [form, setForm] = useState(EMPTY_FORM);
  const [failure, setFailure] = useState<string | null>(null);

  const categories = useQuery({
    queryKey: ['categories'],
    queryFn: () => api.get<Category[]>('/api/v1/categories'),
  });

  const mine = useQuery({
    queryKey: ['my-listings'],
    queryFn: () => api.get<ListingPage>('/api/v1/listings/mine?page=1&size=20'),
  });

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ['my-listings'] });
  const fail = (error: unknown) =>
    setFailure(
      error instanceof ApiError
        ? messageForCode(error.code)
        : error instanceof Error
          ? error.message
          : 'Something went wrong.',
    );

  const create = useMutation({
    mutationFn: () =>
      api.post<ListingSummary>('/api/v1/listings', {
        title: form.title,
        description: form.description,
        categoryId: form.categoryId,
        condition: form.condition,
        saleMode: form.saleMode,
        price:
          form.saleMode === 'FIXED_PRICE'
            ? { amountMinor: Math.round(Number(form.price) * 100), currency: 'EUR' }
            : undefined,
        auction:
          form.saleMode === 'AUCTION'
            ? {
                startPrice: { amountMinor: Math.round(Number(form.auctionStart) * 100), currency: 'EUR' },
                minimumIncrement: { amountMinor: Math.round(Number(form.auctionIncrement) * 100), currency: 'EUR' },
                endsAt: new Date(form.auctionEndsAt).toISOString(),
              }
            : undefined,
      }),
    onSuccess: () => {
      setForm(EMPTY_FORM);
      setFailure(null);
      void invalidate();
    },
    onError: fail,
  });

  const publish = useMutation({
    mutationFn: (listing: ListingSummary) =>
      api.post<ListingSummary>(`/api/v1/listings/${listing.id}/publish`, { version: listing.version }),
    onSuccess: () => void invalidate(),
    onError: fail,
  });

  const archive = useMutation({
    mutationFn: (listing: ListingSummary) =>
      api.post<ListingSummary>(`/api/v1/listings/${listing.id}/archive`, { version: listing.version }),
    onSuccess: () => void invalidate(),
    onError: fail,
  });

  const remove = useMutation({
    mutationFn: (listing: ListingSummary) => api.delete<void>(`/api/v1/listings/${listing.id}`),
    onSuccess: () => void invalidate(),
    onError: fail,
  });

  const items = mine.data?.items ?? [];

  return (
    <PageShell title="Sell an item" description="Draft a listing, add a photo, then publish it.">
      {failure ? (
        <p role="alert" className="form__error">
          {failure}
        </p>
      ) : null}

      <form
        className="form"
        onSubmit={(event) => {
          event.preventDefault();
          create.mutate();
        }}
      >
        <div className="form__field">
          <label htmlFor="title">Title</label>
          <input
            id="title"
            value={form.title}
            onChange={(event) => setForm({ ...form, title: event.target.value })}
          />
        </div>
        <div className="form__field">
          <label htmlFor="description">Description</label>
          <textarea
            id="description"
            value={form.description}
            onChange={(event) => setForm({ ...form, description: event.target.value })}
          />
        </div>
        <div className="form__field">
          <label htmlFor="category">Category</label>
          <select
            id="category"
            value={form.categoryId}
            onChange={(event) => setForm({ ...form, categoryId: event.target.value })}
          >
            <option value="">Choose a category</option>
            {(categories.data ?? []).map((category) => (
              <option key={category.id} value={category.id}>
                {category.name}
              </option>
            ))}
          </select>
        </div>
        <div className="form__field">
          <label htmlFor="sale-mode">Sale mode</label>
          <select
            id="sale-mode"
            value={form.saleMode}
            onChange={(event) => setForm({ ...form, saleMode: event.target.value })}
          >
            <option value="FIXED_PRICE">Fixed price</option>
            <option value="AUCTION">Auction</option>
          </select>
        </div>
        {form.saleMode === 'FIXED_PRICE' ? (
          <div className="form__field">
            <label htmlFor="price">Price in EUR</label>
            <input
              id="price"
              type="number"
              step="0.01"
              value={form.price}
              onChange={(event) => setForm({ ...form, price: event.target.value })}
            />
          </div>
        ) : (
          <>
            <div className="form__field">
              <label htmlFor="auction-start">Starting price in EUR</label>
              <input
                id="auction-start"
                type="number"
                step="0.01"
                value={form.auctionStart}
                onChange={(event) => setForm({ ...form, auctionStart: event.target.value })}
              />
            </div>
            <div className="form__field">
              <label htmlFor="auction-increment">Minimum increment in EUR</label>
              <input
                id="auction-increment"
                type="number"
                step="0.01"
                value={form.auctionIncrement}
                onChange={(event) => setForm({ ...form, auctionIncrement: event.target.value })}
              />
            </div>
            <div className="form__field">
              <label htmlFor="auction-ends">Auction ends</label>
              <input
                id="auction-ends"
                type="datetime-local"
                value={form.auctionEndsAt}
                onChange={(event) => setForm({ ...form, auctionEndsAt: event.target.value })}
              />
            </div>
          </>
        )}
        <button type="submit" disabled={create.isPending}>
          Save draft
        </button>
      </form>

      <h2>My listings</h2>
      {items.length === 0 ? <p>No listings yet.</p> : null}
      <ul className="listing-list">
        {items.map((listing) => (
          <li key={listing.id}>
            <strong>{listing.title}</strong> — {listing.status}
            {listing.price ? ` — ${(listing.price.amountMinor / 100).toFixed(2)} ${listing.price.currency}` : ''}
            {listing.status === 'DRAFT' ? (
              <button type="button" onClick={() => publish.mutate(listing)}>
                Publish {listing.title}
              </button>
            ) : null}
            {listing.status === 'ACTIVE' ? (
              <button type="button" onClick={() => archive.mutate(listing)}>
                Archive {listing.title}
              </button>
            ) : null}
            {listing.status === 'DRAFT' ? (
              <button type="button" onClick={() => remove.mutate(listing)}>
                Delete {listing.title}
              </button>
            ) : null}
          </li>
        ))}
      </ul>
    </PageShell>
  );
}
