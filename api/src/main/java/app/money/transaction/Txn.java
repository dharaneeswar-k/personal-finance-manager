package app.money.transaction;

import app.money.common.IndiaTime;
import app.money.rules.TxnStatus;
import app.money.rules.TxnType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
public class Txn {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long accountId;
    @Enumerated(EnumType.STRING)
    private TxnType type;
    private long amount;
    private Instant txnAt;
    private LocalDate txnDate;
    private String merchantRaw;
    private String merchant;
    private Long categoryId;
    private String note;
    private String refNo;
    @Enumerated(EnumType.STRING)
    private TxnStatus status = TxnStatus.OK;
    private UUID transferGroup;
    private Long refundOf;
    private Long personId;
    private Instant deletedAt;

    protected Txn() {}

    public Txn(long accountId, TxnType type, long amount, Instant at) {
        this.accountId = accountId;
        this.type = type;
        this.amount = amount;
        setAt(at);
    }

    public Long getId() { return id; }
    public Long getAccountId() { return accountId; }
    public void setAccountId(long accountId) { this.accountId = accountId; }
    public TxnType getType() { return type; }
    public void setType(TxnType type) { this.type = type; }
    public long getAmount() { return amount; }
    public void setAmount(long amount) { this.amount = amount; }
    public Instant getTxnAt() { return txnAt; }
    public LocalDate getTxnDate() { return txnDate; }
    public String getMerchant() { return merchant; }
    public void setMerchant(String merchant) { this.merchant = merchant; }
    /** The shop or person exactly as the bank wrote it. */
    public String getMerchantRaw() { return merchantRaw; }
    public void setMerchantRaw(String merchantRaw) { this.merchantRaw = merchantRaw; }
    public String getRefNo() { return refNo; }
    public void setRefNo(String refNo) { this.refNo = refNo; }
    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public TxnStatus getStatus() { return status; }
    public void setStatus(TxnStatus status) { this.status = status; }
    public UUID getTransferGroup() { return transferGroup; }
    public void setTransferGroup(UUID group) { this.transferGroup = group; }
    public Long getRefundOf() { return refundOf; }
    public void setRefundOf(Long refundOf) { this.refundOf = refundOf; }
    public Long getPersonId() { return personId; }
    public void setPersonId(Long personId) { this.personId = personId; }
    public boolean isDeleted() { return deletedAt != null; }
    public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }

    /** The time and its India date always change together. */
    public final void setAt(Instant at) {
        this.txnAt = at;
        this.txnDate = IndiaTime.dayOf(at);
    }
}
