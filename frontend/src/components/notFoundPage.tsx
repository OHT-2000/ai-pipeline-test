import { Link } from 'react-router-dom';
import { PageShell } from './pageShell';

export function NotFoundPage() {
  return (
    <PageShell title="Page not found" description="The page you asked for does not exist.">
      <p>
        <Link to="/">Go to the home page</Link>
      </p>
    </PageShell>
  );
}
