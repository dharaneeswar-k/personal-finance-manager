package app.money.rules;

import java.time.LocalDate;
import java.util.List;

/** What counts as spending and income. See docs/04-money-rules.md. Amounts are paise. */
public final class MoneyRules {

    private MoneyRules() {}

    /** Spending on one day in one category. Negative for a refund. */
    public record Spend(LocalDate date, Long categoryId, long amount) {}

    public static List<Spend> spending(Movement m) {
        if (m.status() == TxnStatus.REVERSED) return List.of();
        return switch (m.type()) {
            case EXPENSE -> m.parts().isEmpty()
                    ? List.of(new Spend(m.date(), m.categoryId(), m.amount()))
                    : m.parts().stream().map(p -> new Spend(m.date(), p.categoryId(), p.amount())).toList();
            // A linked refund corrects the day, month and category of its purchase.
            case REFUND -> List.of(new Spend(
                    m.purchaseDate() != null ? m.purchaseDate() : m.date(),
                    m.purchaseCategoryId() != null ? m.purchaseCategoryId() : m.categoryId(),
                    -m.amount()));
            default -> List.of();
        };
    }

    public static long income(Movement m) {
        return m.status() != TxnStatus.REVERSED && m.type() == TxnType.INCOME ? m.amount() : 0;
    }

    /** How a transaction changes the balance of its own account. */
    public static long balanceEffect(TxnType type, TxnStatus status, long amount) {
        if (status == TxnStatus.REVERSED) return 0;
        return type.isMoneyIn() ? amount : -amount;
    }
}
