'use client';

import { useState } from 'react';
import StatementInput from '@/components/StatementInput';
import ProposalCard from '@/components/ProposalCard';
import ProvenanceViewer from '@/components/ProvenanceViewer';
import { analyzeReconciliation, ReconciliationResponse } from '@/lib/api-client';

export default function Home() {
  const [result, setResult] = useState<ReconciliationResponse | null>(null);
  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const handleSubmit = async (statements: string) => {
    setIsLoading(true);
    setError(null);

    try {
      const response = await analyzeReconciliation({
        rawBankStatements: statements,
      });
      setResult(response);
    } catch (err) {
      setError(err instanceof Error ? err.message : '処理中にエラーが発生しました');
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-gray-50">
      <header className="bg-white shadow-sm border-b">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-6">
          <h1 className="text-3xl font-bold text-gray-900">
            AI-Powered Payment Reconciliation
          </h1>
          <p className="mt-2 text-sm text-gray-600">
            三層アーキテクチャ (Edge / Shell / Core) による堅牢な入金消込システム
          </p>
        </div>
      </header>

      <main className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8">
        <div className="space-y-8">
          {/* Input Section */}
          <section className="bg-white rounded-lg shadow-sm border p-6">
            <h2 className="text-xl font-semibold mb-4">振込明細の入力</h2>
            <StatementInput onSubmit={handleSubmit} isLoading={isLoading} />
          </section>

          {/* Error Display */}
          {error && (
            <div className="bg-red-50 border border-red-200 rounded-lg p-4">
              <p className="text-red-800">
                <strong>エラー:</strong> {error}
              </p>
            </div>
          )}

          {/* Results Section */}
          {result && (
            <>
              <ProvenanceViewer result={result} />

              <section>
                <h2 className="text-xl font-semibold mb-4">マッチング結果</h2>
                <div className="grid gap-4 md:grid-cols-2">
                  {result.proposals.map((proposal) => (
                    <ProposalCard key={proposal.id} proposal={proposal} />
                  ))}
                </div>

                {result.proposals.length === 0 && (
                  <div className="bg-yellow-50 border border-yellow-200 rounded-lg p-6 text-center">
                    <p className="text-yellow-800">
                      マッチング可能な提案が見つかりませんでした。
                    </p>
                  </div>
                )}
              </section>
            </>
          )}
        </div>
      </main>

      <footer className="mt-16 bg-white border-t">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-6">
          <p className="text-sm text-gray-500 text-center">
            Powered by Embabel Agent Framework + Three-Layer Architecture
          </p>
        </div>
      </footer>
    </div>
  );
}
