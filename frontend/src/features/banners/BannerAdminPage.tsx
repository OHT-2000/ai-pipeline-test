import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import type { ChangeEvent } from 'react';
import { useApi } from '../../app/providers';
import { ErrorPanel } from '../../components/errorPanel';
import { PageShell } from '../../components/pageShell';
import type { BannerSlotName } from './BannerSlot';

const SLOTS: BannerSlotName[] = ['HOME_HERO', 'CATALOG_SIDE', 'LISTING_DETAIL'];

interface AdminBanner {
  id: string;
  title: string;
  imageUrl: string;
  altText: string;
  targetUrl: string;
  slot: string;
  startsAt: string;
  endsAt: string;
  active: boolean;
  version: number;
  createdAt: string;
}

interface BannerPage {
  items: AdminBanner[];
  page: number;
  size: number;
  totalItems: number;
}

interface StatRow {
  date: string;
  impressions: number;
  clicks: number;
}

interface FormState {
  id: string | null;
  version: number | null;
  title: string;
  imageUrl: string;
  altText: string;
  targetUrl: string;
  slot: BannerSlotName;
  startsAt: string;
  endsAt: string;
  active: boolean;
}

function toLocalInput(iso: string): string {
  const date = new Date(iso);
  const pad = (value: number) => String(value).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

function defaultWindow(): { startsAt: string; endsAt: string } {
  const now = new Date();
  const week = new Date(now.getTime() + 7 * 24 * 60 * 60 * 1000);
  return { startsAt: toLocalInput(now.toISOString()), endsAt: toLocalInput(week.toISOString()) };
}

function emptyForm(): FormState {
  return {
    id: null,
    version: null,
    title: '',
    imageUrl: '',
    altText: '',
    targetUrl: 'https://',
    slot: 'HOME_HERO',
    active: true,
    ...defaultWindow(),
  };
}

export function BannerAdminPage() {
  const api = useApi();
  const queryClient = useQueryClient();
  const [form, setForm] = useState<FormState>(emptyForm);
  const [statsFor, setStatsFor] = useState<string | null>(null);

  const list = useQuery({
    queryKey: ['admin-banners'],
    queryFn: () => api.get<BannerPage>('/api/v1/admin/banners?page=1&size=50'),
  });

  const stats = useQuery({
    queryKey: ['banner-stats', statsFor],
    queryFn: () => api.get<StatRow[]>(`/api/v1/admin/banners/${statsFor}/stats`),
    enabled: statsFor !== null,
  });

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ['admin-banners'] });

  const save = useMutation({
    mutationFn: (state: FormState) => {
      const body = {
        title: state.title,
        imageUrl: state.imageUrl,
        altText: state.altText,
        targetUrl: state.targetUrl,
        slot: state.slot,
        startsAt: new Date(state.startsAt).toISOString(),
        endsAt: new Date(state.endsAt).toISOString(),
        active: state.active,
        version: state.version,
      };
      return state.id
        ? api.put<AdminBanner>(`/api/v1/admin/banners/${state.id}`, body)
        : api.post<AdminBanner>('/api/v1/admin/banners', body);
    },
    onSuccess: () => {
      setForm(emptyForm());
      void invalidate();
    },
  });

  const remove = useMutation({
    mutationFn: (id: string) => api.delete(`/api/v1/admin/banners/${id}`),
    onSuccess: () => {
      setStatsFor(null);
      void invalidate();
    },
  });

  const field = (name: keyof FormState) => ({
    value: String(form[name] ?? ''),
    onChange: (event: ChangeEvent<HTMLInputElement | HTMLSelectElement>) =>
      setForm({ ...form, [name]: event.target.value }),
  });

  return (
    <PageShell
      title="Banners"
      description="Schedule an image and a link for a slot. Impressions and clicks are counted per day, without identifying anyone."
    >
      <form
        className="form"
        onSubmit={(event) => {
          event.preventDefault();
          save.mutate(form);
        }}
      >
        <h2 className="form__heading">{form.id ? 'Edit banner' : 'New banner'}</h2>
        <div className="form__field">
          <label htmlFor="banner-title">Title</label>
          <input id="banner-title" {...field('title')} required />
        </div>
        <div className="form__field">
          <label htmlFor="banner-image">Image URL</label>
          <input id="banner-image" type="url" {...field('imageUrl')} required />
        </div>
        <div className="form__field">
          <label htmlFor="banner-alt">Alt text</label>
          <input id="banner-alt" {...field('altText')} minLength={5} required />
        </div>
        <div className="form__field">
          <label htmlFor="banner-target">Target URL</label>
          <input id="banner-target" type="url" {...field('targetUrl')} required />
        </div>
        <div className="form__field">
          <label htmlFor="banner-slot">Slot</label>
          <select id="banner-slot" {...field('slot')}>
            {SLOTS.map((slot) => (
              <option key={slot} value={slot}>
                {slot}
              </option>
            ))}
          </select>
        </div>
        <div className="form__field">
          <label htmlFor="banner-start">Starts</label>
          <input id="banner-start" type="datetime-local" {...field('startsAt')} required />
        </div>
        <div className="form__field">
          <label htmlFor="banner-end">Ends</label>
          <input id="banner-end" type="datetime-local" {...field('endsAt')} required />
        </div>
        <div className="form__field">
          <label htmlFor="banner-active" className="form__checkbox">
            <input
              id="banner-active"
              type="checkbox"
              checked={form.active}
              onChange={(event) => setForm({ ...form, active: event.target.checked })}
            />{' '}
            Active
          </label>
        </div>
        <div className="form__actions">
          <button type="submit" disabled={save.isPending}>
            {form.id ? 'Save banner' : 'Create banner'}
          </button>
          {form.id ? (
            <button type="button" className="link-button" onClick={() => setForm(emptyForm())}>
              Cancel edit
            </button>
          ) : null}
        </div>
      </form>

      {save.isError ? <ErrorPanel error={save.error} /> : null}
      {remove.isError ? <ErrorPanel error={remove.error} /> : null}
      {list.isPending ? <p role="status">Loading banners…</p> : null}
      {list.isError ? <ErrorPanel error={list.error} /> : null}

      {list.isSuccess ? (
        list.data.items.length === 0 ? (
          <p>No banners yet.</p>
        ) : (
          <table className="admin-table">
            <caption>
              {list.data.totalItems} {list.data.totalItems === 1 ? 'banner' : 'banners'}
            </caption>
            <thead>
              <tr>
                <th scope="col">Title</th>
                <th scope="col">Slot</th>
                <th scope="col">Window</th>
                <th scope="col">Active</th>
                <th scope="col">Actions</th>
              </tr>
            </thead>
            <tbody>
              {list.data.items.map((banner) => (
                <tr key={banner.id}>
                  <td>{banner.title}</td>
                  <td>{banner.slot}</td>
                  <td>
                    {new Date(banner.startsAt).toLocaleString()} – {new Date(banner.endsAt).toLocaleString()}
                  </td>
                  <td>{banner.active ? 'Yes' : 'No'}</td>
                  <td className="table-actions">
                    <button
                      type="button"
                      className="link-button"
                      onClick={() =>
                        setForm({
                          id: banner.id,
                          version: banner.version,
                          title: banner.title,
                          imageUrl: banner.imageUrl,
                          altText: banner.altText,
                          targetUrl: banner.targetUrl,
                          slot: banner.slot as BannerSlotName,
                          startsAt: toLocalInput(banner.startsAt),
                          endsAt: toLocalInput(banner.endsAt),
                          active: banner.active,
                        })
                      }
                    >
                      Edit {banner.title}
                    </button>{' '}
                    <button type="button" className="link-button" onClick={() => setStatsFor(banner.id)}>
                      Stats {banner.title}
                    </button>
                    <button type="button" className="link-button" onClick={() => remove.mutate(banner.id)}>
                      Delete {banner.title}
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )
      ) : null}

      {statsFor ? (
        <section aria-label="Banner statistics">
          <h2>Statistics</h2>
          {stats.isPending ? <p role="status">Loading statistics…</p> : null}
          {stats.isError ? <ErrorPanel error={stats.error} /> : null}
          {stats.isSuccess ? (
            stats.data.length === 0 ? (
              <p>No impressions or clicks yet.</p>
            ) : (
              <table className="admin-table">
                <thead>
                  <tr>
                    <th scope="col">Day</th>
                    <th scope="col">Impressions</th>
                    <th scope="col">Clicks</th>
                  </tr>
                </thead>
                <tbody>
                  {stats.data.map((row) => (
                    <tr key={row.date}>
                      <td>{row.date}</td>
                      <td>{row.impressions}</td>
                      <td>{row.clicks}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )
          ) : null}
        </section>
      ) : null}
    </PageShell>
  );
}
