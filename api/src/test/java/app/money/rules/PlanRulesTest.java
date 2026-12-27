package app.money.rules;

import static org.assertj.core.api.Assertions.assertThat;

import app.money.common.Money;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class PlanRulesTest {
    private static LocalDate d(String day) {
        return LocalDate.parse(day);
    }

    @Test
    void aBillOnThe31stComesBackAfterAShortMonth() {
        assertThat(Repeat.MONTHLY.after(d("2027-01-31"), 31)).isEqualTo("2027-02-28");
        assertThat(Repeat.MONTHLY.after(d("2027-02-28"), 31)).isEqualTo("2027-03-31");
        assertThat(Repeat.YEARLY.after(d("2028-02-29"), 29)).isEqualTo("2029-02-28");
        assertThat(Repeat.QUARTERLY.after(d("2027-11-30"), 30)).isEqualTo("2028-02-29");
        assertThat(Repeat.WEEKLY.after(d("2026-12-28"), 28)).isEqualTo("2027-01-04");
        assertThat(Repeat.ONCE.after(d("2027-01-05"), 5)).isEqualTo("2027-01-05");
    }

    @Test
    void savingEachMonth() {
        assertThat(Saving.perMonth(100_000_00, d("2027-01-10"), d("2028-01-10"))).isEqualTo(8_334_00);
        assertThat(Saving.perMonth(500_00, d("2027-01-10"), d("2027-01-20"))).isEqualTo(500_00);
        assertThat(Saving.perMonth(500_00, d("2027-01-10"), d("2026-01-20"))).isEqualTo(500_00);
        assertThat(Saving.perMonth(0, d("2027-01-10"), d("2027-06-20"))).isZero();
        assertThat(Saving.perMonth(-5, d("2027-01-10"), d("2027-06-20"))).isZero();
    }

    @Test
    void rupeesInWords() {
        assertThat(Money.rupees(12_34_567_00L)).isEqualTo("₹12,34,567");
        assertThat(Money.rupees(1_00_00_000_05L)).isEqualTo("₹1,00,00,000.05");
        assertThat(Money.rupees(-1500)).isEqualTo("−₹15");
        assertThat(Money.rupees(99900)).isEqualTo("₹999");
    }
}
