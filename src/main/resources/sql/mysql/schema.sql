CREATE TABLE IF NOT EXISTS cash_balance (
    account_id BIGINT PRIMARY KEY,
    investor_name VARCHAR(100) NOT NULL,
    available_cash INT NOT NULL,
    version INT NOT NULL DEFAULT 0
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS stock_position (
    id BIGINT PRIMARY KEY,
    account_id BIGINT NOT NULL,
    stock_code VARCHAR(20) NOT NULL,
    quantity INT NOT NULL,
    average_price INT NOT NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS trade_order (
    id BIGINT PRIMARY KEY,
    account_id BIGINT NOT NULL,
    stock_code VARCHAR(20) NOT NULL,
    side VARCHAR(10) NOT NULL,
    status VARCHAR(30) NOT NULL,
    quantity INT NOT NULL,
    price INT NOT NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS trade_execution (
    id BIGINT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    executed_quantity INT NOT NULL,
    executed_price INT NOT NULL
) ENGINE=InnoDB;
