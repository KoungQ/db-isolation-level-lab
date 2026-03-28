#!/usr/bin/env bash
set -euo pipefail
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
"${DIR}/run-scenario.sh" "spring.db.dbisolationlevel.balance.service.BalanceWriteSkewTest" -Dit.profile=local-postgres-repro "$@"
