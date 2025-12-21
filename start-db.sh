#!/bin/bash

# PostgreSQL起動スクリプト（ポート自動検出機能付き）

set -e

# カラー出力
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m' # No Color

echo -e "${GREEN}=== PostgreSQL起動スクリプト ===${NC}"

# ポート候補リスト
PORTS=(5432 5433 5434 5435 5436)
AVAILABLE_PORT=""

# 空いているポートを検出
echo "空いているポートを検索中..."
for PORT in "${PORTS[@]}"; do
    if ! lsof -Pi :$PORT -sTCP:LISTEN -t >/dev/null 2>&1; then
        AVAILABLE_PORT=$PORT
        echo -e "${GREEN}✓ ポート $PORT が利用可能です${NC}"
        break
    else
        echo -e "${YELLOW}⚠ ポート $PORT は既に使用されています${NC}"
    fi
done

if [ -z "$AVAILABLE_PORT" ]; then
    echo -e "${RED}✗ 利用可能なポートが見つかりませんでした (5432-5436)${NC}"
    exit 1
fi

# .envファイルに書き込み
ENV_FILE=".env"
if [ ! -f "$ENV_FILE" ]; then
    echo ".envファイルを作成中..."
    cp .env.example .env
fi

# ポート番号を更新
if grep -q "^POSTGRES_PORT=" "$ENV_FILE"; then
    # 既存のPOSTGRES_PORTを更新（macOSとLinux両対応）
    if [[ "$OSTYPE" == "darwin"* ]]; then
        sed -i '' "s/^POSTGRES_PORT=.*/POSTGRES_PORT=$AVAILABLE_PORT/" "$ENV_FILE"
    else
        sed -i "s/^POSTGRES_PORT=.*/POSTGRES_PORT=$AVAILABLE_PORT/" "$ENV_FILE"
    fi
else
    # POSTGRES_PORTが存在しない場合は追加
    echo "POSTGRES_PORT=$AVAILABLE_PORT" >> "$ENV_FILE"
fi

echo -e "${GREEN}✓ .envファイルにPOSTGRES_PORT=$AVAILABLE_PORT を設定しました${NC}"

# docker-compose.override.ymlを生成
OVERRIDE_FILE="docker-compose.override.yml"
cat > "$OVERRIDE_FILE" <<EOF
services:
  postgres:
    ports:
      - "$AVAILABLE_PORT:5432"
EOF

echo -e "${GREEN}✓ docker-compose.override.ymlを生成しました${NC}"

# 既存のコンテナを停止・削除
echo "既存のコンテナを停止中..."
docker-compose down >/dev/null 2>&1 || true

# PostgreSQLコンテナを起動
echo "PostgreSQLコンテナを起動中..."
docker-compose up -d

# 起動待機
echo "起動を待機中..."
sleep 3

# ヘルスチェック
MAX_RETRIES=30
RETRY_COUNT=0

while [ $RETRY_COUNT -lt $MAX_RETRIES ]; do
    if docker-compose exec -T postgres pg_isready -U postgres >/dev/null 2>&1; then
        echo -e "${GREEN}✓ PostgreSQLが起動しました！${NC}"
        echo ""
        echo -e "${GREEN}=== 接続情報 ===${NC}"
        echo "Host: localhost"
        echo "Port: $AVAILABLE_PORT"
        echo "Database: reconciliation"
        echo "User: postgres"
        echo "Password: postgres"
        echo ""
        echo -e "${GREEN}JDBC URL: jdbc:postgresql://localhost:$AVAILABLE_PORT/reconciliation${NC}"
        echo ""
        echo -e "${YELLOW}バックエンドを起動する前に、この設定を確認してください。${NC}"
        exit 0
    fi

    RETRY_COUNT=$((RETRY_COUNT + 1))
    echo "待機中... ($RETRY_COUNT/$MAX_RETRIES)"
    sleep 1
done

echo -e "${RED}✗ PostgreSQLの起動に失敗しました${NC}"
echo "ログを確認してください: docker-compose logs postgres"
exit 1
