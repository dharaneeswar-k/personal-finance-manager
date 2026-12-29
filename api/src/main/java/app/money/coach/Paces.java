package app.money.coach;

import app.money.plan.GoalService.GoalView;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** How fast he saves for a goal. */
final class Paces {
    private static final int A_MONTH = 30, LONG = 120, TOO_LONG = 365 * 50;

    private Paces() {}

    /** days: how many days it is counted from. on: when he has it all at this speed, null when it does not move. */
    record Pace(long perMonthPaise, int days, LocalDate on) {}

    /** What went in during the last four months, or since the first time when that is shorter. */
    static Pace of(GoalView g, LocalDate today) {
        if (g.entries().isEmpty()) return new Pace(0, 0, null);
        LocalDate from = today.minusDays(LONG), first = g.entries().getLast().date();
        int days = (int) Math.min(LONG, ChronoUnit.DAYS.between(first, today) + 1);
        long in = g.entries().stream().filter(e -> !e.date().isBefore(from)).mapToLong(e -> e.amountPaise()).sum(), month = in * A_MONTH / Math.max(A_MONTH, days), rest = g.targetPaise() - g.savedPaise();
        if (rest <= 0) return new Pace(month, days, today);
        if (month <= 0) return new Pace(Math.max(0, month), days, null);
        long need = Math.ceilDiv(rest * A_MONTH, month);
        return new Pace(month, days, need > TOO_LONG ? null : today.plusDays(need));
    }
}
