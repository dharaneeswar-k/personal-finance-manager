package app.money.rules;

import java.time.LocalDate;
import java.util.List;

/**
 * One transaction, with only what the money rules need.
 * The purchase fields are set only for a refund linked to its purchase.
 */
public record Movement(TxnType type, TxnStatus status, long amount, LocalDate date, Long categoryId,
                       LocalDate purchaseDate, Long purchaseCategoryId, List<Part> parts) {

    /** One part of a split transaction. */
    public record Part(long categoryId, long amount) {}

    public static Movement of(TxnType type, long amount, LocalDate date, Long categoryId) {
        return new Movement(type, TxnStatus.OK, amount, date, categoryId, null, null, List.of());
    }
}
