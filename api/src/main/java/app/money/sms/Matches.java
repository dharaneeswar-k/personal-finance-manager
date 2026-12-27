package app.money.sms;

import app.money.rules.TxnType;
import app.money.transaction.Txn;
import app.money.transaction.Txns;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Finds entries that may be the same money. It only finds: he decides, unless the reference numbers agree. */
@Component
class Matches {
    private static final Duration TRANSFER_TIME = Duration.ofHours(2);
    private final Txns txns;

    Matches(Txns txns) {
        this.txns = txns;
    }

    /** The other side of a transfer: other account, other direction, same amount, within 2 hours. Same reference wins. */
    Optional<Txn> transfer(Txn t) {
        if (t.getType() != TxnType.EXPENSE && t.getType() != TxnType.INCOME) return Optional.empty();
        TxnType other = t.getType() == TxnType.EXPENSE ? TxnType.INCOME : TxnType.EXPENSE;
        return txns.otherSides(other, t.getAmount(), t.getAccountId(), t.getTxnAt().minus(TRANSFER_TIME), t.getTxnAt().plus(TRANSFER_TIME)).stream()
                .min(Comparator.comparing((Txn o) -> t.getRefNo() == null || !t.getRefNo().equals(o.getRefNo())).thenComparing(nearest(t)));
    }

    /** Something he typed himself for the same payment: same account, amount and direction, at most a day apart. */
    Optional<Txn> typedByHand(Txn t) {
        return same(t).min(nearest(t));
    }

    /** The empty half of a transfer whose other half has this same reference number. */
    Optional<Txn> waitingHalf(Txn t) {
        if (t.getRefNo() == null) return Optional.empty();
        return same(t).filter(o -> o.getTransferGroup() != null && txns.findByTransferGroup(o.getTransferGroup()).stream()
                .anyMatch(h -> !h.isDeleted() && t.getRefNo().equals(h.getRefNo()))).findFirst();
    }

    private Stream<Txn> same(Txn t) {
        List<Txn> found = txns.withoutSms(t.getAccountId(), t.getAmount(), t.getTxnDate().minusDays(1), t.getTxnDate().plusDays(1));
        return found.stream().filter(o -> o.getType().isMoneyIn() == t.getType().isMoneyIn() && !o.getId().equals(t.getId()));
    }

    private static Comparator<Txn> nearest(Txn t) {
        return Comparator.comparing(o -> Duration.between(o.getTxnAt(), t.getTxnAt()).abs());
    }
}
