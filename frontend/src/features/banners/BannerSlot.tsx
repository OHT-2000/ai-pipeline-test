import { useQuery } from '@tanstack/react-query';
import { useEffect, useMemo, useRef } from 'react';
import { useApi } from '../../app/providers';

export type BannerSlotName = 'HOME_HERO' | 'CATALOG_SIDE' | 'LISTING_DETAIL';

export interface PublicBanner {
  id: string;
  title: string;
  imageUrl: string;
  altText: string;
  targetUrl: string;
  slot: string;
}

/**
 * FR-1103/FR-1104: shows the banners serving this slot and records one impression per banner.
 * The click goes through the API so the counter is incremented before the redirect.
 */
export function BannerSlot({ slot }: { slot: BannerSlotName }) {
  const api = useApi();
  const counted = useRef(new Set<string>());
  const query = useQuery({
    queryKey: ['banners', slot],
    queryFn: () => api.get<PublicBanner[]>(`/api/v1/banners?slot=${slot}`),
    staleTime: 60_000,
    retry: false,
  });
  const banners = useMemo(() => query.data ?? [], [query.data]);

  useEffect(() => {
    banners.forEach((banner) => {
      if (counted.current.has(banner.id)) {
        return;
      }
      counted.current.add(banner.id);
      void api.post(`/api/v1/banners/${banner.id}/impression`).catch(() => undefined);
    });
  }, [banners, api]);

  if (banners.length === 0) {
    return null;
  }
  return (
    <aside className="banner-slot" aria-label="Promotions">
      {banners.map((banner) => (
        <a key={banner.id} className="banner" href={`/api/v1/banners/${banner.id}/click`}>
          <img src={banner.imageUrl} alt={banner.altText} />
          <span className="banner__title">{banner.title}</span>
        </a>
      ))}
    </aside>
  );
}
