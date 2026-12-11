import { ApiError, GENERIC_ERROR_MESSAGE } from '../lib/errors';

/**
 * Renders a predictable API failure: mapped message for the code, plus code and correlation id so a
 * support request can be traced (FR-205, AC-012).
 */
export function ErrorPanel({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  const apiError = error instanceof ApiError ? error : null;
  const message = apiError ? apiError.userMessage : GENERIC_ERROR_MESSAGE;

  return (
    <div className="error-panel" role="alert">
      <p className="error-panel__message">{message}</p>
      <dl className="error-panel__details">
        <dt>Code</dt>
        <dd>{apiError?.code ?? 'UNKNOWN'}</dd>
        <dt>Correlation ID</dt>
        <dd>{apiError?.correlationId ?? 'unavailable'}</dd>
      </dl>
      {onRetry ? (
        <button type="button" onClick={onRetry}>
          Try again
        </button>
      ) : null}
    </div>
  );
}
