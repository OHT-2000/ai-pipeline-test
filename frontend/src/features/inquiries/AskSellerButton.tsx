import { useMutation } from '@tanstack/react-query';
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useApi, useSession } from '../../app/providers';
import { ApiError } from '../../lib/errors';
import type { InquiryView } from './types';

export function AskSellerButton({ listingId, sellerId }: { listingId: string; sellerId: string }) {
  const api = useApi();
  const navigate = useNavigate();
  const { session } = useSession();
  const [failure, setFailure] = useState<string | null>(null);

  const open = useMutation({
    mutationFn: () => api.post<InquiryView>('/api/v1/inquiries', { listingId }),
    onSuccess: (thread) => navigate(`/inquiries/${thread.id}`),
    onError: (error) => setFailure(describeFailure(error)),
  });

  if (session?.user.id === sellerId) {
    return <p className="form__hint">This is your listing. Buyers start the conversation here.</p>;
  }

  return (
    <>
      <button type="button" onClick={() => open.mutate()} disabled={open.isPending}>
        Ask the seller
      </button>
      {failure ? (
        <p role="alert" className="form__error">
          {failure}
        </p>
      ) : null}
    </>
  );
}

function describeFailure(error: unknown): string {
  if (!(error instanceof ApiError)) {
    return 'The conversation could not be opened.';
  }
  if (error.code === 'MARKETPLACE_SELF_PURCHASE') {
    return 'You cannot open an inquiry on your own listing.';
  }
  return error.userMessage;
}
