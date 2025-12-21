#!/bin/bash

# PostgreSQL停止スクリプト

set -e

GREEN='\033[0;32m'
NC='\033[0m'

echo -e "${GREEN}=== PostgreSQL停止スクリプト ===${NC}"

# コンテナを停止
echo "PostgreSQLコンテナを停止中..."
docker-compose down

echo -e "${GREEN}✓ PostgreSQLを停止しました${NC}"
echo ""
echo "データは保持されています。"
echo "完全に削除したい場合は: docker-compose down -v"
