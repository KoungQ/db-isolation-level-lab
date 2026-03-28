#!/usr/bin/env bash

set -euo pipefail

if [[ $# -lt 1 ]]; then
  echo "usage: $0 <fully-qualified-test-class> [extra-gradle-args...]"
  exit 1
fi

TEST_CLASS="$1"
shift

PROFILE="${PROFILE:-local-postgres-repro}"

echo "Running scenario test"
echo "  profile: ${PROFILE}"
echo "  test:    ${TEST_CLASS}"

./gradlew test -Dit.profile="${PROFILE}" --tests "${TEST_CLASS}" "$@"
