#!/bin/bash
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$PROJECT_ROOT"

if [[ ! -f .env ]]; then
  echo "ERROR: .env file not found."
  exit 1
fi

set -a
source .env
set +a

export SPRING_PROFILES_ACTIVE=local

required_vars=(
  DB_URL
  DB_APP_USERNAME
  DB_APP_PASSWORD
  DB_MIGRATION_URL
  DB_MIGRATION_USERNAME
  DB_MIGRATION_PASSWORD
  LOGIN_THROTTLE_HMAC_SECRET
)
for variable_name in "${required_vars[@]}"; do
  if [[ -z "${!variable_name:-}" ]]; then
    echo "ERROR: Required environment variable $variable_name is missing or empty."
    exit 1
  fi
done

if [[ ${#LOGIN_THROTTLE_HMAC_SECRET} -lt 32 ]]; then
  echo "ERROR: LOGIN_THROTTLE_HMAC_SECRET must contain at least 32 characters."
  exit 1
fi

echo "Starting Holiday Support Roster backend..."
echo "Database: $DB_URL"
echo "Profile: $SPRING_PROFILES_ACTIVE"

mvn spring-boot:run
