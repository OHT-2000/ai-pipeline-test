import { useMutation } from '@tanstack/react-query';
import { useState } from 'react';
import { useApi } from '../../app/providers';
import { ApiError } from '../../lib/errors';
import { formatMoney } from '../../lib/money';
import type { Money } from '../../lib/money';

export interface BidResponse {
  bid: { id: string; amount: Money; status: string };
  currentHighBid: Money;
  bidCount: number;
  minimumNextBid: Money;
}

export function idempotencyKey(): string {
  return globalThis.crypto?.randomUUID?.() ?? `key-${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

/** Turns a rejection into the sentence a bidder needs, using the server's meta when present. */
export function bidMessage(error: unknown): string {
  if (error instanceof ApiError) {
    const minimum = error.meta.minimumAcceptableAmountMinor;
    if (error.code === 'MARKETPLACE_BID_TOO_LOW' && typeof minimum === 'number') {
      return `The smallest acceptable bid is ${formatMoney({ amountMinor: minimum, currency: 'EUR' })}.`;
    }
    if (error.code === 'MARKETPLACE_BID_OUTBID') {
      return 'Another bidder already placed that amount. Enter a higher bid.';
    }
    return error.userMessage;
  }
  return 'The bid could not be placed.';
}

export function BidPanel({ listingId, minimumNext, currency, onPlaced }: {
  listingId: string;
  minimumNext: Money | null;
  currency: string;
  onPlaced: () => void;
}) {
  const api = useApi();
  const [amount, setAmount] = useState('');
  const [failure, setFailure] = useState<string | null>(null);
  const [placed, setPlaced] = useState<string | null>(null);

  const bid = useMutation({
    mutationFn: () =>
      api.post<BidResponse>(
        `/api/v1/listings/${listingId}/bids`,
        { amount: { amountMinor: Math.round(Number(amount) * 100), currency } },
        { 'Idempotency-Key': idempotencyKey() },
      ),
    onSuccess: (data) => {
      setFailure(null);
      setPlaced(`You are the highest bidder at ${formatMoney(data.currentHighBid)}.`);
      setAmount('');
      onPlaced();
    },
    onError: (error) => {
      setPlaced(null);
      setFailure(bidMessage(error));
    },
  });

  return (
    <form
      className="form form--inline"
      onSubmit={(event) => {
        event.preventDefault();
        bid.mutate();
      }}
    >
      <div className="form__field">
        <label htmlFor="bid-amount">Your bid in {currency}</label>
        <input
          id="bid-amount"
          type="number"
          step="0.01"
          min="0"
          value={amount}
          onChange={(event) => setAmount(event.target.value)}
        />
        {minimumNext ? <p className="form__hint">Next minimum: {formatMoney(minimumNext)}</p> : null}
      </div>
      <button type="submit" disabled={bid.isPending || amount === ''}>
        {bid.isPending ? 'Placing bid…' : 'Place bid'}
      </button>
      {placed ? (
        <p role="status" className="form__success">
          {placed}
        </p>
      ) : null}
      {failure ? (
        <p role="alert" className="form__error">
          {failure}
        </p>
      ) : null}
    </form>
  );
}
