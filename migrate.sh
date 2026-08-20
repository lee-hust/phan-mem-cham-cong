#!/usr/bin/env bash
# Chay migration Flyway theo service va profile.
#   ./migrate.sh chamcong dev     -> chay migration cua service chamcong tren profile dev
#   ./migrate.sh all dev          -> chay migration cua moi service trong services/
set -euo pipefail

if [[ $# -lt 2 ]]; then
  echo "Cach dung: ./migrate.sh <ten-service|all> <profile>" >&2
  exit 1
fi

if [[ "$1" == "all" ]]; then
  for d in services/*; do
    service_name=$(basename "$d")
    mvn flyway:migrate@"$service_name" -P "$2"
  done
else
  mvn flyway:migrate@"$1" -P "$2"
fi
