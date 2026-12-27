package app.money.rules;

public enum TxnType {
    EXPENSE(false), INCOME(true),
    TRANSFER_OUT(false), TRANSFER_IN(true),
    REFUND(true),
    LENT(false), BORROWED(true),
    REPAYMENT_IN(true), REPAYMENT_OUT(false);

    private final boolean moneyIn;

    TxnType(boolean moneyIn) {
        this.moneyIn = moneyIn;
    }

    public boolean isMoneyIn() {
        return moneyIn;
    }

    public boolean isTransfer() {
        return this == TRANSFER_OUT || this == TRANSFER_IN;
    }
}
