package app.money.rules.coach;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import app.money.rules.coach.Challenge.State;
import app.money.rules.coach.Repeats.Every;
import app.money.rules.coach.Tips.Answers;
import app.money.rules.coach.Tips.Tip;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Hand-made days, so every answer can be checked on paper. */
class CoachRulesTest {
    private static final LocalDate TODAY = LocalDate.of(2027, 1, 13); // a Wednesday
    private static long nextId = 1;

    private static Paid paid(String shop, long category, LocalDate day, String at, long rupees) {
        return new Paid(nextId++, day, LocalTime.parse(at), shop, category, rupees * 100, true, false);
    }

    private static long[] days(int n, java.util.function.IntToLongFunction rupees) {
        return IntStream.range(0, n).mapToLong(d -> rupees.applyAsLong(d) * 100).toArray();
    }

    @Test
    void findsHisExpensiveWeekday() {
        // Day 3 is Saturday: yesterday was Tuesday.
        SplittableRandom r = new SplittableRandom(1);
        var found = Habits.weekday(TODAY, days(56, d -> (d % 7 == 3 ? 600 : 200) + r.nextInt(80))).orElseThrow();
        assertThat(found.day()).isEqualTo(DayOfWeek.SATURDAY);
        assertThat(found.amount()).isBetween(600_00L, 680_00L);
        assertThat(found.others()).isBetween(200_00L, 280_00L);
    }

    @Test
    void doesNotCallLuckAHabit() {
        int told = 0;
        for (int seed = 0; seed < 200; seed++) {
            SplittableRandom r = new SplittableRandom(seed);
            if (Habits.weekday(TODAY, days(56, d -> r.nextInt(0, 600))).isPresent()) told++;
        }
        assertThat(told).as("of 200 people without a habit").isLessThanOrEqualTo(16);
    }

    @Test
    void findsSpendingAfterTheSalary() {
        int[] since = IntStream.range(0, 84).map(d -> (100 - d) % 30).toArray();
        SplittableRandom r = new SplittableRandom(2);
        var found = Habits.afterSalary(days(84, d -> (since[d] < 7 ? 500 : 250) + r.nextInt(60)), since).orElseThrow();
        assertThat(found.amount()).isGreaterThan(found.others() * 3 / 2);
        assertThat(Habits.afterSalary(days(84, d -> 250), since)).isEmpty();
    }

    @Test
    void countsSmallAndNightPaymentsAndQuietDays() {
        List<Paid> tea = IntStream.range(0, 30).mapToObj(d -> paid("Tea", 1, TODAY.minusDays(d + 1), "09:00", 15)).toList();
        assertThat(Habits.small(tea, 30)).contains(new Habits.Small(30, 450_00, 450_00));
        assertThat(Habits.night(tea)).isEmpty();
        List<Paid> late = IntStream.range(0, 6).mapToObj(d -> paid("Swiggy", 1, TODAY.minusDays(d + 1), "23:30", 200)).toList();
        assertThat(Habits.night(late).orElseThrow().percent()).isEqualTo(100);
        assertThat(Habits.quiet(days(7, d -> d == 2 || d == 3 ? 0 : d < 1 ? 0 : 100))).isEqualTo(new Habits.Quiet(3, 7, 2, 1));
    }

    @Test
    void findsWhatComesBackAndWhatGotDearer() {
        List<Paid> list = new ArrayList<>();
        for (int m = 5; m >= 0; m--) list.add(paid("Netflix", 5, LocalDate.of(2027, 1, 8).minusMonths(m), "08:00", m >= 2 ? 149 : 199));
        for (int d = 1; d < 60; d += 2) list.add(paid("Swiggy", 1, TODAY.minusDays(d), "20:00", 150 + d));
        for (int m = 9; m >= 5; m--) list.add(paid("Old gym", 7, LocalDate.of(2027, 1, 8).minusMonths(m), "08:00", 500));
        var found = Repeats.find(list, TODAY);
        assertThat(found).as("Swiggy is often, but not regular. The gym has stopped.").hasSize(1);
        assertThat(found.getFirst()).extracting(Repeats.Found::shop, Repeats.Found::every, Repeats.Found::amount, Repeats.Found::before, Repeats.Found::next)
                .containsExactly("Netflix", Every.MONTH, 199_00L, 149_00L, LocalDate.of(2027, 2, 8));
    }

    @Test
    void asksAboutTheSamePaymentTwice() {
        var list = List.of(paid("Shop", 1, TODAY, "10:00", 250), paid("Shop", 1, TODAY, "10:04", 250), paid("Shop", 1, TODAY, "19:00", 250));
        assertThat(Repeats.twice(list)).hasSize(1);
    }

    @Test
    void explainsAChangeWithoutARest() {
        var before = IntStream.range(0, 4).mapToObj(i -> paid("Swiggy", 1, TODAY, "10:00", 100)).toList();
        var now = IntStream.range(0, 6).mapToObj(i -> paid("Swiggy", 1, TODAY, "10:00", 150)).toList();
        var c = Why.explain(before, now, Paid::category).getFirst();
        assertThat(c.total()).isEqualTo(500_00);
        assertThat(c.often()).as("2 more at the old 100").isEqualTo(200_00);
        assertThat(c.price()).as("6 times 50 dearer").isEqualTo(300_00);
    }

    @Test
    void comparesHimOnlyWithHisOwnWeeks() {
        var w = Better.of(new long[] {1000_00, 600_00, 1000_00, 600_00}).orElseThrow();
        assertThat(w).isEqualTo(new Better.Weeks(800_00, 600_00, 866_00, 4));
        assertThat(Better.of(new long[] {500_00, 500_00, 500_00, 500_00})).as("nothing to gain").isEmpty();
        assertThat(Better.of(new long[] {500_00, 100_00, 500_00})).as("too few weeks").isEmpty();
        assertThat(Better.of(new long[] {990_00, 0, 250_00, 0, 990_00, 0, 250_00, 0})).as("bought now and then: no usual week").isEmpty();
        assertThat(Better.of(new long[] {600_00, 500_00, 9000_00, 400_00, 600_00}).orElseThrow().usual()).as("one expensive week changes nothing").isEqualTo(600_00);
    }

    @Test
    void dangerFirstThenWhatHeUses() {
        record T(String name, Tip tip) {}
        var all = List.of(new T("food", new Tip("CUT", 1_300_00, 80, false)), new T("travel", new Tip("CUT", 400_00, 80, false)),
                new T("goal", new Tip("GOAL", 1_000_00, 80, false)), new T("rent", new Tip("SHORT", 50_00, 60, true)));
        assertThat(Tips.first(all, T::tip, Map.of(), 3)).extracting(T::name).containsExactly("rent", "food", "goal");
        assertThat(Tips.first(all, T::tip, Map.of("CUT", new Answers(0, 4), "GOAL", new Answers(2, 0)), 3)).extracting(T::name).containsExactly("rent", "goal", "food");
        assertThat(Tips.first(all, T::tip, Map.of("SHORT", new Answers(0, 50)), 1)).as("hiding never hides danger").extracting(T::name).containsExactly("rent");
    }

    @Test
    void aChallengeHeCanWin() {
        long[] weeks = {800_00, 1200_00, 700_00, 900_00, 1000_00, 1100_00};
        assertThat(Challenge.target(new long[] {990_00, 0, 250_00, 0, 990_00, 0, 250_00, 0}, 0)).as("never more than his usual week").isLessThan(125_00);
        assertThat(Challenge.target(new long[] {0, 0, 0, 500_00}, 0)).as("no goal").isZero();
        assertThat(Challenge.target(weeks, 0)).as("the middle of 700 to 1200 is 950, 90% of it is 855").isEqualTo(850_00);
        assertThat(Challenge.target(weeks, 3)).as("harder after three wins, but not below his good weeks").isEqualTo(800_00);
        assertThat(Challenge.spendLess(900_00, 901_00, false)).isEqualTo(State.LOST);
        assertThat(Challenge.spendLess(900_00, 900_00, true)).isEqualTo(State.WON);
        assertThat(Challenge.quietDays(2, 1, 1)).isEqualTo(State.RUNNING);
        assertThat(Challenge.quietDays(2, 1, 0)).isEqualTo(State.LOST);
    }

    @Test
    void readsThePastOfAFund() {
        double[] steady = IntStream.rangeClosed(0, 60).mapToDouble(m -> 100 * Math.pow(1.1, m / 12.0)).toArray();
        assertThat(FundPast.growth(steady)).containsExactly(new FundPast.Years(1, 100), new FundPast.Years(3, 100), new FundPast.Years(5, 100));
        assertThat(FundPast.rolling(steady)).isEqualTo(new FundPast.Rolling(100, 100, 100, 49, 0));
        var r = FundPast.monthly(steady, 2_000_00, 60, 1);
        double step = Math.pow(1.1, 1 / 12.0);
        assertThat((double) r.middle()).isCloseTo(2_000_00 * step * (Math.pow(step, 60) - 1) / (step - 1), within(5.0));
        assertThat(r.low()).isEqualTo(r.high());
        assertThat(FundPast.rolling(new double[20])).isNull();
    }
}
