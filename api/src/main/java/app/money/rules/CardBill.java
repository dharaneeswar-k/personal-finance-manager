package app.money.rules;

import java.time.LocalDate;
import java.time.YearMonth;

/** One credit card bill: the day the bank makes it, and the last day to pay it. */
public record CardBill(LocalDate statement, LocalDate due) {

    /** The newest finished bill. Today's shopping can still go on a bill made today, so that one counts from tomorrow. */
    public static CardBill last(LocalDate today, int statementDay, int dueDay) {
        YearMonth month = YearMonth.from(today);
        return Repeat.onDay(month, statementDay).isBefore(today) ? in(month, statementDay, dueDay) : in(month.minusMonths(1), statementDay, dueDay);
    }

    public CardBill next(int statementDay, int dueDay) {
        return in(YearMonth.from(statement).plusMonths(1), statementDay, dueDay);
    }

    /** The due day is the first one after the bill: the 5th for a bill of the 15th is in the next month. */
    private static CardBill in(YearMonth month, int statementDay, int dueDay) {
        LocalDate statement = Repeat.onDay(month, statementDay), due = Repeat.onDay(month, dueDay);
        return new CardBill(statement, due.isAfter(statement) ? due : Repeat.onDay(month.plusMonths(1), dueDay));
    }

    /** What is still open on a bill. All money that came to the card since then pays the bill first, and it is never more than he owes. */
    public static long open(long onBill, long cameSince, long owed) {
        return Math.max(0, Math.min(onBill - cameSince, owed));
    }
}
