package app.money.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The salary split in docs/04-money-rules.md. */
class SalarySplitTest {
    static final LocalDate FROM = LocalDate.of(2027, 1, 1), UNTIL = LocalDate.of(2027, 1, 30);

    @Test
    void whatIsLeftIsSharedByTheDays() {
        var d = SalarySplit.daily(32_000_00, 22_355_00, FROM, UNTIL);
        assertThat(d.pool()).isEqualTo(9_645_00);
        assertThat(d.days()).isEqualTo(30);
        assertThat(d.aDay()).as("321.50, in whole rupees, down").isEqualTo(321_00);
        assertThat(d.extra()).isEqualTo(15_00);
        assertThat(d.aDay() * d.days() + d.extra()).as("nothing is lost").isEqualTo(d.pool());
        assertThat(d.tooMuch()).isZero();
    }

    @Test
    void partsThatAreMoreThanTheSalary() {
        var d = SalarySplit.daily(20_000_00, 21_500_00, FROM, UNTIL);
        assertThat(d.tooMuch()).isEqualTo(1_500_00);
        assertThat(d.aDay()).isZero();
    }

    @Test
    void aPercentIsInWholeRupees() {
        assertThat(SalarySplit.percent(32_345_00, 10)).isEqualTo(3_234_00);
        assertThat(SalarySplit.percent(32_345_00, 0)).isZero();
    }

    @Test
    void smallerPartsKeepTheirShare() {
        assertThat(SalarySplit.fit(List.of(3_000_00L, 2_000_00L, 1_000_00L), 3_000_00)).containsExactly(1_500_00L, 1_000_00L, 500_00L);
        assertThat(SalarySplit.fit(List.of(1_000_00L, 1_000_00L, 1_000_00L), 1_000_50)).as("333 each, and one rupee is left for the first").containsExactly(334_00L, 333_00L, 333_00L);
        assertThat(SalarySplit.fit(List.of(500_00L), 800_00)).as("it fits already").containsExactly(500_00L);
        assertThat(SalarySplit.fit(List.of(500_00L, 200_00L), -5)).containsExactly(0L, 0L);
        assertThat(SalarySplit.fit(List.of(), 100)).isEmpty();
    }

    @Test
    void unusedMoneyStaysForTheNextDays() {
        var limits = SalarySplit.sharedLimits(FROM, FROM.plusDays(3), FROM.plusDays(3), 1_000_00, Map.of(FROM, 100_00L, FROM.plusDays(1), 500_00L));
        assertThat(limits.values()).as("1000 / 4, 900 / 3, 400 / 2, 400 / 1").containsExactly(250_00L, 300_00L, 200_00L, 400_00L);
        assertThat(SalarySplit.sharedLimits(FROM, UNTIL, FROM.plusDays(1), 1_000_00, Map.of(FROM, 1_200_00L)).lastEntry().getValue()).as("never below ₹0").isZero();
    }
}
