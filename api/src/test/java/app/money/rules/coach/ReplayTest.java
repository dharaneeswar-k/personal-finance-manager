package app.money.rules.coach;

import static org.assertj.core.api.Assertions.assertThat;

import app.money.rules.coach.Replay.Fit;
import app.money.rules.coach.Replay.Flow;
import app.money.rules.coach.Replay.Past;
import java.util.List;
import java.util.SplittableRandom;
import java.util.function.IntToLongFunction;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** On made-up days only. How well it guesses him is measured in the app, on his own weeks. */
class ReplayTest {
    private static Past past(int days, IntToLongFunction spent) {
        return new Past(IntStream.range(0, days).mapToLong(spent).toArray(), null);
    }

    private static Past withChance(int days, long seed) {
        SplittableRandom r = new SplittableRandom(seed);
        return past(days, d -> r.nextInt(100, 500) * 100L);
    }

    @Test
    void theSameEveryDayHasNoRange() {
        Past p = past(70, d -> 300_00);
        Fit fit = Replay.fit(p);
        assertThat(spending(p, fit, 0, 10, null, 1)).isEqualTo(new Replay.Band(3_000_00, 3_000_00, 3_000_00));
        assertThat(spending(p, fit, 100_00, 10, null, 1).middle()).as("₹100 of today is spent already").isEqualTo(2_900_00);
        assertThat(spending(p, fit, 900_00, 10, null, 1).middle()).as("today is over, but tomorrow is a normal day").isEqualTo(2_700_00);
        assertThat(fit.offPercent()).isZero();
        assertThat(fit.right()).isEqualTo(fit.checks().size()).isPositive();
    }

    @Test
    void keepsHisWeekdays() {
        // 1,000 on one weekday, 100 on the others. The day 7 days ago is the same weekday as today.
        Past p = past(56, d -> d % 7 == 6 ? 1_000_00 : 100_00);
        var road = Replay.road(p, Replay.fit(p), 10_000_00, 0, List.of(), 8, null, 1);
        assertThat(road.days().stream().map(Replay.Band::middle)).containsExactly(9_000_00L, 8_900_00L, 8_800_00L, 8_700_00L, 8_600_00L, 8_500_00L, 8_400_00L, 7_400_00L);
    }

    @Test
    void saysWhichBillIsNotCovered() {
        Past p = past(56, d -> 100_00);
        var road = Replay.road(p, Replay.fit(p), 1_000_00, 0, List.of(new Flow(2, -300_00), new Flow(5, -400_00), new Flow(8, 5_000_00), new Flow(8, -4_000_00)), 10, null, 1);
        // Day 2: 1000 - 200 = 800, pays 300. Day 5: 500 - 300 = 200, 400 is too much. Day 8: the salary comes first, then the last one is paid.
        assertThat(road.covered()).containsExactly(100, 0, 100, 100);
        assertThat(road.safe()).isZero();
        assertThat(road.emptyDay()).isEqualTo(5);
    }

    @Test
    void theRangeHoldsWhatReallyHappens() {
        int inside = 0, all = 0;
        for (int seed = 0; seed < 200; seed++) {
            Past whole = withChance(84 + 28, seed), then = whole.before(4);
            var band = spending(then, Replay.fit(then), 0, 28, null, seed);
            long real = IntStream.range(0, 28).mapToLong(d -> whole.spent()[d]).sum();
            if (real >= band.low() && real <= band.high()) inside++;
            all++;
        }
        assertThat(100 * inside / all).as("about 8 of 10").isBetween(70, 95);
    }

    @Test
    void learnsThatHeSpendsMoreAfterTheSalary() {
        int[] since = IntStream.range(0, 168).map(d -> (300 - d) % 28).toArray();
        Past p = new Past(IntStream.range(0, 168).mapToLong(d -> since[d] < 7 ? 900_00 : 100_00).toArray(), since);
        Fit fit = Replay.fit(p);
        assertThat(fit.way().likeSalary()).isTrue();
        var afterSalary = spending(p, fit, 0, 7, d -> d, 1);
        var later = spending(p, fit, 0, 7, d -> 14 + d, 1);
        assertThat(afterSalary.middle()).isGreaterThan(2 * later.middle());
    }

    @Test
    void newHabitsCountMore() {
        Past p = past(112, d -> d < 28 ? 200_00 : 600_00);
        assertThat(spending(p, Replay.fit(p), 0, 7, null, 1).middle()).isEqualTo(1_400_00);
    }

    @Test
    void theSameDayGivesTheSameAnswer() {
        Past p = withChance(70, 5);
        assertThat(Replay.road(p, Replay.fit(p), 1_00, 0, List.of(), 20, null, 9).days()).isEqualTo(Replay.road(p, Replay.fit(p), 1_00, 0, List.of(), 20, null, 9).days());
    }

    @Test
    void withFewWeeksItSaysNothingAboutItself() {
        Fit fit = Replay.fit(withChance(35, 1));
        assertThat(fit.checks()).isEmpty();
        assertThat(fit.wider()).as("wider, because it is not checked").isEqualTo(1.5);
    }

    /** All that he spends in some days: what is missing at the end. */
    private static Replay.Band spending(Past p, Fit fit, long spentToday, int days, java.util.function.IntUnaryOperator sinceSalary, long seed) {
        var end = Replay.road(p, fit, 0, spentToday, List.of(), days, sinceSalary, seed).days().getLast();
        return new Replay.Band(-end.high(), -end.middle(), -end.low());
    }
}
