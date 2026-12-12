import type { Money } from '../../lib/money';

export interface OrderParty {
  id: string;
  displayName: string;
}

export interface OrderView {
  id: string;
  status: 'AWAITING_PAYMENT' | 'PAID' | 'COMPLETED' | 'CANCELLED' | 'EXPIRED';
  origin: 'BUY_NOW' | 'AUCTION_WIN';
  listingId: string;
  listingTitle: string;
  buyer: OrderParty;
  seller: OrderParty;
  itemPrice: Money;
  fee: Money;
  total: Money;
  paymentDueAt: string;
  paidAt: string | null;
  completedAt: string | null;
  createdAt: string;
  counterpartyContact: { email: string | null; phone: string | null } | null;
  payment: { provider: string; status: string; capturedAt: string } | null;
}

export interface OrderPage {
  items: OrderView[];
  page: number;
  size: number;
  totalItems: number;
}

export const STATUS_LABEL: Record<OrderView['status'], string> = {
  AWAITING_PAYMENT: 'Awaiting payment',
  PAID: 'Paid',
  COMPLETED: 'Completed',
  CANCELLED: 'Cancelled',
  EXPIRED: 'Expired',
};
