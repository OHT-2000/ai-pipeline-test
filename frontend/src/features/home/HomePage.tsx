import { Link } from 'react-router-dom';
import { PageShell } from '../../components/pageShell';

export function HomePage() {
  return (
    <PageShell
      title="Marketplace"
      description="Buy and sell through auctions or fixed-price listings."
    >
      <section className="banner-slot" aria-label="Promotions">
        <p>Promotions appear here.</p>
      </section>
      <p>
        <Link className="button" to="/catalog">
          Browse listings
        </Link>{' '}
        <Link to="/register">Create an account</Link>
      </p>
    </PageShell>
  );
}
