package app.money.transaction;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;

/** Where an entry came from. externalKey stops the same thing being saved twice. */
@Entity
public class TxnSource {
    public enum Source { SMS, IMPORT, MANUAL, RECURRING }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long txnId;
    @Enumerated(EnumType.STRING)
    private Source source;
    private String externalKey;
    private Instant receivedAt;

    protected TxnSource() {}

    public TxnSource(long txnId, Source source, String externalKey, Instant receivedAt) {
        this.txnId = txnId;
        this.source = source;
        this.externalKey = externalKey;
        this.receivedAt = receivedAt;
    }

    public Source getSource() { return source; }
    public Long getTxnId() { return txnId; }
    public void setTxnId(long txnId) { this.txnId = txnId; }
}
