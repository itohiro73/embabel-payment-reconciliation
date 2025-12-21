# セットアップガイド

## 前提条件

- **JDK**: 21以上
- **Node.js**: 20以上
- **PostgreSQL**: 15以上
- **Gradle**: 8.5以上（Wrapperを使用）

## データベースのセットアップ

### 方法1: Docker Compose を使用（推奨）

最も簡単な方法です。Dockerがインストールされている場合はこちらを推奨します。

```bash
# PostgreSQLコンテナを起動
docker-compose up -d

# 起動確認
docker-compose ps
```

詳細は [DOCKER.md](./DOCKER.md) を参照してください。

### 方法2: ローカルPostgreSQLを使用

既にPostgreSQLがインストールされている場合:

```bash
# PostgreSQLに接続
psql -U postgres

# データベース作成
CREATE DATABASE reconciliation;

# 接続確認
\c reconciliation
\q
```

### 環境変数の設定（オプション）

`backend/src/main/resources/application.yml` のデータベース接続情報を必要に応じて変更してください。

または、`.env`ファイルを作成：

```bash
# .env.exampleをコピー
cp .env.example .env

# .envを編集してOPENAI_API_KEYなどを設定
```

## バックエンドのセットアップ

### 1. ディレクトリ移動

```bash
cd backend
```

### 2. Gradle Wrapperのセットアップ

```bash
# Gradle Wrapperがない場合は生成
gradle wrapper

# 権限付与（macOS/Linux）
chmod +x gradlew
```

### 3. ビルド

```bash
./gradlew build
```

### 4. テスト実行

```bash
./gradlew test
```

### 5. アプリケーション起動

```bash
./gradlew bootRun
```

バックエンドは `http://localhost:8080` で起動します。

## フロントエンドのセットアップ

### 1. ディレクトリ移動

```bash
cd frontend
```

### 2. 依存関係のインストール

```bash
npm install
```

### 3. 開発サーバー起動

```bash
npm run dev
```

フロントエンドは `http://localhost:3000` で起動します。

## Embabel設定

### LLM APIキーの設定

Embabelを使用するには、OpenAI APIキーまたは他のLLMプロバイダーのAPIキーが必要です。

#### 環境変数で設定（推奨）

```bash
export OPENAI_API_KEY="your-api-key-here"
```

#### application.ymlで設定

`backend/src/main/resources/application.yml`:

```yaml
embabel:
  agent:
    default-model: gpt-4
    temperature: 0.7
    openai-api-key: ${OPENAI_API_KEY}
```

## 動作確認

### 1. バックエンドのヘルスチェック

```bash
curl http://localhost:8080/api/reconciliation/health
```

期待されるレスポンス:
```json
{"status":"healthy"}
```

### 2. フロントエンドアクセス

ブラウザで `http://localhost:3000` にアクセス

### 3. サンプルデータで消込実行

1. フロントエンドで「サンプルデータを読み込む」をクリック
2. 「消込を実行」をクリック
3. マッチング結果が表示されることを確認

## トラブルシューティング

### データベース接続エラー

```
FATAL: password authentication failed for user "postgres"
```

→ `application.yml` のデータベース接続情報を確認してください。

### Embabel関連エラー

```
Agent configuration not found
```

→ `@EnableAgents` アノテーションが `Application.kt` に付与されているか確認してください。

### CORS エラー

```
Access to fetch at 'http://localhost:8080/api/...' has been blocked by CORS policy
```

→ `CorsConfig.kt` で `http://localhost:3000` が許可されているか確認してください。

## 開発時の注意事項

### 三層アーキテクチャの遵守

- **Core層**: I/O禁止、純粋関数のみ
- **Shell層**: ビジネスロジック判定禁止、Coreへの橋渡しのみ
- **Edge層**: 非決定論的処理、必ずProvenanceを生成

### テストの実行

Core層は100%テストカバレッジを目指してください：

```bash
cd backend
./gradlew test --tests "com.example.reconciliation.core.*"
```

### コードフォーマット

Kotlinのコードフォーマットを適用：

```bash
./gradlew ktlintFormat
```

## 本番環境へのデプロイ

### バックエンド

```bash
cd backend
./gradlew bootJar
java -jar build/libs/payment-reconciliation-backend-0.0.1-SNAPSHOT.jar
```

### フロントエンド

```bash
cd frontend
npm run build
npm start
```

または、Vercel/Netlifyなどにデプロイ可能です。
