# Docker セットアップガイド

## PostgreSQL の起動（Docker Compose）

### 前提条件

- Docker Desktop がインストールされていること
- Docker Compose が利用可能であること

### 1. PostgreSQL コンテナの起動（自動ポート検出）

**推奨: 起動スクリプトを使用**

プロジェクトルートで以下のコマンドを実行：

```bash
# スクリプトに実行権限を付与（初回のみ）
chmod +x start-db.sh stop-db.sh

# PostgreSQLを起動（ポート自動検出）
./start-db.sh
```

このスクリプトは以下を自動実行します：
- ポート5432-5436の中から空いているポートを検出
- `.env`ファイルにポート番号を保存
- `docker-compose.override.yml`を生成
- PostgreSQLコンテナを起動
- 起動完了を待機してJDBC URLを表示

**手動起動する場合:**

```bash
docker-compose up -d
```

これにより、PostgreSQL 15がポート5432で起動します（ポートが使用中の場合はエラー）。

### 2. 起動確認

```bash
# コンテナの状態確認
docker-compose ps

# ログ確認
docker-compose logs postgres

# ヘルスチェック
docker-compose exec postgres pg_isready -U postgres
```

期待される出力:
```
/var/run/postgresql:5432 - accepting connections
```

### 3. データベース接続確認

```bash
# psqlで接続
docker-compose exec postgres psql -U postgres -d reconciliation

# 接続できたら以下のコマンドでテーブル一覧を確認（初回は空）
\dt

# 終了
\q
```

### 4. PostgreSQL の停止

**推奨: 停止スクリプトを使用**

```bash
./stop-db.sh
```

**手動で停止する場合:**

```bash
# 停止（データは保持）
docker-compose stop

# 停止してコンテナ削除（データは保持）
docker-compose down

# 停止してコンテナとボリューム削除（データも削除）
docker-compose down -v
```

## 接続情報

| 項目 | 値 |
|------|-----|
| Host | localhost |
| Port | 5432 |
| Database | reconciliation |
| User | postgres |
| Password | postgres |

## トラブルシューティング

### ポート5432が既に使用されている

```bash
# 既存のPostgreSQLを停止
brew services stop postgresql

# または、docker-compose.ymlのポートを変更
ports:
  - "5433:5432"  # ホスト側を5433に変更
```

その場合、`backend/src/main/resources/application.yml`も更新：

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5433/reconciliation
```

### コンテナが起動しない

```bash
# ログを確認
docker-compose logs postgres

# コンテナを完全に削除して再起動
docker-compose down -v
docker-compose up -d
```

### データをリセットしたい

```bash
# ボリュームごと削除（全データ削除）
docker-compose down -v

# 再起動
docker-compose up -d
```

## 本番環境での利用

本番環境では、以下の変更を推奨します：

1. **強力なパスワード設定**
   ```yaml
   environment:
     POSTGRES_PASSWORD: <strong-password>
   ```

2. **環境変数ファイルの利用**
   ```bash
   # .envファイルを作成
   cp .env.example .env
   # .envを編集してパスワード等を設定
   ```

   docker-compose.ymlを更新:
   ```yaml
   environment:
     POSTGRES_PASSWORD: ${POSTGRES_PASSWORD}
   ```

3. **バックアップの設定**
   ```bash
   # 定期的なバックアップスクリプト
   docker-compose exec postgres pg_dump -U postgres reconciliation > backup.sql
   ```
