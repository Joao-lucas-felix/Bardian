#!/usr/bin/env bash
# Verifica inicialização HTTP, acesso ao banco e persistência do volume local.
# Pré-condição: secrets/db_password existe; o script não remove volumes.
set -euo pipefail

service_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$service_dir"

docker compose up --build -d

# A prontidão do banco antecede o início do serviço, mas o HTTP pode levar mais tempo.
response=""
for attempt in $(seq 1 60); do
  if response="$(curl --silent --show-error --fail 'http://localhost:8080/api/v1/greeting?name=Joao' 2>/dev/null)"; then
    break
  fi
  sleep 2
done
if [[ "$response" != '{"message":"Hello, Joao!"}' ]]; then
  echo "A saudação HTTP não retornou a resposta esperada: $response" >&2
  exit 1
fi

query_result="$(docker compose exec -T db psql -U bardian -d bardian_auth -tAc 'SELECT 1')"
if [[ "$query_result" != "1" ]]; then
  echo "A consulta de verificação ao PostgreSQL falhou: $query_result" >&2
  exit 1
fi

# A tabela é exclusiva da verificação e é removida após testar o novo início.
marker="compose_$(date +%s)_$$"
docker compose exec -T db psql -U bardian -d bardian_auth -v ON_ERROR_STOP=1 -c \
  'CREATE TABLE IF NOT EXISTS _bardian_compose_verification (marker text PRIMARY KEY)'
docker compose exec -T db psql -U bardian -d bardian_auth -v ON_ERROR_STOP=1 -c \
  "INSERT INTO _bardian_compose_verification (marker) VALUES ('$marker')"

docker compose down
docker compose up -d

persisted="$(docker compose exec -T db psql -U bardian -d bardian_auth -tAc \
  "SELECT marker FROM _bardian_compose_verification WHERE marker = '$marker'")"
if [[ "$persisted" != "$marker" ]]; then
  echo "O marcador não persistiu após reiniciar os contêineres" >&2
  exit 1
fi

docker compose exec -T db psql -U bardian -d bardian_auth -v ON_ERROR_STOP=1 -c \
  'DROP TABLE _bardian_compose_verification'
echo 'Compose: HTTP, PostgreSQL e persistência verificados.'
