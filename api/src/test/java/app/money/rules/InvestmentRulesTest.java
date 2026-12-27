package app.money.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.money.rules.Lots.Lot;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class InvestmentRulesTest {
    private static BigDecimal n(String s) {
        return new BigDecimal(s);
    }

    @ParameterizedTest
    @CsvSource({"5000000, 7, 12, 5359295", "10000000, 6.5, 18, 11015478", "2500000, 7.25, 24, 2886349", "5000000, 0, 12, 5000000"})
    void maturityFromTheDocs(long amount, String rate, int months, long expected) {
        assertThat(FdMath.maturity(amount, n(rate), months)).isEqualTo(expected);
    }

    @Test
    void valueOnADay() {
        LocalDate start = LocalDate.parse("2026-06-27"), end = FdMath.maturityDate(start, 12);
        assertThat(FdMath.valueOn(start.plusDays(183), 5000000, n("7"), start, end, 5359295)).isEqualTo(5177023);
        assertThat(FdMath.valueOn(start.minusDays(3), 5000000, n("7"), start, end, 5359295)).isEqualTo(5000000);
        assertThat(FdMath.valueOn(end.minusDays(1), 5000000, n("7"), start, end, 5359295)).isBetween(5357000L, 5359294L);
        assertThat(FdMath.valueOn(end, 5000000, n("7"), start, end, 5359295)).isEqualTo(5359295);
        assertThat(FdMath.valueOn(end.plusDays(90), 5000000, n("7"), start, end, 5359295)).isEqualTo(5359295);
        assertThat(FdMath.valueOn(end.minusDays(1), 5000000, n("7"), start, end, 5340000)).as("never above the bank's own amount").isEqualTo(5340000);
    }

    @Test
    void neverAboveMaturityInALeapYear() {
        LocalDate start = LocalDate.parse("2027-06-30"), end = FdMath.maturityDate(start, 12); // 366 days
        long maturity = FdMath.maturity(5000000, n("7"), 12);
        assertThat(FdMath.valueOn(end.minusDays(1), 5000000, n("7"), start, end, maturity)).isLessThanOrEqualTo(maturity);
    }

    @Test
    void startedOnThe31st() {
        assertThat(FdMath.maturityDate(LocalDate.parse("2026-12-31"), 2)).isEqualTo("2027-02-28");
        assertThat(FdMath.maturityDate(LocalDate.parse("2027-08-31"), 6)).isEqualTo("2028-02-29");
    }

    @Test
    void theOldestBuysAreSoldFirst() {
        var lots = List.of(new Lot(1, n("10"), 100000), new Lot(2, n("5"), 60000));
        var sold = Lots.sell(lots, n("12"));
        assertThat(sold.cost()).isEqualTo(100000 + 24000);
        assertThat(sold.left().get(0).quantity()).isZero();
        assertThat(sold.left().get(1)).isEqualTo(new Lot(2, n("3"), 36000));
        assertThatThrownBy(() -> Lots.sell(lots, n("15.0001"))).isInstanceOf(IllegalArgumentException.class);
        assertThat(Lots.sell(List.of(new Lot(1, n("3"), 100)), n("3")).cost()).as("no paise is lost").isEqualTo(100);
    }

    @Test
    void aSplitKeepsTheCost() {
        var after = Lots.scale(List.of(new Lot(1, n("3"), 1000), new Lot(2, n("7"), 5000)), n("25"));
        assertThat(after.stream().map(Lot::quantity).reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("25");
        assertThat(after).extracting(Lot::cost).containsExactly(1000L, 5000L);
    }

    @Test
    void sharesAlwaysAddUpTo100() {
        assertThat(Lots.percents(new long[] {5177000, 2200000, 2815000, 2180000})).containsExactly(42, 18, 23, 17);
        assertThat(Lots.percents(new long[] {1, 1, 1, 0})).containsExactly(34, 33, 33, 0);
        assertThat(Lots.percents(new long[4])).containsExactly(0, 0, 0, 0);
    }
}
