package app.money.rules;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToLongFunction;
import java.util.stream.IntStream;

/** What he will have if he goes on like this. A sum with its parts, never a promise. */
public final class Ahead {
    public static final int MONTHS = 12;
    private static final int A_MONTH = 28;
    private static final long NEVER_BIG = 2_000_00;

    private Ahead() {}

    /** Money that comes (plus) or goes (minus) on one day. */
    public record Flow(LocalDate date, long amount) {}
    public record Step(LocalDate date, long amount) {}

    /** What he spent in some days, as a rate. Kept as a total, so nothing is rounded before the end. */
    public record Spending(long total, int days) {
        public long in(long manyDays) {
            return Math.floorDiv(total * manyDays * 2 + days, 2L * days);
        }
    }

    /** One step for each month from now. interest: what his deposits have earned from today up to a day. */
    public static List<Step> steps(LocalDate today, long now, List<Flow> flows, Spending spending, ToLongFunction<LocalDate> interest) {
        return IntStream.rangeClosed(1, MONTHS).mapToObj(today::plusMonths).map(day -> new Step(day,
                now + flows.stream().filter(f -> !f.date().isAfter(day)).mapToLong(Flow::amount).sum()
                        - spending.in(ChronoUnit.DAYS.between(today, day)) + interest.applyAsLong(day))).toList();
    }

    /**
     * How many of the largest payments are one-time buys, such as a phone. Each is more than a month of everything smaller,
     * so counting it again every month would make the year look far worse than it is.
     */
    public static int oneTime(List<Long> payments, int days) {
        List<Long> sorted = payments.stream().sorted(Comparator.reverseOrder()).toList();
        long rest = sorted.stream().mapToLong(Long::longValue).sum();
        int count = 0;
        for (long p : sorted) {
            rest -= p;
            if (p < NEVER_BIG || p * days <= rest * A_MONTH) break;
            count++;
        }
        return count;
    }
}
