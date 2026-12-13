import { Link } from 'react-router-dom';
import { PageShell } from '../../components/pageShell';
import { BannerSlot } from '../banners/BannerSlot';

export function HomePage() {
  return (
    <PageShell
      title="Marketplace"
      description="Buy and sell through auctions or fixed-price listings."
    >
      <BannerSlot slot="HOME_HERO" />
      <p>
        <Link className="button" to="/catalog">
          Browse listings
        </Link>{' '}
        <Link to="/register">Create an account</Link>
      </p>
    </PageShell>
  );
}
