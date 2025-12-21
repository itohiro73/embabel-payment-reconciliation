'use client';

import { Proposal } from '@/lib/api-client';

interface ProposalCardProps {
  proposal: Proposal;
}

export default function ProposalCard({ proposal }: ProposalCardProps) {
  const getStatusBadge = (status: Proposal['status']) => {
    const styles = {
      RECONCILED: 'bg-green-100 text-green-800',
      PARTIALLY_RECONCILED: 'bg-yellow-100 text-yellow-800',
      FAILED: 'bg-red-100 text-red-800',
    };

    const labels = {
      RECONCILED: '消込完了',
      PARTIALLY_RECONCILED: '部分消込',
      FAILED: '失敗',
    };

    return (
      <span className={`px-3 py-1 rounded-full text-sm font-medium ${styles[status]}`}>
        {labels[status]}
      </span>
    );
  };

  const getConfidenceBadge = (confidence: number) => {
    const percentage = Math.round(confidence * 100);
    const color = percentage >= 90 ? 'text-green-600' : percentage >= 70 ? 'text-yellow-600' : 'text-red-600';

    return (
      <span className={`text-sm font-medium ${color}`}>
        確信度: {percentage}%
      </span>
    );
  };

  return (
    <div className="border rounded-lg p-6 space-y-4 hover:shadow-md transition-shadow bg-white">
      <div className="flex justify-between items-start">
        <div>
          <h3 className="text-lg font-semibold">請求書 {proposal.invoiceNumber}</h3>
          <p className="text-sm text-gray-500">振込人: {proposal.payerName}</p>
        </div>
        {getStatusBadge(proposal.status)}
      </div>

      <div className="grid grid-cols-2 gap-4 text-sm">
        <div>
          <span className="text-gray-600">金額:</span>
          <p className="font-medium text-lg">¥{Number(proposal.amount).toLocaleString()}</p>
        </div>
        <div>
          <span className="text-gray-600">マッチング確信度:</span>
          <p className="mt-1">{getConfidenceBadge(proposal.confidence)}</p>
        </div>
      </div>

      <div className="pt-4 border-t">
        <h4 className="text-sm font-medium text-gray-700 mb-2">AI推論証跡</h4>
        <p className="text-sm text-gray-600 bg-gray-50 p-3 rounded">
          {proposal.reasoning}
        </p>
      </div>
    </div>
  );
}
