/**
 * Backend API client
 */

export interface ReconciliationRequest {
  rawBankStatements: string;
}

export interface ReconciliationResponse {
  snapshotId: string;
  proposals: Proposal[];
  summary: Summary;
  createdAt: string;
}

export interface Proposal {
  id: string;
  invoiceId: string;
  invoiceNumber: string;
  bankStatementId: string;
  payerName: string;
  amount: string;
  confidence: number;
  reasoning: string;
  status: 'RECONCILED' | 'PARTIALLY_RECONCILED' | 'FAILED';
}

export interface Summary {
  total: number;
  reconciled: number;
  partiallyReconciled: number;
  failed: number;
}

export interface SnapshotDetail {
  snapshotId: string;
  payload: string;
  contentType: string;
  createdAt: string;
}

const API_BASE_URL = process.env.NEXT_PUBLIC_API_URL || 'http://localhost:8080';

export async function analyzeReconciliation(
  request: ReconciliationRequest
): Promise<ReconciliationResponse> {
  const response = await fetch(`${API_BASE_URL}/api/reconciliation/analyze`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    body: JSON.stringify(request),
  });

  if (!response.ok) {
    throw new Error(`API error: ${response.status}`);
  }

  return response.json();
}

export async function getProposalBySnapshot(
  snapshotId: string
): Promise<SnapshotDetail> {
  const response = await fetch(
    `${API_BASE_URL}/api/reconciliation/proposals/${snapshotId}`
  );

  if (!response.ok) {
    throw new Error(`API error: ${response.status}`);
  }

  return response.json();
}
