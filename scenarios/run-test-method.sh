#!/usr/bin/env bash

set -euo pipefail

if [[ $# -lt 2 ]]; then
  echo "usage: $0 <profile> <fully-qualified-test-class.method> [extra-gradle-args...]"
  exit 1
fi

PROFILE="$1"
TEST_METHOD="$2"
shift 2

echo "Running scenario test"
echo "  profile: ${PROFILE}"
echo "  test:    ${TEST_METHOD}"

./gradlew test -Dit.profile="${PROFILE}" --tests "${TEST_METHOD}" "$@"
