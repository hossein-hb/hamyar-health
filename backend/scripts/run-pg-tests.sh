#!/usr/bin/env bash
# Runs every PostgreSQL integration test through Testcontainers.
#
# Usage (from any directory):
#   backend/scripts/run-pg-tests.sh [extra maven args]
#
# Requirements:
#   - Docker must be available. The tests start postgres:16-alpine containers.
#   - No HAMYAR_PG_TEST_URL is needed. If it is set together with
#     HAMYAR_PG_TEST_USERNAME / HAMYAR_PG_TEST_PASSWORD, those values take
#     precedence over the container connection values.
#   - When Docker is not available, the Testcontainers extension skips the
#     PostgreSQL tests instead of failing.
#
# Examples:
#   ./scripts/run-pg-tests.sh
#   ./scripts/run-pg-tests.sh -Dtest=SlotAddressPostgresIntegrationTest

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$BACKEND_DIR"

if ! docker info >/dev/null 2>&1; then
  echo "Warning: Docker is not available; Testcontainers will skip the PostgreSQL tests." >&2
fi

PG_TESTS="$(
  grep -rl 'extends AbstractPostgresIntegrationTest' src/test/java \
    | xargs -n1 basename \
    | sed 's/\.java$//' \
    | sort \
    | paste -sd, -
)"

if [ -z "$PG_TESTS" ]; then
  echo "No PostgreSQL integration test classes found under src/test/java." >&2
  exit 1
fi

echo "Running PostgreSQL integration tests via Testcontainers: $PG_TESTS"
exec ./mvnw -Dtest="$PG_TESTS" test "$@"
