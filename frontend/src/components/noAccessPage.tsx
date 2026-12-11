import { Link } from 'react-router-dom';
import { PageShell } from './pageShell';

export function NoAccessPage() {
  return (
    <PageShell title="No access" description="Your account does not have permission to view this page.">
      <p>
        <Link to="/catalog">Browse the catalog instead</Link>
      </p>
    </PageShell>
  );
}
