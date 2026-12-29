package app.money.rules.coach;

import java.util.Arrays;

/** A small game for one week. The goal comes from his own weeks, and gets harder or easier with how the last ones went. */
public final class Challenge {
    private Challenge() {}

    public enum State { RUNNING, WON, LOST }

    /**
     * A limit for a week that he can reach: between his usual week and his best weeks. wins: how many of the last three he won.
     * Easy: only a little below usual. Hard: like the best quarter of his weeks. In steps of ₹10.
     */
    public static long target(long[] weeks, int wins) {
        long[] sorted = Arrays.stream(weeks).filter(w -> w > 0).sorted().toArray();
        if (sorted.length == 0) return 0;
        long usual = sorted[sorted.length / 2], best = sorted[sorted.length / 4];
        long step = switch (Math.clamp(wins, 0, 3)) {
            case 0 -> 90;
            case 1 -> 85;
            case 2 -> 80;
            default -> 75;
        };
        return Math.max(10_00, Math.max(Math.min(best, usual * 95 / 100), usual * step / 100) / 1000 * 1000);
    }

    /** over: the week has ended. A limit is lost as soon as it is passed. */
    public static State spendLess(long limit, long spent, boolean over) {
        return spent > limit ? State.LOST : over ? State.WON : State.RUNNING;
    }

    /** Days without spending. left: days that can still become one, today with nothing spent too. */
    public static State quietDays(int wanted, int done, int left) {
        return done >= wanted ? State.WON : done + left < wanted ? State.LOST : State.RUNNING;
    }
}
