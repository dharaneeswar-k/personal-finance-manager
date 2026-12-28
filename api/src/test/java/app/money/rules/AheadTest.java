package app.money.rules;

import static org.assertj.core.api.Assertions.assertThat;

import app.money.rules.Ahead.Flow;
import app.money.rules.Ahead.Spending;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class AheadTest {
    private static LocalDate d(String day) {
        return LocalDate.parse(day);
    }

    @Test
    void eachMonthIsTodayPlusWhatComesLessWhatGoes() {
        var flows = List.of(new Flow(d("2027-02-01"), 30_000_00), new Flow(d("2027-02-10"), -8_000_00), new Flow(d("2027-02-11"), -500_00), new Flow(d("2028-01-10"), -1_000_00));
        var steps = Ahead.steps(d("2027-01-10"), 10_000_00, flows, new Spending(100_00, 1), day -> day.equals(d("2028-01-10")) ? 700_00 : 0);
        assertThat(steps).hasSize(12);
        assertThat(steps.getFirst().date()).isEqualTo("2027-02-10");
        assertThat(steps.getFirst().amount()).as("10,000 + 30,000 - 8,000 - 31 days of 100; the 11th is not here yet").isEqualTo(28_900_00);
        assertThat(steps.get(1).amount()).as("- 500, and 59 days of 100").isEqualTo(25_600_00);
        assertThat(steps.getLast().date()).isEqualTo("2028-01-10");
        assertThat(steps.getLast().amount()).as("40,000 - 9,500 - 365 x 100 + 700").isEqualTo(-5_300_00);
    }

    @Test
    void spendingIsRoundedOnlyOnce() {
        Spending s = new Spending(1_000_00, 84);
        assertThat(s.in(84)).isEqualTo(1_000_00);
        assertThat(s.in(365)).as("1,00,000 paise x 365 / 84 = 4,34,523.8").isEqualTo(4_345_24);
        assertThat(new Spending(400_00, 1).in(366)).isEqualTo(1_46_400_00);
    }

    @Test
    void onlyABuyLargerThanAMonthOfTheRestIsOneTime() {
        // 28 days, 300 rupees on each of 20 days: 6,000 a month.
        List<Long> usual = java.util.Collections.nCopies(20, 300_00L);
        assertThat(Ahead.oneTime(with(usual, 45_000_00), 28)).as("a phone").isEqualTo(1);
        assertThat(Ahead.oneTime(with(usual, 45_000_00, 15_000_00), 28)).as("a phone and a watch").isEqualTo(2);
        assertThat(Ahead.oneTime(with(usual, 5_000_00), 28)).as("less than a month of the rest").isZero();
        assertThat(Ahead.oneTime(with(usual, 5_000_00), 84)).as("the same buy, when 6,000 is three months of spending").isEqualTo(1);
        assertThat(Ahead.oneTime(List.of(1_500_00L, 10_00L), 28)).as("never a small one").isZero();
        assertThat(Ahead.oneTime(List.of(), 28)).isZero();
    }

    private static List<Long> with(List<Long> usual, long... more) {
        var all = new java.util.ArrayList<>(usual);
        for (long m : more) all.add(m);
        return all;
    }

    @Test
    void interestThatTheBankPaysOut() {
        assertThat(FdMath.paidOut(1_00_000_00, new BigDecimal("7.3"), 365)).isEqualTo(7_300_00);
        assertThat(FdMath.paidOut(1_00_000_00, new BigDecimal("7.3"), 10)).isEqualTo(200_00);
        assertThat(FdMath.paidOut(1_00_000_00, new BigDecimal("7.3"), 0)).isZero();
    }

    @Test
    void thePriceOnADay() {
        var prices = new TreeMap<>(java.util.Map.of(d("2027-01-05"), new BigDecimal("50"), d("2027-01-08"), new BigDecimal("60")));
        assertThat(Lots.priceOn(d("2027-01-07"), prices)).isEqualByComparingTo("50");
        assertThat(Lots.priceOn(d("2027-01-08"), prices)).isEqualByComparingTo("60");
        assertThat(Lots.priceOn(d("2026-12-01"), prices)).as("before the first one").isEqualByComparingTo("50");
        assertThat(Lots.priceOn(d("2027-01-07"), new TreeMap<>())).isNull();
        assertThat(Lots.priceOn(d("2027-01-07"), null)).isNull();
    }
}
