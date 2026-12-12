import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useRef, useState } from 'react';
import { useApi } from '../../app/providers';
import { PageShell } from '../../components/pageShell';
import { ApiError, messageForCode } from '../../lib/errors';

interface Category {
  id: string;
  slug: string;
  name: string;
}

interface ListingImage {
  id: string;
  previewUrl: string;
  primary: boolean;
}

interface ListingSummary {
  id: string;
  title: string;
  status: string;
  version: number;
  price: { amountMinor: number; currency: string } | null;
  images: ListingImage[];
}

interface ListingPage {
  items: ListingSummary[];
  page: number;
  size: number;
  totalItems: number;
}

interface UploadIntent {
  mediaId: string;
  objectKey: string;
  uploadUrl: string;
  expiresAt: string;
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

const MAX_IMAGE_BYTES = 5 * 1024 * 1024;
const MAX_IMAGES = 8;

/** FR-503/FR-504: the browser uploads straight to storage, then tells the API the upload finished. */
async function uploadOne(
  api: ReturnType<typeof useApi>,
  file: File,
): Promise<string> {
  if (file.size > MAX_IMAGE_BYTES) {
    throw new Error(`${file.name} is larger than 5 MB.`);
  }
  const intent = await api.post<UploadIntent>('/api/v1/media/uploads', {
    fileName: file.name,
    contentType: file.type || 'image/jpeg',
    byteSize: file.size,
  });
  let put: Response;
  try {
    put = await fetch(intent.uploadUrl, {
      method: 'PUT',
      headers: { 'Content-Type': file.type || 'image/jpeg' },
      body: file,
    });
  } catch {
    throw new Error(
      'Could not reach the image store. The upload URL points at a host this browser cannot use — ' +
        'check that storage is running and that it allows uploads from this origin.',
    );
  }
  if (!put.ok) {
    throw new Error(`The image store refused ${file.name} (${put.status}).`);
  }
  await api.post(`/api/v1/media/${intent.mediaId}/complete`, {});
  return intent.mediaId;
}

export function SellPage() {
  const api = useApi();
  const queryClient = useQueryClient();
  const fileInput = useRef<HTMLInputElement>(null);
  const [form, setForm] = useState(EMPTY_FORM);
  const [files, setFiles] = useState<File[]>([]);
  const [previews, setPreviews] = useState<string[]>([]);
  const [failure, setFailure] = useState<string | null>(null);
  const [progress, setProgress] = useState<string | null>(null);

  const categories = useQuery({
    queryKey: ['categories'],
    queryFn: () => api.get<Category[]>('/api/v1/categories'),
  });

  const mine = useQuery({
    queryKey: ['my-listings'],
    queryFn: () => api.get<ListingPage>('/api/v1/listings/mine?page=1&size=20'),
  });

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ['my-listings'] });
  const fail = (error: unknown) => {
    setProgress(null);
    setFailure(
      error instanceof ApiError
        ? messageForCode(error.code)
        : error instanceof Error
          ? error.message
          : 'Something went wrong.',
    );
  };

  const addFiles = (chosen: FileList | null) => {
    if (!chosen || chosen.length === 0) {
      return;
    }
    const next = [...files, ...Array.from(chosen)].slice(0, MAX_IMAGES);
    setFiles(next);
    setPreviews(next.map((file) => URL.createObjectURL(file)));
  };

  const create = useMutation({
    mutationFn: async () => {
      const listing = await api.post<ListingSummary>('/api/v1/listings', {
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
                minimumIncrement: {
                  amountMinor: Math.round(Number(form.auctionIncrement) * 100),
                  currency: 'EUR',
                },
                endsAt: new Date(form.auctionEndsAt).toISOString(),
              }
            : undefined,
      });

      for (let index = 0; index < files.length; index += 1) {
        setProgress(`Uploading photo ${index + 1} of ${files.length}…`);
        const mediaId = await uploadOne(api, files[index]);
        await api.post(`/api/v1/listings/${listing.id}/images`, {
          mediaId,
          primary: index === 0,
        });
      }
      return listing;
    },
    onSuccess: () => {
      setForm(EMPTY_FORM);
      setFiles([]);
      setPreviews([]);
      setFailure(null);
      setProgress('Draft saved with photos. Publish it below when you are ready.');
      void invalidate();
    },
    onError: fail,
  });

  const publish = useMutation({
    mutationFn: (listing: ListingSummary) =>
      api.post<ListingSummary>(`/api/v1/listings/${listing.id}/publish`, { version: listing.version }),
    onSuccess: () => {
      setFailure(null);
      setProgress('Published — it is now in the catalogue.');
      void invalidate();
    },
    onError: (error) => {
      if (error instanceof ApiError && error.code === 'MARKETPLACE_LISTING_NOT_PUBLISHABLE') {
        setFailure('This listing is missing something it needs: add at least one photo before publishing.');
        return;
      }
      fail(error);
    },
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
    <PageShell
      title="Sell something"
      description="Photograph the item, describe it honestly, and choose a fixed price or an auction."
    >
      {failure ? (
        <p role="alert" className="form__error">
          {failure}
        </p>
      ) : null}
      {progress ? (
        <p role="status" className="form__success">
          {progress}
        </p>
      ) : null}

      <form
        className="form"
        onSubmit={(event) => {
          event.preventDefault();
          setFailure(null);
          create.mutate();
        }}
      >
        <div className="form__field form__field--wide">
          <label htmlFor="title">Title</label>
          <input
            id="title"
            required
            minLength={5}
            maxLength={120}
            placeholder="Nikon FM2 with 50mm lens"
            value={form.title}
            onChange={(event) => setForm({ ...form, title: event.target.value })}
          />
          <p className="form__hint">5 to 120 characters. Say what it is, not just “camera”.</p>
        </div>

        <div className="form__field form__field--wide">
          <label htmlFor="description">Description</label>
          <textarea
            id="description"
            required
            minLength={20}
            maxLength={4000}
            placeholder="Condition, age, what is included, and anything a buyer should know."
            value={form.description}
            onChange={(event) => setForm({ ...form, description: event.target.value })}
          />
          <p className="form__hint">At least 20 characters. Mention flaws — buyers do notice.</p>
        </div>

        <div className="form__field">
          <label htmlFor="category">Category</label>
          <select
            id="category"
            required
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
          <label htmlFor="condition">Condition</label>
          <select
            id="condition"
            value={form.condition}
            onChange={(event) => setForm({ ...form, condition: event.target.value })}
          >
            <option value="NEW">New</option>
            <option value="LIKE_NEW">Like new</option>
            <option value="GOOD">Good</option>
            <option value="FAIR">Fair</option>
            <option value="POOR">Poor</option>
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
              min="0.01"
              step="0.01"
              required
              placeholder="120.00"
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
                min="0.01"
                step="0.01"
                required
                value={form.auctionStart}
                onChange={(event) => setForm({ ...form, auctionStart: event.target.value })}
              />
            </div>
            <div className="form__field">
              <label htmlFor="auction-increment">Minimum increment in EUR</label>
              <input
                id="auction-increment"
                type="number"
                min="0.01"
                step="0.01"
                required
                value={form.auctionIncrement}
                onChange={(event) => setForm({ ...form, auctionIncrement: event.target.value })}
              />
            </div>
            <div className="form__field">
              <label htmlFor="auction-ends">Auction ends</label>
              <input
                id="auction-ends"
                type="datetime-local"
                required
                value={form.auctionEndsAt}
                onChange={(event) => setForm({ ...form, auctionEndsAt: event.target.value })}
              />
            </div>
          </>
        )}

        <label className="dropzone" htmlFor="photos">
          <input
            ref={fileInput}
            id="photos"
            type="file"
            accept="image/png,image/jpeg,image/webp"
            multiple
            onChange={(event) => addFiles(event.target.files)}
          />
          <span className="dropzone__title">Add photos</span>
          <span>Drag them here or click to choose. Up to {MAX_IMAGES}, 5 MB each.</span>
          <span className="form__hint">The first photo becomes the thumbnail buyers see.</span>
        </label>

        {previews.length > 0 ? (
          <ul className="thumb-strip">
            {previews.map((src, index) => (
              <li key={src} className="thumb">
                <img src={src} alt={`Photo ${index + 1} of the item`} />
              </li>
            ))}
          </ul>
        ) : null}

        <div className="form__field form__field--wide">
          <button type="submit" disabled={create.isPending}>
            {create.isPending ? 'Saving…' : 'Save draft'}
          </button>
        </div>
      </form>

      <div className="section-head">
        <h2>My listings</h2>
        <span className="muted">{items.length} shown</span>
      </div>

      {items.length === 0 ? (
        <div className="empty-state">
          <h2>Nothing listed yet</h2>
          <p>Your drafts and live listings will appear here.</p>
        </div>
      ) : (
        <ul className="listing-list">
          {items.map((listing) => (
            <li key={listing.id}>
              <span className="thumb">
                {listing.images[0] ? (
                  <img src={listing.images[0].previewUrl} alt="" />
                ) : (
                  <span className="thumb--pending">No photo</span>
                )}
              </span>
              <span>
                <strong>{listing.title}</strong>
                <br />
                <span className="muted">
                  {listing.status}
                  {listing.price
                    ? ` · ${(listing.price.amountMinor / 100).toFixed(2)} ${listing.price.currency}`
                    : ''}
                </span>
              </span>
              <span className="order-actions">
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
                  <button type="button" className="link-button" onClick={() => remove.mutate(listing)}>
                    Delete {listing.title}
                  </button>
                ) : null}
              </span>
            </li>
          ))}
        </ul>
      )}
    </PageShell>
  );
}
