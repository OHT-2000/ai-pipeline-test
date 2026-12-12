import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useParams } from 'react-router-dom';
import { useApi, useSession } from '../../app/providers';
import { PageShell } from '../../components/pageShell';
import { ApiError } from '../../lib/errors';
import type { InquiryMessage, InquiryView } from './types';

const MAX_LENGTH = 2000;

export function InquiryThreadPage() {
  const api = useApi();
  const { session } = useSession();
  const { id } = useParams<{ id: string }>();
  const queryClient = useQueryClient();
  const [draft, setDraft] = useState('');
  const [failure, setFailure] = useState<string | null>(null);

  const thread = useQuery({
    queryKey: ['inquiry', id],
    queryFn: () => api.get<InquiryView>(`/api/v1/inquiries/${id}`),
  });

  const send = useMutation({
    mutationFn: () => api.post<InquiryMessage>(`/api/v1/inquiries/${id}/messages`, { body: draft }),
    onSuccess: (message) => {
      setFailure(null);
      setDraft('');
      queryClient.setQueryData<InquiryView>(['inquiry', id], (current) =>
        current ? { ...current, messages: [...current.messages, message] } : current,
      );
      void queryClient.invalidateQueries({ queryKey: ['inquiries'] });
    },
    onError: (error) =>
      setFailure(error instanceof ApiError ? error.userMessage : 'The message could not be sent.'),
  });

  const close = useMutation({
    mutationFn: () => api.post<InquiryView>(`/api/v1/inquiries/${id}/close`, {}),
    onSuccess: (updated) => queryClient.setQueryData(['inquiry', id], updated),
    onError: (error) =>
      setFailure(error instanceof ApiError ? error.userMessage : 'The thread could not be closed.'),
  });

  if (thread.isPending) {
    return <PageShell title="Inquiry">Loading conversation…</PageShell>;
  }
  if (thread.isError || !thread.data) {
    return <PageShell title="Inquiry">This conversation does not exist.</PageShell>;
  }

  const item = thread.data;
  const isSeller = session?.user.id === item.seller.id;
  const isClosed = item.status === 'CLOSED';

  return (
    <PageShell title={item.listingTitle} description={`Conversation with ${isSeller ? item.buyer.displayName : item.seller.displayName}`}>
      {isClosed ? <p role="status">This conversation is closed. The history stays readable.</p> : null}

      <ol className="message-list">
        {item.messages.map((message) => (
          <li key={message.id}>
            <p>
              <strong>{message.senderName}</strong>{' '}
              <time dateTime={message.createdAt}>{new Date(message.createdAt).toLocaleString()}</time>
            </p>
            <p>{message.body}</p>
          </li>
        ))}
      </ol>

      {!isClosed ? (
        <form
          onSubmit={(event) => {
            event.preventDefault();
            send.mutate();
          }}
        >
          <label htmlFor="message-body">Your message</label>
          <textarea
            id="message-body"
            value={draft}
            maxLength={MAX_LENGTH}
            onChange={(event) => setDraft(event.target.value)}
          />
          <button type="submit" disabled={send.isPending || draft.trim().length === 0}>
            Send
          </button>
        </form>
      ) : null}

      {isSeller && !isClosed ? (
        <button type="button" onClick={() => close.mutate()} disabled={close.isPending}>
          Close conversation
        </button>
      ) : null}

      {failure ? (
        <p role="alert" className="form__error">
          {failure}
        </p>
      ) : null}
    </PageShell>
  );
}
