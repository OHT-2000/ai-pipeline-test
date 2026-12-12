export interface FieldViolation {
  field: string;
  message: string;
}

/** Shape of an RFC 7807 document as produced by the backend (contracts/error-codes.md). */
export interface ProblemDocument {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  code?: string;
  errors?: FieldViolation[];
  meta?: Record<string, unknown>;
}

export const GENERIC_ERROR_MESSAGE = 'Something went wrong. Please try again.';
export const NETWORK_ERROR_CODE = 'MARKETPLACE_NETWORK_ERROR';

const MESSAGES: Record<string, string> = {
  MARKETPLACE_VALIDATION_FAILED: 'Some of the details you entered are not valid.',
  MARKETPLACE_WEAK_PASSWORD: 'Choose a stronger password.',
  MARKETPLACE_CONSENT_REQUIRED: 'Please accept the terms and the privacy policy.',
  MARKETPLACE_EMAIL_TAKEN: 'That email address is already registered.',
  MARKETPLACE_UNAUTHENTICATED: 'Please log in to continue.',
  MARKETPLACE_FORBIDDEN: 'You do not have permission to do that.',
  MARKETPLACE_NOT_FOUND: 'We could not find what you were looking for.',
  MARKETPLACE_NOT_OWNER: 'Only the seller can change this listing.',
  MARKETPLACE_LISTING_NOT_PUBLISHABLE: 'This listing is missing something it needs before it can go live.',
  MARKETPLACE_VERSION_CONFLICT: 'Someone else changed this listing. Reload and try again.',
  MARKETPLACE_INVALID_PRICE_TERMS: 'That price is outside the allowed range.',
  MARKETPLACE_INVALID_AUCTION_WINDOW: 'An auction must end between one hour and 30 days from now.',
  MARKETPLACE_INVALID_STATE_TRANSITION: 'That action is not allowed in the current state.',
  MARKETPLACE_MEDIA_NOT_FOUND: 'We could not find that upload.',
  MARKETPLACE_UNSUPPORTED_IMAGE: 'Only JPEG and PNG images up to 5 MiB are accepted.',
  MARKETPLACE_IMAGE_TOO_LARGE: 'Images must be 5 MiB or smaller.',
  MARKETPLACE_AUCTION_TERMS_LOCKED: 'Sale terms cannot change once the listing is live.',
  MARKETPLACE_CONFLICT: 'That action conflicts with the current state. Reload and try again.',
  MARKETPLACE_BID_TOO_LOW: 'Your bid must be higher than the current bid.',
  MARKETPLACE_LISTING_ENDED: 'This auction has already ended.',
  MARKETPLACE_RATE_LIMITED: 'Too many requests. Please wait a moment and try again.',
  MARKETPLACE_DEPENDENCY_UNAVAILABLE: 'The service is temporarily unavailable. Please try again.',
  MARKETPLACE_INTERNAL_ERROR: GENERIC_ERROR_MESSAGE,
  MARKETPLACE_INVALID_CREDENTIALS: 'That email and password do not match.',
  MARKETPLACE_INVALID_REFRESH_TOKEN: 'Your session has ended. Please log in again.',
  MARKETPLACE_ACCOUNT_LOCKED: 'Too many failed attempts. Try again in a little while.',
  MARKETPLACE_ACCOUNT_SUSPENDED: 'This account is suspended.',
  MARKETPLACE_ACCOUNT_PENDING_DELETION: 'This account is scheduled for deletion.',
  MARKETPLACE_SELF_PURCHASE: 'You cannot do that with your own listing.',
  MARKETPLACE_SELF_BIDDING: 'You cannot bid on your own listing.',
  MARKETPLACE_SELF_ROLE_CHANGE: 'You cannot change your own role.',
  MARKETPLACE_SELF_MODERATION: 'You cannot moderate your own content.',
  MARKETPLACE_FORBIDDEN_TARGET: 'That account cannot be moderated by you.',
  MARKETPLACE_ALREADY_SOLD: 'This item has already been sold.',
  MARKETPLACE_AUCTION_CLOSED: 'This auction has ended.',
  MARKETPLACE_BID_OUTBID: 'Someone bid higher first. Reload to see the current price.',
  MARKETPLACE_BUY_NOW_UNAVAILABLE: 'Buy now is not available for this listing.',
  MARKETPLACE_PAYMENT_WINDOW_CLOSED: 'The payment window for this order has closed.',
  MARKETPLACE_DUPLICATE_REPORT: 'You have already reported this.',
  MARKETPLACE_THREAD_CLOSED: 'This conversation is closed.',
  MARKETPLACE_INVALID_MESSAGE: 'Messages must be plain text of up to 2000 characters.',
  MARKETPLACE_INVALID_FILTER: 'That filter is not available.',
  MARKETPLACE_LAST_ADMIN: 'There must always be at least one admin.',
  MARKETPLACE_IDEMPOTENCY_KEY_REQUIRED: 'Please reload the page and try again.',
  MARKETPLACE_IDEMPOTENCY_CONFLICT: 'That request was already sent with different details. Reload and try again.',
  MARKETPLACE_METHOD_NOT_ALLOWED: 'That action is not available here.',
  MARKETPLACE_PAYLOAD_TOO_LARGE: 'That request was too large.',
  MARKETPLACE_EXPORT_THROTTLED: 'You can request one export per day.',
};

/** Predictable API failure: the UI decides what to show from the code, never from the raw text. */
export class ApiError extends Error {
  readonly code: string;
  readonly status: number;
  readonly violations: FieldViolation[];
  readonly correlationId: string | null;
  readonly meta: Record<string, unknown>;

  constructor(params: {
    code: string;
    status: number;
    message: string;
    violations?: FieldViolation[];
    correlationId?: string | null;
    meta?: Record<string, unknown>;
  }) {
    super(params.message);
    this.name = 'ApiError';
    this.code = params.code;
    this.status = params.status;
    this.violations = params.violations ?? [];
    this.correlationId = params.correlationId ?? null;
    this.meta = params.meta ?? {};
  }

  get userMessage(): string {
    return messageForCode(this.code);
  }
}

export function messageForCode(code: string): string {
  return MESSAGES[code] ?? GENERIC_ERROR_MESSAGE;
}

export function toApiError(status: number, body: unknown, correlationId: string | null): ApiError {
  if (isProblemDocument(body)) {
    return new ApiError({
      code: body.code ?? `HTTP_${status}`,
      status,
      message: body.detail ?? body.title ?? GENERIC_ERROR_MESSAGE,
      violations: body.errors ?? [],
      correlationId: correlationId ?? body.instance ?? null,
      meta: body.meta ?? {},
    });
  }
  return new ApiError({
    code: status === 0 ? NETWORK_ERROR_CODE : `HTTP_${status}`,
    status,
    message: GENERIC_ERROR_MESSAGE,
    correlationId,
  });
}

function isProblemDocument(body: unknown): body is ProblemDocument {
  return typeof body === 'object' && body !== null && ('code' in body || 'detail' in body);
}
