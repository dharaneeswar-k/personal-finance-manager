package app.money.transaction;

import app.money.rules.TxnStatus;
import app.money.rules.TxnType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** One line in a list. amountPaise is minus when money leaves. */
public record TxnView(long id, TxnType type, TxnStatus status, String name, long amountPaise, LocalDate date, Instant at,
                      long accountId, String account, Long toAccountId, String toAccount,
                      Long categoryId, String category, String merchant, String note, Long refundOf, List<PartView> parts) {

    public record PartView(long categoryId, String category, long amountPaise) {}
}
