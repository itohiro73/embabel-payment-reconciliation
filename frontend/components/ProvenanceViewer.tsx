'use client';

import { ReconciliationResponse } from '@/lib/api-client';

interface ProvenanceViewerProps {
  result: ReconciliationResponse;
}

export default function ProvenanceViewer({ result }: ProvenanceViewerProps) {
  return (
    <div className="bg-white rounded-lg border p-6 space-y-4">
      <h2 className="text-xl font-semibold">処理サマリー</h2>

      <div className="grid grid-cols-4 gap-4">
        <div className="p-4 bg-blue-50 rounded-lg">
          <p className="text-sm text-gray-600">総件数</p>
          <p className="text-2xl font-bold text-blue-600">{result.summary.total}</p>
        </div>

        <div className="p-4 bg-green-50 rounded-lg">
          <p className="text-sm text-gray-600">消込完了</p>
          <p className="text-2xl font-bold text-green-600">{result.summary.reconciled}</p>
        </div>

        <div className="p-4 bg-yellow-50 rounded-lg">
          <p className="text-sm text-gray-600">部分消込</p>
          <p className="text-2xl font-bold text-yellow-600">{result.summary.partiallyReconciled}</p>
        </div>

        <div className="p-4 bg-red-50 rounded-lg">
          <p className="text-sm text-gray-600">失敗</p>
          <p className="text-2xl font-bold text-red-600">{result.summary.failed}</p>
        </div>
      </div>

      <div className="pt-4 border-t">
        <div className="flex justify-between text-sm text-gray-600">
          <span>スナップショットID:</span>
          <code className="bg-gray-100 px-2 py-1 rounded font-mono text-xs">
            {result.snapshotId}
          </code>
        </div>
        <div className="flex justify-between text-sm text-gray-600 mt-2">
          <span>処理日時:</span>
          <span>{new Date(result.createdAt).toLocaleString('ja-JP')}</span>
        </div>
      </div>
    </div>
  );
}
