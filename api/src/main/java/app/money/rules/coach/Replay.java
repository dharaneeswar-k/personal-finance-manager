package app.money.rules.coach;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;
import java.util.function.IntUnaryOperator;
import java.util.stream.IntStream;

/**
 * How his next days can go. It plays his own past weeks again, a few thousand times, each time in another order.
 * Whole weeks keep his weekdays together. Before it is used it guesses his past weeks and is checked with what really happened:
 * that picks the way of guessing that fits him best, and says how wide the range has to be. The same day always gives the same answer.
 */
public final class Replay {
    public static final int WEEK = 7, LEAST_WEEKS = 4, LOW = 10, HIGH = 90;
    private static final int RUNS = 2000, CHECK_RUNS = 400, MOST_CHECKS = 12, MONTH = 30;
    private static final int[] CHECK_WEEKS = {1, 2, 4};

    private Replay() {}

    /** spent: each day, yesterday first. sinceSalary: how many days after a salary each of them was, or null when that is not known. */
    public record Past(long[] spent, int[] sinceSalary) {
        public int weeks() {
            return spent.length / WEEK;
        }

        Past before(int weeksAgo) {
            int from = weeksAgo * WEEK;
            return new Past(Arrays.copyOfRange(spent, from, spent.length), sinceSalary == null ? null : Arrays.copyOfRange(sinceSalary, from, sinceSalary.length));
        }
    }

    /** halfLife: after so many weeks a week counts half as much. likeSalary: weeks at the same distance from a salary count more. */
    public record Way(int halfLife, boolean likeSalary) {}
    static final Way USUAL = new Way(4, false);
    private static final List<Way> WAYS = List.of(USUAL, new Way(2, false), new Way(8, false), new Way(100, false), new Way(4, true), new Way(8, true), new Way(100, true));

    /** What it would have said some weeks ago for the next weeks, and what he really spent. */
    public record Check(int weeksAgo, int weeks, long low, long middle, long high, long real, boolean right) {}

    /** wider: how much the range is stretched. offPercent: how far the middle was from the truth, in half of the checks. */
    public record Fit(Way way, double wider, List<Check> checks, int right, int offPercent) {}

    /** Money that comes (plus) or goes (minus) for sure. day 0 is today. */
    public record Flow(int day, long amount) {}
    public record Band(long low, long middle, long high) {}

    /**
     * days: what he has at the end of each day. covered: for each flow, in how many of 100 runs there was enough for it.
     * safe: in how many of 100 runs he never went below zero. emptyDay: the usual day when it is gone, in the runs where that happens.
     */
    public record Road(List<Band> days, int[] covered, int safe, Integer emptyDay) {}

    public static Fit fit(Past past) {
        int most = Math.min(MOST_CHECKS, past.weeks() - LEAST_WEEKS);
        if (most < 2) return new Fit(USUAL, 1.5, List.of(), 0, 0);
        Way best = USUAL;
        double bestLoss = Double.MAX_VALUE;
        for (Way way : WAYS) {
            if (way.likeSalary() && past.sinceSalary() == null) continue;
            double loss = checks(past, way, most).stream().mapToDouble(Replay::loss).average().orElseThrow();
            if (way.equals(USUAL) || loss < bestLoss * 0.97) { // a small gain can be luck
                best = way;
                bestLoss = loss;
            }
        }
        List<Check> checks = checks(past, best, most);
        double[] far = checks.stream().mapToDouble(Replay::far).toArray();
        List<Check> out = new ArrayList<>();
        for (int i = 0; i < far.length; i++) {
            int me = i;
            Check c = checks.get(i);
            // Judged with the width that the other checks ask for, so a check never helps itself.
            double wide = width(IntStream.range(0, far.length).filter(j -> j != me).mapToDouble(j -> far[j]).toArray());
            out.add(new Check(c.weeksAgo(), c.weeks(), stretch(c.low(), c.middle(), wide), c.middle(), stretch(c.high(), c.middle(), wide), c.real(), far[i] <= wide));
        }
        int[] off = checks.stream().mapToInt(c -> (int) Math.round(100.0 * Math.abs(c.real() - c.middle()) / Math.max(1, c.real()))).sorted().toArray();
        return new Fit(best, width(far), out, (int) out.stream().filter(Check::right).count(), off[off.length / 2]);
    }

    private static List<Check> checks(Past past, Way way, int most) {
        List<Check> out = new ArrayList<>();
        for (int ago = 1; ago <= most; ago++) {
            Past then = past.before(ago);
            int start = ago * WEEK, days = Math.min(4, ago) * WEEK;
            long[][] runs = total(then, way, days, salaryThen(past, start), CHECK_RUNS, start);
            for (int weeks : CHECK_WEEKS) {
                if (weeks > ago) break;
                long[] sums = column(runs, weeks * WEEK - 1);
                long real = 0;
                for (int d = start - weeks * WEEK; d < start; d++) real += past.spent()[d];
                out.add(new Check(ago, weeks, at(sums, LOW), at(sums, 50), at(sums, HIGH), real, false));
            }
        }
        return out;
    }

    /** The distance from a salary that each day had, seen from some days ago. Known then: his salary comes on a fixed day. */
    private static IntUnaryOperator salaryThen(Past past, int start) {
        return past.sinceSalary() == null ? null : day -> past.sinceSalary()[start - 1 - day];
    }

    /** How bad a range is: a miss costs, and so does a range that is too wide. */
    private static double loss(Check c) {
        double off = 0.2 * (c.high() - c.low()) + Math.abs(c.real() - c.middle());
        if (c.real() < c.low()) off += 2.0 * (c.low() - c.real());
        if (c.real() > c.high()) off += 2.0 * (c.real() - c.high());
        return off / c.weeks();
    }

    /** 1: exactly on the edge of the range. */
    private static double far(Check c) {
        long side = c.real() > c.middle() ? c.high() - c.middle() : c.middle() - c.low();
        return Math.abs(c.real() - c.middle()) / (double) Math.max(1, side);
    }

    /** So wide that 8 of 10 checks are inside. */
    private static double width(double[] far) {
        if (far.length < 5) return 1.5;
        double[] sorted = far.clone();
        Arrays.sort(sorted);
        int at = (int) Math.ceil((sorted.length + 1) * 0.8) - 1;
        return Math.clamp(sorted[Math.min(at, sorted.length - 1)], 0.6, 3);
    }

    private static long stretch(long value, long middle, double wider) {
        return Math.max(0, middle + Math.round((value - middle) * wider));
    }

    /** now: what he has. spentToday is gone from it already. The flows of one day are paid in this order, money that comes first. */
    public static Road road(Past past, Fit fit, long now, long spentToday, List<Flow> flows, int days, IntUnaryOperator sinceSalary, long seed) {
        int runs = runs(days);
        long[][] spent = spending(past, fit, spentToday, days, sinceSalary, runs, seed);
        List<Integer> order = IntStream.range(0, flows.size()).boxed().sorted(Comparator.comparing((Integer i) -> flows.get(i).day()).thenComparing(i -> flows.get(i).amount() < 0)).toList();
        int[] enough = new int[flows.size()];
        long[][] ends = new long[runs][days];
        List<Integer> empty = new ArrayList<>();
        for (int run = 0; run < runs; run++) {
            long sure = now;
            int next = 0;
            boolean below = false;
            for (int day = 0; day < days; day++) {
                long before = day == 0 ? 0 : spent[run][day - 1];
                for (; next < order.size() && flows.get(order.get(next)).day() <= day; next++) {
                    int i = order.get(next);
                    sure += flows.get(i).amount();
                    if (sure - before >= 0) enough[i]++;
                }
                ends[run][day] = sure - spent[run][day];
                if (!below && ends[run][day] < 0) {
                    below = true;
                    empty.add(day);
                }
            }
        }
        List<Band> bands = IntStream.range(0, days).mapToObj(d -> band(column(ends, d))).toList();
        empty.sort(null);
        return new Road(bands, Arrays.stream(enough).map(n -> n * 100 / runs).toArray(), 100 - (int) Math.ceil(empty.size() * 100.0 / runs), empty.isEmpty() ? null : empty.get(empty.size() / 2));
    }

    /** Far ahead, fewer runs are enough: many weeks together change little. */
    private static int runs(int days) {
        return days > 120 ? RUNS / 4 : RUNS;
    }

    /** The most he can spend on each day, the same every day, without ever going below zero before the last one. Minus: some day is short whatever he does. */
    public static long safeADay(long now, long spentToday, List<Flow> flows, int days) {
        long safe = Long.MAX_VALUE;
        for (int day = 0; day < days; day++) {
            int until = day;
            long sure = now + spentToday + flows.stream().filter(f -> f.day() <= until).mapToLong(Flow::amount).sum();
            safe = Math.min(safe, Math.floorDiv(sure, (day + 1L) * 100) * 100);
        }
        return safe;
    }

    /** Runs by days: spent from now up to the end of each day, with the range as wide as the checks ask for. */
    private static long[][] spending(Past past, Fit fit, long spentToday, int days, IntUnaryOperator sinceSalary, int runs, long seed) {
        long[][] out = total(past, fit.way(), days, sinceSalary, runs, seed);
        for (long[] run : out) {
            long today = Math.min(run[0], spentToday);
            for (int d = 0; d < days; d++) run[d] -= today;
        }
        for (int d = 0; d < days; d++) {
            long middle = at(column(out, d), 50);
            for (long[] run : out) run[d] = Math.max(d == 0 ? 0 : run[d - 1], stretch(run[d], middle, fit.wider()));
        }
        return out;
    }

    private static long[][] total(Past past, Way way, int days, IntUnaryOperator sinceSalary, int runs, long seed) {
        SplittableRandom chance = new SplittableRandom(seed);
        int weeks = past.weeks(), ahead = (days + WEEK - 1) / WEEK;
        double[][] weight = new double[ahead][weeks];
        for (int w = 0; w < ahead; w++) for (int k = 0; k < weeks; k++) weight[w][k] = weight(past, way, k, sinceSalary == null ? -1 : sinceSalary.applyAsInt(w * WEEK));
        long[][] out = new long[runs][days];
        double[] luck = new double[weeks], now = new double[weeks];
        for (long[] run : out) {
            // Each run believes a little more in some of the weeks. Without this, a long time ahead would look far too sure.
            for (int k = 0; k < weeks; k++) luck[k] = -Math.log(1 - chance.nextDouble());
            long sum = 0;
            for (int w = 0; w < ahead; w++) {
                double all = 0;
                for (int k = 0; k < weeks; k++) all += now[k] = weight[w][k] * luck[k];
                double stop = chance.nextDouble() * all;
                int week = 0;
                while (week < weeks - 1 && (stop -= now[week]) > 0) week++;
                for (int d = 0; d < WEEK && w * WEEK + d < days; d++) run[w * WEEK + d] = sum += Math.max(0, past.spent()[(week + 1) * WEEK - d - 1]);
            }
        }
        return out;
    }

    private static double weight(Past past, Way way, int week, int sinceSalary) {
        double weight = Math.pow(0.5, week / (double) way.halfLife());
        if (!way.likeSalary() || sinceSalary < 0) return weight;
        int apart = Math.abs(past.sinceSalary()[(week + 1) * WEEK - 1] - sinceSalary) % MONTH;
        return weight * Math.exp(-Math.min(apart, MONTH - apart) / (double) WEEK);
    }

    private static Band band(long[] sorted) {
        return new Band(at(sorted, LOW), at(sorted, 50), at(sorted, HIGH));
    }

    private static long[] column(long[][] runs, int day) {
        return Arrays.stream(runs).mapToLong(r -> r[day]).sorted().toArray();
    }

    private static long at(long[] sorted, int percent) {
        return sorted[(int) Math.min(sorted.length - 1L, (long) sorted.length * percent / 100)];
    }
}
