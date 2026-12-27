package app.money.transaction;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

@Entity
class TxnSplit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long txnId;
    private Long categoryId;
    private long amount;

    protected TxnSplit() {}

    TxnSplit(long txnId, long categoryId, long amount) {
        this.txnId = txnId;
        this.categoryId = categoryId;
        this.amount = amount;
    }

    Long getTxnId() { return txnId; }
    Long getCategoryId() { return categoryId; }
    long getAmount() { return amount; }
}
