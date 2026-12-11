import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useApi } from '../../app/providers';
import { ErrorPanel } from '../../components/errorPanel';
import { PageShell } from '../../components/pageShell';

interface ProfileResponse {
  user: { id: string; email: string; displayName: string; roles: string[]; status: string };
  phone: string | null;
  city: string | null;
  contactSharingEnabled: boolean;
  consents: { type: string; documentVersion: string; grantedAt: string }[];
}

export function ProfilePage() {
  const api = useApi();
  const queryClient = useQueryClient();
  const query = useQuery({ queryKey: ['me'], queryFn: () => api.get<ProfileResponse>('/api/v1/me') });
  const sharing = useMutation({
    mutationFn: (enabled: boolean) =>
      api.patch<ProfileResponse>('/api/v1/me', { contactSharingEnabled: enabled }),
    onSuccess: (profile) => queryClient.setQueryData(['me'], profile),
  });

  return (
    <PageShell title="Your account" description="Profile details and privacy settings.">
      {query.isPending ? <p role="status">Loading your profile…</p> : null}
      {query.isError ? <ErrorPanel error={query.error} /> : null}
      {query.isSuccess ? (
        <>
          <dl className="profile">
            <dt>Email</dt>
            <dd>{query.data.user.email}</dd>
            <dt>Display name</dt>
            <dd>{query.data.user.displayName}</dd>
            <dt>Roles</dt>
            <dd>{query.data.user.roles.join(', ')}</dd>
          </dl>
          <section aria-labelledby="sharing-heading">
            <h2 id="sharing-heading">Contact sharing</h2>
            <p>
              When this is on, your email and phone appear on your active listings. It is off by default and
              you can turn it off again at any time.
            </p>
            <label className="form__field--check">
              <input
                type="checkbox"
                checked={query.data.contactSharingEnabled}
                disabled={sharing.isPending}
                onChange={(event) => sharing.mutate(event.target.checked)}
              />
              Share my contact details on my listings
            </label>
            {sharing.isError ? <ErrorPanel error={sharing.error} /> : null}
          </section>
        </>
      ) : null}
    </PageShell>
  );
}
