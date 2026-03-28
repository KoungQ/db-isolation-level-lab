#!/usr/bin/env bash

#
# 시나리오 실행기: 전체 isolation 시나리오
# 목적:
#   하나의 프로필로 현재 준비된 핵심 시나리오 전체를 실행한다.
# 포함 시나리오:
#   non-repeatable read, phantom read, lost update, serializable conflict, write skew
#

set -euo pipefail

PROFILE="${PROFILE:-local-postgres-repro}"
DB_DIR="postgres"
if [[ "${PROFILE}" == "local-mysql-repro" ]]; then
  DB_DIR="mysql"
fi

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

"${DIR}/non-repeatable-read/${DB_DIR}/read-uncommitted.sh" "$@"
"${DIR}/non-repeatable-read/${DB_DIR}/read-committed.sh" "$@"
"${DIR}/non-repeatable-read/${DB_DIR}/repeatable-read.sh" "$@"
"${DIR}/non-repeatable-read/${DB_DIR}/serializable.sh" "$@"

"${DIR}/phantom-read/${DB_DIR}/read-uncommitted.sh" "$@"
"${DIR}/phantom-read/${DB_DIR}/read-committed.sh" "$@"
"${DIR}/phantom-read/${DB_DIR}/repeatable-read.sh" "$@"
"${DIR}/phantom-read/${DB_DIR}/serializable.sh" "$@"

"${DIR}/lost-update/${DB_DIR}/read-uncommitted.sh" "$@"
"${DIR}/lost-update/${DB_DIR}/read-committed.sh" "$@"
"${DIR}/lost-update/${DB_DIR}/repeatable-read.sh" "$@"
"${DIR}/lost-update/${DB_DIR}/serializable.sh" "$@"

"${DIR}/serializable-conflict/${DB_DIR}/read-uncommitted.sh" "$@"
"${DIR}/serializable-conflict/${DB_DIR}/read-committed.sh" "$@"
"${DIR}/serializable-conflict/${DB_DIR}/repeatable-read.sh" "$@"
"${DIR}/serializable-conflict/${DB_DIR}/serializable.sh" "$@"

"${DIR}/write-skew/${DB_DIR}/read-committed.sh" "$@"
"${DIR}/write-skew/${DB_DIR}/repeatable-read.sh" "$@"
"${DIR}/write-skew/${DB_DIR}/serializable.sh" "$@"
