import { useSession } from '../../app/providers';
import { PageShell } from '../../components/pageShell';

export function AccountPage() {
  const { session } = useSession();
  return (
    <PageShell title="Your account" description="Profile and privacy settings are delivered by FEAT-003 and FEAT-013.">
      <p>
        Signed in as <strong>{session?.user.displayName ?? 'unknown'}</strong>.
      </p>
    </PageShell>
  );
}
