package app.money.rules;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/** A salary, split into what must be paid, what he puts aside, and what is left for each day. */
public final class SalarySplit {
    private static final long RUPEE = 100;

    private SalarySplit() {}

    /** aDay is in whole rupees, down, so the days never cost more than there is. extra: the few rupees that this leaves over. short: how much the parts are more than the salary. */
    public record Daily(long pool, int days, long aDay, long extra, long tooMuch) {}

    public static Daily daily(long salary, long parts, LocalDate from, LocalDate until) {
        int days = days(from, until);
        long rest = salary - parts, pool = Math.max(0, rest), aDay = wholeRupees(pool / days);
        return new Daily(pool, days, aDay, pool - aDay * days, Math.max(0, -rest));
    }

    /** Both days count. */
    public static int days(LocalDate from, LocalDate until) {
        return (int) ChronoUnit.DAYS.between(from, until) + 1;
    }

    public static long percent(long salary, int percent) {
        return wholeRupees(salary * percent / 100);
    }

    /**
     * Makes the parts smaller so they fit into an amount, each by the same share, in whole rupees.
     * The rupees that rounding leaves over go to the first parts, so nothing is lost.
     */
    public static List<Long> fit(List<Long> parts, long room) {
        long all = parts.stream().mapToLong(Long::longValue).sum(), there = wholeRupees(Math.max(0, room));
        if (all <= there) return parts;
        List<Long> out = new ArrayList<>(parts.stream().map(p -> wholeRupees(p * (there / RUPEE) / all * RUPEE)).toList());
        long over = there - out.stream().mapToLong(Long::longValue).sum();
        for (int i = 0; i < out.size() && over >= RUPEE; i++) {
            if (out.get(i) + RUPEE > parts.get(i)) continue;
            out.set(i, out.get(i) + RUPEE);
            over -= RUPEE;
        }
        return out;
    }

    /** The limit of each day when the unused part of a day stays for the next days: what is left by then, shared by the days left. */
    public static NavigableMap<LocalDate, Long> sharedLimits(LocalDate from, LocalDate until, LocalDate last, long amount, Map<LocalDate, Long> spent) {
        NavigableMap<LocalDate, Long> out = new TreeMap<>();
        long left = amount;
        for (LocalDate day = from; !day.isAfter(last) && !day.isAfter(until); day = day.plusDays(1)) {
            out.put(day, wholeRupees(Math.max(0, left) / days(day, until)));
            left -= spent.getOrDefault(day, 0L);
        }
        return out;
    }

    private static long wholeRupees(long paise) {
        return paise / RUPEE * RUPEE;
    }
}
