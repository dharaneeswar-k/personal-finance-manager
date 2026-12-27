package app.money.transaction;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TxnSources extends JpaRepository<TxnSource, Long> {
    Optional<TxnSource> findBySourceAndExternalKey(TxnSource.Source source, String externalKey);

    java.util.List<TxnSource> findByTxnId(long txnId);
}
