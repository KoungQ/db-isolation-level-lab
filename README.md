# DB Isolation Level Lab

## 목적

- `READ UNCOMMITTED`
- `READ COMMITTED`
- `REPEATABLE READ`
- `SERIALIZABLE`

위 4개 격리 수준에서 다음 현상을 직접 비교한다.

- non-repeatable read
- phantom read
- lost update
- serializable conflict
- write skew
