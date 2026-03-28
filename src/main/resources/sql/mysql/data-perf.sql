SET FOREIGN_KEY_CHECKS = 0;
TRUNCATE TABLE trade_execution;
TRUNCATE TABLE trade_order;
TRUNCATE TABLE stock_position;
TRUNCATE TABLE cash_balance;
SET FOREIGN_KEY_CHECKS = 1;

INSERT INTO cash_balance (account_id, investor_name, available_cash, version)
WITH digits AS (
    SELECT 0 AS d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
    UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9
),
numbers AS (
    SELECT
        ones.d
        + tens.d * 10
        + hundreds.d * 100
        + thousands.d * 1000 + 1 AS n
    FROM digits ones
    CROSS JOIN digits tens
    CROSS JOIN digits hundreds
    CROSS JOIN digits thousands
)
SELECT
    100000 + n,
    CONCAT('investor_', n),
    500000 + ((n % 50) * 10000),
    0
FROM numbers
WHERE n <= 1000;

INSERT INTO stock_position (id, account_id, stock_code, quantity, average_price)
WITH digits AS (
    SELECT 0 AS d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
    UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9
),
numbers AS (
    SELECT
        ones.d
        + tens.d * 10
        + hundreds.d * 100
        + thousands.d * 1000
        + ten_thousands.d * 10000 + 1 AS n
    FROM digits ones
    CROSS JOIN digits tens
    CROSS JOIN digits hundreds
    CROSS JOIN digits thousands
    CROSS JOIN digits ten_thousands
)
SELECT
    n,
    100000 + MOD(n - 1, 1000) + 1,
    LPAD(MOD(n - 1, 200) + 1, 6, '0'),
    MOD(n - 1, 20) + 1,
    30000 + (MOD(n - 1, 100) * 1000)
FROM numbers
WHERE n <= 10000;

INSERT INTO trade_order (id, account_id, stock_code, side, status, quantity, price)
WITH digits AS (
    SELECT 0 AS d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
    UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9
),
numbers AS (
    SELECT
        ones.d
        + tens.d * 10
        + hundreds.d * 100
        + thousands.d * 1000
        + ten_thousands.d * 10000 + 1 AS n
    FROM digits ones
    CROSS JOIN digits tens
    CROSS JOIN digits hundreds
    CROSS JOIN digits thousands
    CROSS JOIN digits ten_thousands
)
SELECT
    n,
    CASE
        WHEN n <= 10000 THEN 100001
        WHEN n <= 20000 THEN 100002
        ELSE 100000 + MOD(n - 1, 1000) + 1
    END,
    LPAD(MOD(n - 1, 200) + 1, 6, '0'),
    CASE WHEN MOD(n, 2) = 0 THEN 'BUY' ELSE 'SELL' END,
    CASE
        WHEN MOD(n, 10) = 0 THEN 'FILLED'
        WHEN MOD(n, 15) = 0 THEN 'CANCELED'
        ELSE 'OPEN'
    END,
    MOD(n - 1, 10) + 1,
    30000 + (MOD(n - 1, 100) * 1000)
FROM numbers
WHERE n <= 50000;

INSERT INTO trade_execution (id, order_id, executed_quantity, executed_price)
WITH digits AS (
    SELECT 0 AS d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
    UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9
),
numbers AS (
    SELECT
        ones.d
        + tens.d * 10
        + hundreds.d * 100
        + thousands.d * 1000
        + ten_thousands.d * 10000 + 1 AS n
    FROM digits ones
    CROSS JOIN digits tens
    CROSS JOIN digits hundreds
    CROSS JOIN digits thousands
    CROSS JOIN digits ten_thousands
)
SELECT
    n,
    n * 2,
    MOD(n - 1, 10) + 1,
    30000 + (MOD(n - 1, 100) * 1000)
FROM numbers
WHERE n <= 20000;
