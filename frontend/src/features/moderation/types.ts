export interface ReportView {
  id: string;
  listingId: string;
  listingTitle: string;
  reporterId: string;
  reporterName: string;
  reasonCode: string;
  details: string | null;
  status: 'OPEN' | 'ACTIONED' | 'DISMISSED';
  createdAt: string;
  resolvedAt: string | null;
  resolutionNotes: string | null;
}

export interface ReportPage {
  items: ReportView[];
  page: number;
  size: number;
  totalItems: number;
}
