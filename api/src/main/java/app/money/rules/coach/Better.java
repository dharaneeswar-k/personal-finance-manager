package app.money.rules.coach;

import java.util.Arrays;
import java.util.Optional;

/** What he could keep if all his weeks were like his own cheaper weeks. He is only compared with himself. */
public final class Better {
    public static final int WEEKS = 8;
    private static final int LEAST = 4;
    private static final long WORTH_IT = 100_00;

    private Better() {}

    /** usual, better: for one week. perMonth: the difference for a month, in whole rupees, down. */
    public record Weeks(long usual, long better, long perMonth, int of) {}

    /** weeks: what he spent in each whole week, the last one first. Weeks before his first entry are not in it. */
    public static Optional<Weeks> of(long[] weeks) {
        if (weeks.length < LEAST || Arrays.stream(weeks).filter(w -> w > 0).count() < LEAST) return Optional.empty();
        long[] sorted = weeks.clone();
        Arrays.sort(sorted);
        int half = sorted.length / 2;
        long usual = Arrays.stream(sorted).sum() / sorted.length, better = Arrays.stream(sorted, 0, half).sum() / half;
        long month = (usual - better) * 52 / 12 / 100 * 100;
        return month >= WORTH_IT ? Optional.of(new Weeks(usual, better, month, sorted.length)) : Optional.empty();
    }
}
