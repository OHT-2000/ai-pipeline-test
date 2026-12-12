import { useMutation } from '@tanstack/react-query';
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useApi } from '../../app/providers';
import { ApiError } from '../../lib/errors';
import type { InquiryView } from './types';

export function AskSellerButton({ listingId }: { listingId: string }) {
  const api = useApi();
  const navigate = useNavigate();
  const [failure, setFailure] = useState<string | null>(null);

  const open = useMutation({
    mutationFn: () => api.post<InquiryView>('/api/v1/inquiries', { listingId }),
    onSuccess: (thread) => navigate(`/inquiries/${thread.id}`),
    onError: (error) =>
      setFailure(error instanceof ApiError ? error.userMessage : 'The conversation could not be opened.'),
  });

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
