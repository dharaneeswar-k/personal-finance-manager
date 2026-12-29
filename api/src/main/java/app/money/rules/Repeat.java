package app.money.rules;

import java.time.LocalDate;
import java.time.YearMonth;

/** How often a bill comes back. */
public enum Repeat {
    ONCE, WEEKLY, MONTHLY, QUARTERLY, YEARLY;

    public int timesAYear() {
        return switch (this) {
            case ONCE -> 0;
            case WEEKLY -> 52;
            case MONTHLY -> 12;
            case QUARTERLY -> 4;
            case YEARLY -> 1;
        };
    }

    /** dueDay is the day he chose. A short month uses its last day, and the next month goes back to dueDay. */
    public LocalDate after(LocalDate due, int dueDay) {
        return switch (this) {
            case ONCE -> due;
            case WEEKLY -> due.plusWeeks(1);
            case MONTHLY -> onDay(YearMonth.from(due).plusMonths(1), dueDay);
            case QUARTERLY -> onDay(YearMonth.from(due).plusMonths(3), dueDay);
            case YEARLY -> onDay(YearMonth.from(due).plusYears(1), dueDay);
        };
    }

    public static LocalDate onDay(YearMonth month, int day) {
        return month.atDay(Math.min(day, month.lengthOfMonth()));
    }
}
