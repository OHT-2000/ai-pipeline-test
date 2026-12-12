import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useApi } from '../../app/providers';
import { PageShell } from '../../components/pageShell';
import { formatMoney } from '../../lib/money';
import { STATUS_LABEL } from './types';
import type { OrderPage } from './types';

export function OrdersPage() {
  const api = useApi();
  const [role, setRole] = useState<'buyer' | 'seller'>('buyer');
  const orders = useQuery({
    queryKey: ['orders', role],
    queryFn: () => api.get<OrderPage>(`/api/v1/orders?role=${role}&page=1&size=50`),
  });

  return (
    <PageShell title="Your orders" description="Simulated payment — no real money moves.">
      <div role="group" aria-label="Order view" className="tabs">
        <button type="button" aria-pressed={role === 'buyer'} onClick={() => setRole('buyer')}>
          Purchases
        </button>
        <button type="button" aria-pressed={role === 'seller'} onClick={() => setRole('seller')}>
          Sales
        </button>
      </div>

      {orders.isPending ? <p role="status">Loading orders…</p> : null}
      {orders.isError ? <p role="alert">Orders are unavailable right now.</p> : null}
      {orders.data && orders.data.items.length === 0 ? (
        <p>{role === 'buyer' ? 'You have not bought anything yet.' : 'You have not sold anything yet.'}</p>
      ) : null}
      {orders.data && orders.data.items.length > 0 ? (
        <ul className="order-list">
          {orders.data.items.map((order) => (
            <li key={order.id}>
              <Link to={`/orders/${order.id}`}>{order.listingTitle}</Link>
              <span>{STATUS_LABEL[order.status]}</span>
              <strong>{formatMoney(order.total)}</strong>
            </li>
          ))}
        </ul>
      ) : null}
    </PageShell>
  );
}
