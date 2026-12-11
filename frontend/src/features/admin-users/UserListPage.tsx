import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useApi } from '../../app/providers';
import { ErrorPanel } from '../../components/errorPanel';
import { PageShell } from '../../components/pageShell';

interface UserAdminView {
  id: string;
  email: string;
  displayName: string;
  roles: string[];
  status: string;
  createdAt: string;
  lastLoginAt: string | null;
}

interface PageView {
  items: UserAdminView[];
  page: number;
  size: number;
  totalItems: number;
}

export function UserListPage() {
  const api = useApi();
  const queryClient = useQueryClient();
  const [search, setSearch] = useState('');
  const [applied, setApplied] = useState('');

  const query = useQuery({
    queryKey: ['admin-users', applied],
    queryFn: () =>
      api.get<PageView>(`/api/v1/admin/users?page=1&size=20${applied ? `&query=${encodeURIComponent(applied)}` : ''}`),
  });

  const changeRole = useMutation({
    mutationFn: ({ userId, role, grant }: { userId: string; role: string; grant: boolean }) =>
      grant
        ? api.post<UserAdminView>(`/api/v1/admin/users/${userId}/roles`, { role })
        : api.delete<UserAdminView>(`/api/v1/admin/users/${userId}/roles/${role}`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['admin-users'] }),
  });

  return (
    <PageShell title="Administration" description="Grant or revoke moderator and administrator roles.">
      <form
        className="form form--inline"
        onSubmit={(event) => {
          event.preventDefault();
          setApplied(search.trim());
        }}
      >
        <div className="form__field">
          <label htmlFor="user-search">Search by email or name</label>
          <input
            id="user-search"
            type="search"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
          />
        </div>
        <button type="submit">Search</button>
      </form>

      {query.isPending ? <p role="status">Loading users…</p> : null}
      {query.isError ? <ErrorPanel error={query.error} /> : null}
      {changeRole.isError ? <ErrorPanel error={changeRole.error} /> : null}

      {query.isSuccess ? (
        query.data.items.length === 0 ? (
          <p>No users match.</p>
        ) : (
          <table className="admin-table">
            <caption>{query.data.totalItems} users</caption>
            <thead>
              <tr>
                <th scope="col">User</th>
                <th scope="col">Status</th>
                <th scope="col">Roles</th>
                <th scope="col">Actions</th>
              </tr>
            </thead>
            <tbody>
              {query.data.items.map((user) => (
                <tr key={user.id}>
                  <td>
                    <strong>{user.displayName}</strong>
                    <br />
                    <span className="muted">{user.email}</span>
                  </td>
                  <td>{user.status}</td>
                  <td>{user.roles.join(', ')}</td>
                  <td>
                    {user.roles.includes('MODERATOR') ? (
                      <button type="button" onClick={() => changeRole.mutate({ userId: user.id, role: 'MODERATOR', grant: false })}>
                        Revoke moderator
                      </button>
                    ) : (
                      <button type="button" onClick={() => changeRole.mutate({ userId: user.id, role: 'MODERATOR', grant: true })}>
                        Make moderator
                      </button>
                    )}{' '}
                    {user.roles.includes('ADMIN') ? (
                      <button type="button" onClick={() => changeRole.mutate({ userId: user.id, role: 'ADMIN', grant: false })}>
                        Revoke admin
                      </button>
                    ) : (
                      <button type="button" onClick={() => changeRole.mutate({ userId: user.id, role: 'ADMIN', grant: true })}>
                        Make admin
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )
      ) : null}
    </PageShell>
  );
}
