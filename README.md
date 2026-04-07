# DB Isolation Level Lab

`MySQL`과 `PostgreSQL`에서 트랜잭션 격리 수준을 직접 비교 실험하는 프로젝트다.  
도메인은 증권 계좌, 주문, 보유 포지션을 사용하지만, 목적은 증권사 전체 시스템 구현이 아니라 isolation level 차이 관찰이다.

## 목표

- `READ UNCOMMITTED`, `READ COMMITTED`, `REPEATABLE READ`, `SERIALIZABLE`를 직접 비교한다.
- 같은 시나리오를 `PostgreSQL`과 `MySQL(InnoDB)`에서 반복 실행한다.
- 동시성 현상을 테스트 코드로 재현 가능하게 유지한다.
- 성능 비교는 별도 비즈니스 endpoint와 `k6`로 확장 가능하게 둔다.

## 현재 구조

### 애플리케이션 코드

- `balance`: 예수금 조회/수정
- `order`: 미체결 주문 수 조회, `OPEN` 주문 생성/삭제
- `position`: 보유 수량 조회/수정

패키지 구조:

```text
src/main/java/.../balance/controller
src/main/java/.../balance/dto
src/main/java/.../balance/repository
src/main/java/.../balance/service
src/main/java/.../order/controller
src/main/java/.../order/dto
src/main/java/.../order/repository
src/main/java/.../order/service
src/main/java/.../position/controller
src/main/java/.../position/dto
src/main/java/.../position/repository
src/main/java/.../position/service
src/main/java/.../support/transaction
```

역할:

- `controller`: `k6` 같은 부하 테스트를 위한 일반 비즈니스 endpoint
- `dto`: request/response record
- `repository`: `JdbcTemplate` 기반 SQL 실행
- `service`: 최소 비즈니스 로직

### 테스트 코드

시나리오 재현은 운영 코드가 아니라 테스트 코드에서 수행한다.

```text
src/test/java/.../balance/service
src/test/java/.../order/service
src/test/java/.../position/service
src/test/java/.../support
```

시나리오 테스트에서는 `CountDownLatch`, `ExecutorService`, `TransactionTemplate`로 트랜잭션 A/B 순서를 강제로 맞춘다.

## 데이터베이스와 시드

`docker compose`로 `postgres`, `mysql`를 함께 띄운다.

테이블:

- `cash_balance`
- `stock_position`
- `trade_order`
- `trade_execution`

시드 전략:

- `repro`: 현상 재현용 소량 데이터
- `perf`: 성능 관찰용 대량 데이터

기본 시드 규모:

- `repro`
  - `cash_balance`: 6건
  - `stock_position`: 12건
  - `trade_order`: 40건
  - `trade_execution`: 12건
- `perf`
  - `cash_balance`: 1,000건
  - `stock_position`: 10,000건
  - `trade_order`: 50,000건
  - `trade_execution`: 20,000건

## 실험 시나리오

### 핵심 비교 세트

핵심 시나리오 4개를 4개 격리 수준, 2개 DB에서 반복 실행한다.

- `non-repeatable read`
- `phantom read`
- `lost update`
- `serializable conflict`

비교 기준:

- isolation level 4개
  - `READ UNCOMMITTED`
  - `READ COMMITTED`
  - `REPEATABLE READ`
  - `SERIALIZABLE`
- DB 2개
  - `PostgreSQL`
  - `MySQL`

핵심 비교 세트:

- `4개 시나리오 x 4개 레벨 x 2개 DB = 32개`

### 추가 시나리오

- `write skew`

이 시나리오도 4개 격리 수준과 2개 DB에서 실행할 수 있게 열어두었다.

## 도메인 단순화 원칙

이 프로젝트는 실제 증권사 매칭 엔진 전체를 구현하지 않는다.

- 주문 매칭, 체결, 정산 전체 흐름은 생략한다.
- isolation level 실험에 필요한 최소 로직만 유지한다.
- 예를 들어 `order` 도메인은 필요할 때 `OPEN` 상태 주문을 직접 생성해 phantom read를 재현한다.

즉 핵심은 “현실적인 데이터 맥락”이지, “완전한 증권 업무 시스템”이 아니다.

## 실행 방식

### 기본 테스트

기본 `./gradlew test`는 가벼운 테스트만 실행한다.

```bash
./gradlew test
```

### 프로필 기반 시나리오 테스트

DB가 필요한 시나리오 테스트는 `it.profile` 시스템 프로퍼티를 사용한다.

예시:

```bash
./gradlew test -Dit.profile=local-postgres-repro
./gradlew test -Dit.profile=local-mysql-repro
./gradlew test -Dit.profile=local-postgres-perf
```

### 시나리오 스크립트

핵심 비교 세트는 아래 구조로 실행할 수 있다.

```text
scenarios/<scenario>/<db>/<isolation-level>.sh
```

예시:

```bash
./scenarios/non-repeatable-read/postgres/read-uncommitted.sh
./scenarios/non-repeatable-read/mysql/repeatable-read.sh
./scenarios/lost-update/postgres/serializable.sh
./scenarios/serializable-conflict/mysql/serializable.sh
```

전체 실행:

```bash
PROFILE=local-postgres-repro ./scenarios/run-all.sh
PROFILE=local-mysql-repro ./scenarios/run-all.sh
```

## 성능 실험

정합성 재현은 테스트 코드가 담당한다.  
성능 비교는 일반 비즈니스 endpoint를 대상으로 `k6`를 사용한다.

현재 endpoint는 아래 도메인에 준비되어 있다.

- `balance`
- `order`
- `position`

관측용으로는 다음 구성을 사용한다.

- `Spring Boot Actuator`
- `Prometheus`
- `Grafana`

## 주의할 점

- `H2`로 대체하지 않는다.
- `JPA//`를 실험 중심에 두지 않는다.
- 같은 이름의 isolation level이라도 DB 구현은 다를 수 있다.
- 로그만 보지 말고 최종 데이터와 예외를 같이 확인한다.
- 격리 수준만으로 모든 경쟁 상태가 해결되지는 않는다.

## 주요 파일

- [build.gradle](/Users/koungq/IdeaProjects/db-isolation-level/build.gradle)
- [docker-compose.yml](/Users/koungq/IdeaProjects/db-isolation-level/docker-compose.yml)
- [application.yml](/Users/koungq/IdeaProjects/db-isolation-level/src/main/resources/application.yml)
- [run-all.sh](/Users/koungq/IdeaProjects/db-isolation-level/scenarios/run-all.sh)
- [IsolationLevelOption.java](/Users/koungq/IdeaProjects/db-isolation-level/src/main/java/spring/db/dbisolationlevel/support/transaction/IsolationLevelOption.java)
