TRUNCATE TABLE trade_execution, trade_order, stock_position, cash_balance;

INSERT INTO cash_balance (account_id, investor_name, available_cash, version)
SELECT
    100000 + gs,
    'investor_' || gs,
    500000 + ((gs % 50) * 10000),
    0
FROM generate_series(1, 1000) AS gs;

INSERT INTO stock_position (id, account_id, stock_code, quantity, average_price)
SELECT
    gs,
    100000 + ((gs - 1) % 1000) + 1,
    LPAD(((gs - 1) % 200) + 1::text, 6, '0'),
    ((gs - 1) % 20) + 1,
    30000 + (((gs - 1) % 100) * 1000)
FROM generate_series(1, 10000) AS gs;

INSERT INTO trade_order (id, account_id, stock_code, side, status, quantity, price)
SELECT
    gs,
    CASE
        WHEN gs <= 10000 THEN 100001
        WHEN gs <= 20000 THEN 100002
        ELSE 100000 + ((gs - 1) % 1000) + 1
    END,
    LPAD(((gs - 1) % 200) + 1::text, 6, '0'),
    CASE WHEN gs % 2 = 0 THEN 'BUY' ELSE 'SELL' END,
    CASE
        WHEN gs % 10 = 0 THEN 'FILLED'
        WHEN gs % 15 = 0 THEN 'CANCELED'
        ELSE 'OPEN'
    END,
    ((gs - 1) % 10) + 1,
    30000 + (((gs - 1) % 100) * 1000)
FROM generate_series(1, 50000) AS gs;

INSERT INTO trade_execution (id, order_id, executed_quantity, executed_price)
SELECT
    gs,
    gs * 2,
    ((gs - 1) % 10) + 1,
    30000 + (((gs - 1) % 100) * 1000)
FROM generate_series(1, 20000) AS gs;
