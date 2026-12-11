import { useMutation } from '@tanstack/react-query';
import { useState } from 'react';
import { useApi } from '../../app/providers';
import { ApiError, messageForCode } from '../../lib/errors';
import { formatMoney } from '../../lib/money';
import type { Money } from '../../lib/money';
import { idempotencyKey } from './BidPanel';

export function BuyNowButton({ listingId, price, onPurchased }: {
  listingId: string;
  price: Money;
  onPurchased: () => void;
}) {
  const api = useApi();
  const [failure, setFailure] = useState<string | null>(null);
  const [purchased, setPurchased] = useState<string | null>(null);

  const buy = useMutation({
    mutationFn: () =>
      api.post<{ orderId: string; amount: Money }>(
        `/api/v1/listings/${listingId}/buy-now`,
        {},
        { 'Idempotency-Key': idempotencyKey() },
      ),
    onSuccess: (data) => {
      setFailure(null);
      setPurchased(`Bought for ${formatMoney(data.amount)}.`);
      onPurchased();
    },
    onError: (error) => {
      setPurchased(null);
      setFailure(error instanceof ApiError ? error.userMessage : messageForCode('MARKETPLACE_ALREADY_SOLD'));
    },
  });

  return (
    <div>
      <button type="button" onClick={() => buy.mutate()} disabled={buy.isPending}>
        {buy.isPending ? 'Buying…' : `Buy now for ${formatMoney(price)}`}
      </button>
      {purchased ? (
        <p role="status" className="form__success">
          {purchased}
        </p>
      ) : null}
      {failure ? (
        <p role="alert" className="form__error">
          {failure}
        </p>
      ) : null}
    </div>
  );
}
