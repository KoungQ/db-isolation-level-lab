package spring.db.dbisolationlevel.support.transaction;

import org.springframework.transaction.TransactionDefinition;

public enum IsolationLevelOption {
    READ_UNCOMMITTED(TransactionDefinition.ISOLATION_READ_UNCOMMITTED),
    READ_COMMITTED(TransactionDefinition.ISOLATION_READ_COMMITTED),
    REPEATABLE_READ(TransactionDefinition.ISOLATION_REPEATABLE_READ),
    SERIALIZABLE(TransactionDefinition.ISOLATION_SERIALIZABLE);

    private final int value;

    IsolationLevelOption(int value) {
        this.value = value;
    }

    public int value() {
        return value;
    }
}
