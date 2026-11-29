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

echo "Starting Holiday Support Roster backend..."
echo "Database: $DB_URL"
echo "Profile: $SPRING_PROFILES_ACTIVE"

mvn spring-boot:run
