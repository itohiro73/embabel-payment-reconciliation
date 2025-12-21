'use client';

import { useState } from 'react';

interface StatementInputProps {
  onSubmit: (statements: string) => void;
  isLoading?: boolean;
}

export default function StatementInput({ onSubmit, isLoading = false }: StatementInputProps) {
  const [statements, setStatements] = useState('');

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (statements.trim()) {
      onSubmit(statements);
    }
  };

  const sampleData = `2024/01/15 100,000円 株式会社ログラス
2024/01/16 250,000円 カ)ログラス
2024/01/17 50,000円 株式会社テスト商事`;

  const loadSample = () => {
    setStatements(sampleData);
  };

  return (
    <form onSubmit={handleSubmit} className="space-y-4">
      <div>
        <label htmlFor="statements" className="block text-sm font-medium mb-2">
          振込明細を貼り付けてください
        </label>
        <textarea
          id="statements"
          value={statements}
          onChange={(e) => setStatements(e.target.value)}
          placeholder="例:&#10;2024/01/15 100,000円 株式会社ログラス&#10;2024/01/16 250,000円 カ)ログラス"
          className="w-full h-64 px-4 py-2 border rounded-lg focus:outline-none focus:ring-2 focus:ring-blue-500 font-mono text-sm"
          disabled={isLoading}
        />
      </div>

      <div className="flex gap-2">
        <button
          type="submit"
          disabled={!statements.trim() || isLoading}
          className="px-6 py-2 bg-blue-600 text-white rounded-lg hover:bg-blue-700 disabled:bg-gray-300 disabled:cursor-not-allowed transition-colors"
        >
          {isLoading ? '解析中...' : '消込を実行'}
        </button>

        <button
          type="button"
          onClick={loadSample}
          disabled={isLoading}
          className="px-6 py-2 border border-gray-300 rounded-lg hover:bg-gray-50 disabled:bg-gray-100 disabled:cursor-not-allowed transition-colors"
        >
          サンプルデータを読み込む
        </button>
      </div>
    </form>
  );
}
