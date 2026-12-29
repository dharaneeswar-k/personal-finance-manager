package app.money.rules.coach;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.function.IntPredicate;
import java.util.function.IntToDoubleFunction;
import java.util.stream.IntStream;

/**
 * What he does again and again. A habit is only told when it is large, and when mixing up his days a thousand times almost never
 * gives one as large. So a lucky week is not called a habit.
 */
public final class Habits {
    private static final int MIXES = 1000, WEEK = 7;
    private static final double LARGER = 1.25, LUCK = 0.05;
    private static final long SMALL = 100_00;
    private static final LocalTime NIGHT = LocalTime.of(22, 0), MORNING = LocalTime.of(5, 0);

    private Habits() {}

    /** On average for one such day, and for one of the other days. */
    public record Weekday(DayOfWeek day, long amount, long others) {}
    public record AfterSalary(long amount, long others) {}
    public record Small(int count, long total, long perMonth) {}
    public record Night(int count, long total, int percent) {}
    /** now: days in a row till yesterday. */
    public record Quiet(int days, int of, int longest, int now) {}

    /** spent: each day, yesterday first. */
    public static Optional<Weekday> weekday(LocalDate today, long[] spent) {
        if (spent.length < 4 * WEEK) return Optional.empty();
        double[] days = calm(spent);
        int best = IntStream.range(0, WEEK).boxed().max((a, b) -> Double.compare(more(days, d -> d % WEEK == a), more(days, d -> d % WEEK == b))).orElseThrow();
        IntPredicate his = d -> d % WEEK == best;
        // The mixed days may take their own best weekday too. Otherwise the best of seven would win too easily.
        if (!real(days, his, mixed -> IntStream.range(0, WEEK).mapToDouble(w -> more(mixed, d -> d % WEEK == w)).max().orElseThrow())) return Optional.empty();
        return Optional.of(new Weekday(today.minusDays(best + 1L).getDayOfWeek(), mean(spent, his), mean(spent, his.negate())));
    }

    /** The first 7 days after a salary against all other days. since: how many days after a salary each day was. */
    public static Optional<AfterSalary> afterSalary(long[] spent, int[] since) {
        if (since == null || spent.length < 8 * WEEK) return Optional.empty();
        IntPredicate first = d -> since[d] >= 0 && since[d] < WEEK;
        if (IntStream.range(0, spent.length).filter(first).count() < 2 * WEEK) return Optional.empty();
        double[] days = calm(spent);
        if (!real(days, first, mixed -> more(mixed, first))) return Optional.empty();
        return Optional.of(new AfterSalary(mean(spent, first), mean(spent, first.negate())));
    }

    /** Payments of ₹100 or less. One is nothing, all together are something. */
    public static Optional<Small> small(List<Paid> paid, int days) {
        var small = paid.stream().filter(p -> p.amount() > 0 && p.amount() <= SMALL && !p.bill()).toList();
        long total = small.stream().mapToLong(Paid::amount).sum(), month = total * 30 / Math.max(1, days);
        return small.size() * 30 >= 10 * days && month >= 300_00 ? Optional.of(new Small(small.size(), total, month)) : Optional.empty();
    }

    /** From 10 at night to 5 in the morning. */
    public static Optional<Night> night(List<Paid> paid) {
        var his = paid.stream().filter(p -> p.daily() && !p.bill() && p.amount() > 0).toList();
        var late = his.stream().filter(p -> !p.at().isBefore(NIGHT) || p.at().isBefore(MORNING)).toList();
        long all = his.stream().mapToLong(Paid::amount).sum(), total = late.stream().mapToLong(Paid::amount).sum();
        return late.size() >= 5 && total * 100 >= all * 15 ? Optional.of(new Night(late.size(), total, (int) (total * 100 / all))) : Optional.empty();
    }

    /** Days without daily spending. */
    public static Quiet quiet(long[] spent) {
        int days = 0, longest = 0, row = 0, now = 0;
        boolean fromNow = true;
        for (long s : spent) {
            if (s <= 0) {
                days++;
                longest = Math.max(longest, ++row);
                if (fromNow) now++;
            } else {
                row = 0;
                fromNow = false;
            }
        }
        return new Quiet(days, spent.length, longest, now);
    }

    private static boolean real(double[] days, IntPredicate group, java.util.function.ToDoubleFunction<double[]> best) {
        double in = mean(days, group), out = mean(days, group.negate()), seen = in - out;
        if (in < out * LARGER || seen <= 0) return false;
        SplittableRandom chance = new SplittableRandom(days.length);
        double[] mixed = days.clone();
        int asLarge = 0;
        for (int m = 0; m < MIXES; m++) {
            for (int i = mixed.length - 1; i > 0; i--) {
                int j = chance.nextInt(i + 1);
                double keep = mixed[i];
                mixed[i] = mixed[j];
                mixed[j] = keep;
            }
            if (best.applyAsDouble(mixed) >= seen) asLarge++;
        }
        return (asLarge + 1.0) / (MIXES + 1) < LUCK;
    }

    /** One very large day must not make a habit, so days above the top 5% count as much as that day. */
    private static double[] calm(long[] spent) {
        long[] sorted = spent.clone();
        Arrays.sort(sorted);
        long most = sorted[(int) ((sorted.length - 1) * 0.95)];
        return Arrays.stream(spent).mapToDouble(s -> Math.min(s, most)).toArray();
    }

    private static double more(double[] days, IntPredicate group) {
        return mean(days, group) - mean(days, group.negate());
    }

    private static double mean(double[] days, IntPredicate group) {
        return mean(days.length, group, d -> days[d]);
    }

    private static long mean(long[] days, IntPredicate group) {
        return Math.round(mean(days.length, group, d -> days[d]));
    }

    private static double mean(int days, IntPredicate group, IntToDoubleFunction value) {
        return IntStream.range(0, days).filter(group).mapToDouble(value).average().orElse(0);
    }
}
