package app.money.transaction;

import app.money.rules.TxnStatus;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface Txns extends JpaRepository<Txn, Long>, JpaSpecificationExecutor<Txn> {
    List<Txn> findByTransferGroup(UUID group);

    List<Txn> findByTransferGroupInAndDeletedAtIsNull(Collection<UUID> groups);

    long countByStatusAndDeletedAtIsNull(TxnStatus status);

    List<Txn> findByStatusAndDeletedAtIsNullOrderByTxnAtDesc(TxnStatus status);

    /** A transfer shows as one line, so its "in" half is left out. */
    @Query("select t from Txn t where t.deletedAt is null and t.txnDate <= ?1 and t.type <> app.money.rules.TxnType.TRANSFER_IN order by t.txnAt desc, t.id desc")
    List<Txn> latest(LocalDate until, Limit limit);

    @Query("select coalesce(sum(t.amount), 0) from Txn t where t.refundOf = ?1 and t.deletedAt is null and t.status <> app.money.rules.TxnStatus.REVERSED and t.id <> ?2")
    long refundedApartFrom(long purchaseId, long refundId);
}
