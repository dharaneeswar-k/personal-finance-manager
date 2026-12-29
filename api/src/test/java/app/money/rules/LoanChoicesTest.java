package app.money.rules;

import static org.assertj.core.api.Assertions.assertThat;

import app.money.rules.PayOff.Debt;
import app.money.rules.PayOff.End;
import app.money.rules.PayOff.Way;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** No-cost EMI, and which loan to close first. */
class LoanChoicesTest {
    private static final Debt PHONE = new Debt(1, 20_000_00, BigDecimal.valueOf(12), 2_000_00);
    private static final Debt BIKE = new Debt(2, 60_000_00, BigDecimal.valueOf(9), 3_000_00);
    private static final Debt PERSONAL = new Debt(3, 50_000_00, BigDecimal.valueOf(18), 2_500_00);

    @Test
    void aNoCostEmiStillCosts() {
        var c = NoCostEmi.of(30_000_00, 6, BigDecimal.valueOf(15), 199_00, 1_000_00);
        assertThat(c.emi()).isEqualTo(5_000_00);
        assertThat(c.interest()).as("the shop takes this off the price").isBetween(1_269_90L, 1_270_00L);
        assertThat(c.gst()).as("18% of the interest").isBetween(228_56L, 228_62L);
        assertThat(c.feeGst()).isEqualTo(35_82);
        assertThat(c.total()).isEqualTo(c.gst() + 199_00 + 35_82 + 1_000_00);
        assertThat(c.realRate().doubleValue()).isBetween(17.25, 17.29);
    }

    @Test
    void withNothingExtraItReallyIsFree() {
        var c = NoCostEmi.of(30_000_00, 6, BigDecimal.ZERO, 0, 0);
        assertThat(c.total()).isZero();
        assertThat(c.realRate()).isEqualByComparingTo("0");
        assertThat(NoCostEmi.of(10_000_00, 3, BigDecimal.ZERO, 0, 0).emi()).isEqualTo(3_333_33);
    }

    @Test
    void theHighestInterestFirstCostsLeast() {
        var debts = List.of(PHONE, BIKE, PERSONAL);
        var now = PayOff.asNow(debts);
        var rate = PayOff.with(debts, Way.RATE, 2_000_00);
        var smallest = PayOff.with(debts, Way.SMALLEST, 2_000_00);
        assertThat(rate.interest()).isLessThan(smallest.interest()).isLessThan(now.interest());
        assertThat(rate.months()).isLessThan(now.months());
        assertThat(now.ends()).extracting(End::id).containsExactly(1L, 2L, 3L);
        assertThat(smallest.ends().getFirst()).as("the phone is gone soonest").isEqualTo(new End(1, 6));
        assertThat(rate.ends().getFirst().month()).isGreaterThan(6);
    }

    @Test
    void oneLoanByHand() {
        var once = PayOff.with(List.of(new Debt(1, 3_000_00, BigDecimal.valueOf(12), 2_000_00)), Way.RATE, 0);
        assertThat(once.months()).isEqualTo(2);
        assertThat(once.interest()).as("30.00 on 3,000 and 10.30 on 1,030").isEqualTo(30_00 + 10_30);
        var extra = PayOff.with(List.of(new Debt(1, 3_000_00, BigDecimal.valueOf(12), 2_000_00)), Way.RATE, 2_000_00);
        assertThat(extra).isEqualTo(new PayOff.Result(1, 30_00, List.of(new End(1, 1))));
    }

    @Test
    void theEmiOfAClosedLoanHelpsTheNext() {
        var two = List.of(new Debt(1, 2_000_00, BigDecimal.ZERO, 1_000_00), new Debt(2, 6_000_00, BigDecimal.ZERO, 1_000_00));
        assertThat(PayOff.asNow(two).months()).isEqualTo(6);
        assertThat(PayOff.with(two, Way.SMALLEST, 0).months()).as("2 months both, then 2,000 a month").isEqualTo(4);
    }
}
