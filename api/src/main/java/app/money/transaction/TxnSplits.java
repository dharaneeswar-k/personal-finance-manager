package app.money.transaction;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface TxnSplits extends JpaRepository<TxnSplit, Long> {
    List<TxnSplit> findByTxnIdInOrderById(Collection<Long> txnIds);

    boolean existsByTxnId(long txnId);

    @Modifying
    @Query("delete from TxnSplit s where s.txnId = ?1")
    void removeAllOf(long txnId);
}
