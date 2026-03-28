#!/usr/bin/env bash
set -euo pipefail
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
"${DIR}/run-test-method.sh" "local-postgres-repro" \
  "spring.db.dbisolationlevel.balance.service.BalanceSerializableConflictTest.serializableConflictShouldRaiseAnExceptionOnOneTransaction" "$@"
