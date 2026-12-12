import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useParams } from 'react-router-dom';
import { useApi, useSession } from '../../app/providers';
import { PageShell } from '../../components/pageShell';
import { ApiError } from '../../lib/errors';
import { formatMoney } from '../../lib/money';
import { idempotencyKey } from '../bidding/BidPanel';
import { STATUS_LABEL } from './types';
import type { OrderView } from './types';

export function OrderDetailPage() {
  const api = useApi();
  const { session } = useSession();
  const { id } = useParams<{ id: string }>();
  const queryClient = useQueryClient();
  const [failure, setFailure] = useState<string | null>(null);

  const order = useQuery({
    queryKey: ['order', id],
    queryFn: () => api.get<OrderView>(`/api/v1/orders/${id}`),
  });

  const act = useMutation({
    mutationFn: (action: 'payment' | 'cancel' | 'confirm-receipt') =>
      api.post<OrderView>(
        `/api/v1/orders/${id}/${action}`,
        {},
        action === 'payment' ? { 'Idempotency-Key': idempotencyKey() } : undefined,
      ),
    onSuccess: (updated) => {
      setFailure(null);
      queryClient.setQueryData(['order', id], updated);
      void queryClient.invalidateQueries({ queryKey: ['orders'] });
    },
    onError: (error) =>
      setFailure(error instanceof ApiError ? error.userMessage : 'The order could not be updated.'),
  });

  if (order.isPending) {
    return <PageShell title="Order">Loading order…</PageShell>;
  }
  if (order.isError || !order.data) {
    return <PageShell title="Order">This order does not exist.</PageShell>;
  }

  const item = order.data;
  const isBuyer = session?.user.id === item.buyer.id;

  return (
    <PageShell title={item.listingTitle} description={`Order ${item.id}`}>
      <dl className="order-summary">
        <dt>Status</dt>
        <dd>{STATUS_LABEL[item.status]}</dd>
        <dt>Origin</dt>
        <dd>{item.origin === 'AUCTION_WIN' ? 'Auction win' : 'Buy now'}</dd>
        <dt>Item price</dt>
        <dd>{formatMoney(item.itemPrice)}</dd>
        <dt>Fee</dt>
        <dd>{formatMoney(item.fee)}</dd>
        <dt>Total</dt>
        <dd>{formatMoney(item.total)}</dd>
        <dt>Pay by</dt>
        <dd>{new Date(item.paymentDueAt).toLocaleString()}</dd>
        <dt>Buyer</dt>
        <dd>{item.buyer.displayName}</dd>
        <dt>Seller</dt>
        <dd>{item.seller.displayName}</dd>
      </dl>

      <p className="notice">Simulated payment — no real money moves.</p>

      {item.payment ? (
        <p role="status">
          Paid with {item.payment.provider} on {new Date(item.payment.capturedAt).toLocaleString()}.
        </p>
      ) : null}

      {item.counterpartyContact ? (
        <section aria-labelledby="contact-heading">
          <h2 id="contact-heading">Contact</h2>
          <p>{item.counterpartyContact.email}</p>
          {item.counterpartyContact.phone ? <p>{item.counterpartyContact.phone}</p> : null}
        </section>
      ) : null}

      {isBuyer ? (
        <div className="order-actions">
          {item.status === 'AWAITING_PAYMENT' ? (
            <>
              <button type="button" onClick={() => act.mutate('payment')} disabled={act.isPending}>
                Pay {formatMoney(item.total)}
              </button>
              <button type="button" onClick={() => act.mutate('cancel')} disabled={act.isPending}>
                Cancel order
              </button>
            </>
          ) : null}
          {item.status === 'PAID' ? (
            <button type="button" onClick={() => act.mutate('confirm-receipt')} disabled={act.isPending}>
              Confirm receipt
            </button>
          ) : null}
        </div>
      ) : null}

      {failure ? (
        <p role="alert" className="form__error">
          {failure}
        </p>
      ) : null}
    </PageShell>
  );
}
