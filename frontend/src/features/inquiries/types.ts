export interface InquiryParty {
  id: string;
  displayName: string;
  city: string | null;
}

export interface InquiryMessage {
  id: string;
  senderId: string;
  senderName: string;
  body: string;
  createdAt: string;
}

export interface InquiryView {
  id: string;
  status: 'OPEN' | 'CLOSED';
  listingId: string;
  listingTitle: string;
  buyer: InquiryParty;
  seller: InquiryParty;
  createdAt: string;
  updatedAt: string;
  closedAt: string | null;
  messages: InquiryMessage[];
}

export interface InquiryPage {
  items: InquiryView[];
  page: number;
  size: number;
  totalItems: number;
}
