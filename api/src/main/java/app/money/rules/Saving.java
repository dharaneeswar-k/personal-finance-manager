package app.money.rules;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;

/** How much to put aside each month to have an amount ready by a date. */
public final class Saving {
    private Saving() {}

    /** This month counts, the month of the date does not, but there is always at least one. Rounded up to a whole rupee. */
    public static long perMonth(long missing, LocalDate today, LocalDate by) {
        if (missing <= 0) return 0;
        long months = Math.max(1, ChronoUnit.MONTHS.between(YearMonth.from(today), YearMonth.from(by)));
        long rupee = 100 * months;
        return (missing + rupee - 1) / rupee * 100;
    }
}
