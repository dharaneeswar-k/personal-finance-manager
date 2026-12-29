package app.money.rules.coach;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;

/** What a fund really did, from its price at the end of each month. The past does not say what comes next, so it is only shown as a range. */
public final class FundPast {
    public static final int YEAR = 12;
    private static final int RUNS = 2000, BLOCK = 6;

    private FundPast() {}

    /** Percent, one digit after the point: 11.2 is 112. */
    public record Years(int years, int perYear) {}
    /** Every 12 months in a row, starting in each month: the worst, the middle and the best. */
    public record Rolling(int worst, int middle, int best, int howMany, int below) {}
    public record Range(long low, long middle, long high) {}

    /** price: the end of each month, the oldest first, without a gap. Growth over 1, 3, 5 and 10 years, as far as they are known. */
    public static List<Years> growth(double[] price) {
        List<Years> out = new ArrayList<>();
        for (int years : new int[] {1, 3, 5, 10}) {
            int from = price.length - 1 - years * YEAR;
            if (from >= 0) out.add(new Years(years, tenths(Math.pow(price[price.length - 1] / price[from], 1.0 / years) - 1)));
        }
        return out;
    }

    /** Null with less than two years. */
    public static Rolling rolling(double[] price) {
        if (price.length <= 2 * YEAR) return null;
        int[] all = new int[price.length - YEAR];
        for (int i = 0; i < all.length; i++) all[i] = tenths(price[i + YEAR] / price[i] - 1);
        Arrays.sort(all);
        return new Rolling(all[0], all[all.length / 2], all[all.length - 1], all.length, (int) Arrays.stream(all).filter(g -> g < 0).count());
    }

    /** What the same amount every month became, when half-years of the real past come again in another order. */
    public static Range monthly(double[] price, long amount, int months, long seed) {
        double[] step = new double[price.length - 1];
        for (int i = 0; i < step.length; i++) step[i] = price[i + 1] / price[i];
        int block = Math.min(BLOCK, step.length);
        SplittableRandom chance = new SplittableRandom(seed);
        long[] ends = new long[RUNS];
        for (int run = 0; run < RUNS; run++) {
            double worth = 0;
            int at = 0;
            for (int m = 0; m < months; m++) {
                if (m % block == 0) at = chance.nextInt(step.length - block + 1);
                worth = (worth + amount) * step[at + m % block];
            }
            ends[run] = Math.round(worth);
        }
        Arrays.sort(ends);
        return new Range(ends[RUNS / 10], ends[RUNS / 2], ends[RUNS * 9 / 10]);
    }

    private static int tenths(double part) {
        return (int) Math.round(part * 1000);
    }
}
