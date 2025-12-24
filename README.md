# AI-Powered Payment Reconciliation MVP

B2B入金消込システム - 非決定的なAIを決定論的な基盤に組み込む三層アーキテクチャの実装

## 概要

このプロジェクトは、「**非決定的なAIを決定論的な基盤に組み込むための三層アーキテクチャ**」を実装したMVPです。

銀行振込明細（非定型テキスト）をAIで解析し、未決済の請求書とマッチングさせ、不変条件をCoreで検証した上で、基幹データを更新します。

### 主な特徴

✅ **三層アーキテクチャ** (Edge / Shell / Core) による堅牢な設計
✅ **Embabel Agent Framework** によるLLMとの型安全な統合
✅ **GOAP (Goal Oriented Action Planning)** による決定論的・非決定論的タスクの統合
✅ **Provenance（推論証跡）** によるAI判断の透明性確保
✅ **Snapshot** によるイベントソーシング
✅ **Pure Functions** によるビジネスロジックの完全なテスト可能性

## アーキテクチャ

### 三層アーキテクチャ

#### 1. **Non-deterministic Edge (非決定的エッジ)**
- **役割**: LLM（Embabel）と通信し、複数のマッチング候補（Proposals）を生成
- **出力**: `EdgeOutput<MatchProposal>` 型。必ず Provenance（推論証跡）を含む
- **制約**: DBへの書き込み禁止

#### 2. **Deterministic Shell (決定的シェル)**
- **役割**:
  - **Stabilize**: Edgeの出力をJCS正規化し、BLAKE3ハッシュでID化してSnapshotとして保存
  - **Context Gathering**: DBから現在の請求書状態や顧客情報を取得
  - **Effect Execution**: Coreの戻り値に従い、DB更新やイベント発行を実行
- **制約**: ビジネスロジックの判定を行わず、Coreへの橋渡しに徹する

#### 3. **Functional Core (純粋関数的コア)**
- **役割**: 純粋関数によるビジネスルールの検証
- **不変条件**:
  - 請求書が `UNPAID` であること
  - 振込金額が請求額と一致（または手数料誤差範囲内）していること
- **制約**: I/O、時刻取得、乱数、外部API呼び出しを一切禁止。すべて引数で受け取る

### Embabel統合

- **非決定論的タスク**: LLMベースのアクション（振込明細解析、マッチング提案、推論説明）
- **決定論的タスク**: データ取得、フィルタリング、検証などの確定的アクション
- **GOAPワークフロー**: 両者を接合して堅牢なワークフローを構築

## 技術スタック

### Backend
- **Kotlin** 2.0+
- **Spring Boot** 3.2+
- **Embabel Agent Framework** 0.1.3
- **PostgreSQL** 15+
- **Flyway** (DB migration)
- **BLAKE3** (content hashing)
- **Arrow** (functional programming)
- **kotlinx.serialization** (JSON処理)

### Frontend
- **Next.js** 15 (App Router)
- **TypeScript** 5+
- **Tailwind CSS**
- **shadcn/ui** components

## プロジェクト構造

```
backend/
├── domain/                    # 共有ドメインモデル（全層で使用）
│   ├── model/                # Invoice, BankStatement, Customer
│   ├── proposal/             # MatchProposal, Provenance, EdgeOutput
│   └── snapshot/             # Snapshot, ReconciliationEvent
├── core/                     # Functional Core（純粋関数）
│   ├── ReconciliationCore.kt # メインロジック
│   └── validation/           # InvoiceValidator, AmountValidator
├── shell/                    # Deterministic Shell
│   ├── repository/           # InvoiceRepository, CustomerRepository
│   ├── snapshot/             # SnapshotManager, SnapshotRepository
│   ├── effect/               # EffectExecutor（副作用実行）
│   └── service/              # ReconciliationService（オーケストレーション）
├── edge/                     # Non-deterministic Edge（Embabel統合）
│   ├── tools/                # InvoiceTools, StatementTools
│   └── agents/               # ReconciliationAgent
│       ├── actions/
│       │   ├── deterministic/      # データ取得、フィルタリング
│       │   └── nondeterministic/   # LLM解析、マッチング生成
│       └── ReconciliationAgent.kt  # メインエージェント
└── api/                      # REST API
    ├── controller/           # ReconciliationController
    └── dto/                  # Request/Response DTO

frontend/
├── app/                      # Next.js App Router
│   ├── page.tsx             # メインページ
│   ├── layout.tsx           # レイアウト
│   └── globals.css          # グローバルスタイル
├── components/               # UI components
│   ├── StatementInput.tsx   # 振込明細入力
│   ├── ProposalCard.tsx     # マッチング提案カード
│   └── ProvenanceViewer.tsx # サマリー表示
└── lib/
    └── api-client.ts        # バックエンドAPIクライアント
```

## セットアップ

詳細は [SETUP.md](./SETUP.md) を参照してください。

### クイックスタート

#### 1. データベース準備（Docker - 自動ポート検出）

```bash
# スクリプトに実行権限を付与（初回のみ）
chmod +x start-db.sh stop-db.sh

# PostgreSQLを起動（空いているポートを自動検出）
./start-db.sh
```

スクリプトが自動的に：
- 空いているポート（5432-5436）を検出
- `.env`ファイルにポート設定を保存
- PostgreSQLを起動して接続情報を表示

または、ローカルPostgreSQLを使用:
```bash
createdb reconciliation
```

詳細は [DOCKER.md](./DOCKER.md) を参照。

#### 2. バックエンド起動

```bash
cd backend
./gradlew bootRun
```

#### 3. フロントエンド起動

```bash
cd frontend
npm install
npm run dev
```

#### 4. ブラウザでアクセス

`http://localhost:3000` を開く

## 使い方

1. フロントエンドで「サンプルデータを読み込む」をクリック
2. または、以下の形式で振込明細を貼り付け:
   ```
   2024/01/15 100,000円 株式会社XYZカンパニー
   2024/01/16 250,000円 カ)XYZカンパニー
   ```
3. 「消込を実行」をクリック
4. AIがマッチング提案を生成し、自動で消込処理を実行
5. 結果画面で推論証跡（Provenance）を確認可能

## 主要機能

### ✨ AI駆動のマッチング
- LLMが振込人名のバリエーション（「株式会社XYZカンパニー」「XYZカンパニー」「XYZ Company」など）を考慮してマッチング
- 金額の一致度も評価（完全一致 or 許容誤差範囲内）

### 📊 透明性の高い推論証跡
- すべてのAI判断にProvenance（推論証跡）が付与される
- なぜこのペアをマッチしたかの理由が明示される

### 🔒 堅牢なビジネスロジック
- Core層が純粋関数で実装され、完全にテスト可能
- 不変条件違反は確実に検出される

### 📦 イベントソーシング
- すべての消込処理はSnapshotとして保存される
- 過去の処理を追跡可能

## テスト

### Core層のテスト（100%カバレッジ）

```bash
cd backend
./gradlew test --tests "com.example.reconciliation.core.*"
```

Core層は純粋関数なので、モックなしでテスト可能です。

## API仕様

### POST /api/reconciliation/analyze

振込明細を解析してマッチング提案を生成し、消込を実行

**Request:**
```json
{
  "rawBankStatements": "2024/01/15 100,000円 株式会社XYZカンパニー\n2024/01/16 250,000円 カ)XYZカンパニー"
}
```

**Response:**
```json
{
  "snapshotId": "a1b2c3d4...",
  "proposals": [
    {
      "invoiceNumber": "2024-0001",
      "payerName": "株式会社XYZカンパニー",
      "amount": "100000",
      "confidence": 0.95,
      "reasoning": "請求額と振込額が完全に一致",
      "status": "RECONCILED"
    }
  ],
  "summary": {
    "total": 1,
    "reconciled": 1,
    "partiallyReconciled": 0,
    "failed": 0
  }
}
```

### GET /api/reconciliation/proposals/{snapshotId}

スナップショットIDから過去の消込結果を取得

## 設計原則

### Core層の純粋性

```kotlin
// ✅ Good: 純粋関数
fun validateMatch(
    proposal: MatchProposal,
    tolerance: BigDecimal
): Either<ValidationError, MatchProposal>

// ❌ Bad: I/O操作
fun validateMatch(proposalId: String): Result {
    val proposal = repository.findById(proposalId)  // NG!
    ...
}
```

### Provenanceの必須化

すべてのLLM出力は `EdgeOutput<T>` でラップし、Provenanceを付与:

```kotlin
data class EdgeOutput<T>(
    val result: T,
    val provenance: Provenance
)
```

### Snapshotの不変性

JCS正規化 + BLAKE3ハッシュで同じ入力は常に同じIDを生成:

```kotlin
val snapshot = snapshotManager.stabilize(edgeOutput, "MatchProposal")
// snapshot.id は常に同じハッシュ値
```

## 参考資料

- [非決定的なAIを決定論的な基盤に組み込む](https://zenn.dev/loglass/articles/e6525e7e8b7a69)
- [三層アーキテクチャ](https://zenn.dev/loglass/articles/7e40d2a253bfd3)
- [Embabel Agent Framework](https://github.com/embabel/embabel-agent)

## ライセンス

MIT License
