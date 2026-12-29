package app.money.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.money.rules.LoanPlan.Change;
import app.money.rules.LoanPlan.Keep;
import app.money.rules.LoanPlan.Month;
import app.money.rules.LoanPlan.Now;
import app.money.rules.LoanPlan.Terms;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The expected numbers were worked out a second time in Python with exact fractions. */
class LoanPlanTest {
    private static final Terms ONE_LAKH = terms(1_00_000, "10", 12, 8_792, "2027-01-05");
    private static final Terms HOME = terms(30_00_000, "8.5", 240, 26_035, "2027-01-05");

    private static Terms terms(long rupees, String rate, int months, long emi, String firstDue) {
        return new Terms(rupees * 100, new BigDecimal(rate), months, emi * 100, LocalDate.parse(firstDue));
    }

    private static LocalDate day(String date) {
        return LocalDate.parse(date);
    }

    private static List<Month> table(Terms t, Change... changes) {
        return LoanPlan.table(t, List.of(changes));
    }

    private static long emi(long rupees, String rate, int months) {
        return LoanPlan.emi(rupees * 100, new BigDecimal(rate), months) / 100;
    }

    @Test
    void theEmiInWholeRupees() {
        assertThat(emi(1_00_000, "10", 12)).isEqualTo(8_792);
        assertThat(emi(30_00_000, "8.5", 240)).isEqualTo(26_035);
        assertThat(emi(50_000, "14", 24)).isEqualTo(2_401);
        assertThat(emi(30_000, "0", 7)).as("no interest").isEqualTo(4_286);
        assertThat(emi(30_000, "0", 6)).isEqualTo(5_000);
    }

    @Test
    void everyMonthOfALoan() {
        List<Month> t = table(ONE_LAKH);
        assertThat(t).hasSize(12);
        assertThat(t.get(0)).isEqualTo(new Month(1, day("2027-01-05"), 8_792_00, 833_33, 7_958_67, 92_041_33, BigDecimal.TEN));
        assertThat(t.get(1).interest()).as("interest only on what is left").isEqualTo(767_01);
        assertThat(t.get(11)).as("the last EMI takes the paise that rounding left").isEqualTo(new Month(12, day("2027-12-05"), 8_786_83, 72_62, 8_714_21, 0, BigDecimal.TEN));
        assertThat(LoanPlan.interest(t)).isEqualTo(5_498_83);
        assertThat(t.stream().mapToLong(Month::principal).sum()).as("he pays back exactly what he got").isEqualTo(1_00_000_00);
    }

    @Test
    void aLongLoanEndsOnTimeWhenTheBankRoundedTheEmi() {
        assertThat(table(HOME)).hasSize(240);
        assertThat(LoanPlan.interest(table(HOME))).isEqualTo(32_48_210_13);
        assertThat(table(terms(30_00_000, "8.5", 240, 26_034, "2027-01-05"))).as("one rupee less each month is not a new EMI").hasSize(240);
        assertThat(table(terms(30_000, "0", 7, 4_285, "2027-01-05")).getLast().pay()).isEqualTo(4_290_00);
    }

    @Test
    void theThirtyFirstIsTheLastDayOfAShortMonth() {
        assertThat(table(terms(30_000, "0", 4, 7_500, "2027-01-31")).stream().map(Month::due)).containsExactly(day("2027-01-31"), day("2027-02-28"), day("2027-03-31"), day("2027-04-30"));
    }

    @Test
    void payingEarlyMakesItShorter() {
        // On the due day the EMI goes first, so this counts for all of month 13.
        List<Month> t = table(HOME, Change.part(day("2027-12-05"), 2_00_000_00, Keep.EMI));
        assertThat(t).hasSize(206);
        assertThat(LoanPlan.interest(t)).isEqualTo(25_60_733_76);
        assertThat(t.getLast().pay()).isEqualTo(23_558_76);
    }

    @Test
    void payingEarlyMakesTheEmiSmaller() {
        List<Month> t = table(ONE_LAKH, Change.part(day("2027-06-05"), 20_000_00, Keep.MONTHS));
        assertThat(t).hasSize(12);
        assertThat(t.get(5).pay()).isEqualTo(8_792_00);
        assertThat(t.get(6).pay()).as("the EMI of what is left, for the 6 months that are left").isEqualTo(LoanPlan.emi(t.get(5).left() - 20_000_00, BigDecimal.TEN, 6)).isLessThan(8_792_00);
        assertThat(LoanPlan.interest(t)).isLessThan(5_498_83);
    }

    @Test
    void aPaymentInTheMiddleOfAMonthCountsFromItsOwnDay() {
        // January has 31 days between the two EMIs. 10 days on 92,041.33 and 21 days on 72,041.33.
        Month feb = table(ONE_LAKH, Change.part(day("2027-01-15"), 20_000_00, Keep.EMI)).get(1);
        assertThat(feb.interest()).isEqualTo(Math.round((92_041_33d * 10 + 72_041_33d * 21) * 10 / 1200 / 31));
        assertThat(feb.left()).isEqualTo(72_041_33 + feb.interest() - 8_792_00);
    }

    @Test
    void theBankChangesTheRate() {
        List<Month> longer = table(HOME, Change.rate(day("2028-01-05"), new BigDecimal("9"), Keep.EMI));
        assertThat(longer.size()).as("same EMI, more months").isGreaterThan(240);
        assertThat(longer.get(13).pay()).isEqualTo(26_035_00);
        assertThat(longer.get(12).rate()).isEqualTo("8.5");
        assertThat(longer.get(13).rate()).isEqualTo("9");
        List<Month> bigger = table(HOME, Change.rate(day("2028-01-05"), new BigDecimal("9"), Keep.MONTHS));
        assertThat(bigger).as("same months, bigger EMI").hasSize(240);
        assertThat(bigger.get(13).pay()).isGreaterThan(26_035_00);
    }

    @Test
    void theBankSaysAnotherAmountAndHePaysMoreEachMonth() {
        List<Month> t = table(ONE_LAKH, Change.left(day("2027-03-05"), 50_000_00), Change.emi(day("2027-03-05"), 10_000_00));
        assertThat(t.get(3).interest()).as("one month on 50,000").isEqualTo(416_67);
        assertThat(t.get(3).pay()).isEqualTo(10_000_00);
        assertThat(t).hasSize(3 + 6);
    }

    @Test
    void aClosedLoanHasNoMoreEmis() {
        assertThat(table(ONE_LAKH, Change.close(day("2027-04-20")))).hasSize(4);
        assertThat(table(ONE_LAKH, Change.part(day("2027-04-20"), 90_000_00, Keep.EMI))).as("paying all of it early is the same").hasSize(4);
    }

    @Test
    void whatIsLeftToday() {
        assertThat(LoanPlan.on(ONE_LAKH, List.of(), 1, day("2027-01-05"))).isEqualTo(new Now(92_041_33, 0));
        assertThat(LoanPlan.on(ONE_LAKH, List.of(), 1, day("2027-01-03"))).as("paid two days early").isEqualTo(new Now(92_041_33, 0));
        assertThat(LoanPlan.on(ONE_LAKH, List.of(), 1, day("2027-02-05"))).as("a whole month, not paid yet").isEqualTo(new Now(92_041_33, 767_01));
        assertThat(LoanPlan.on(ONE_LAKH, List.of(), 1, day("2027-01-15")).interest()).as("10 of 31 days").isEqualTo(Math.round(76701.1 * 10 / 31));
        assertThat(LoanPlan.on(ONE_LAKH, List.of(Change.part(day("2027-01-10"), 10_000_00, Keep.EMI)), 1, day("2027-01-10")).left()).isEqualTo(82_041_33);
        assertThat(LoanPlan.on(ONE_LAKH, List.of(Change.part(day("2027-01-10"), 10_000_00, Keep.EMI)), 1, day("2027-01-09")).left()).isEqualTo(92_041_33);
        assertThat(LoanPlan.on(ONE_LAKH, List.of(), 0, day("2026-12-05"))).isEqualTo(new Now(1_00_000_00, 0));
    }

    @Test
    void anEmiThatIsTooSmallNeverEnds() {
        assertThatThrownBy(() -> table(terms(30_00_000, "8.5", 240, 21_000, "2027-01-05"))).isInstanceOf(LoanPlan.NeverEnds.class);
        assertThatThrownBy(() -> LoanPlan.monthsFor(30_00_000_00L, new BigDecimal("8.5"), 21_250_00)).isInstanceOf(LoanPlan.NeverEnds.class);
        assertThat(LoanPlan.monthsFor(1_00_000_00, BigDecimal.TEN, 8_792_00)).isEqualTo(12);
    }

    @Test
    void theRealRateBehindAnEmi() {
        assertThat(LoanPlan.rateFor(50_000_00, Collections.nCopies(24, 2_400_00L))).as("exact").isEqualByComparingTo("13.973");
        assertThat(LoanPlan.rateFor(50_000_00, 2_400_00, 24)).as("the shortest one with this EMI").isEqualByComparingTo("13.97");
        assertThat(LoanPlan.rateFor(1_00_000_00, 8_792_00, 12).doubleValue()).isBetween(9.99, 10.02);
        assertThat(LoanPlan.rateFor(60_000_00, 5_387_00, 12)).as("the bank rounded the EMI of 14%").isEqualByComparingTo("14");
        assertThat(LoanPlan.rateFor(5_00_000_00, 15_784_00, 36)).isEqualByComparingTo("8.5");
        assertThat(LoanPlan.rateFor(2_00_000_00, 9_438_00, 24)).isBetween(new BigDecimal("12.24"), new BigDecimal("12.26"));
        assertThat(LoanPlan.rateFor(30_000_00, 5_000_00, 6)).isEqualByComparingTo("0");
        assertThat(LoanPlan.rateFor(30_000_00, 4_286_00, 7)).as("only rounded up").isEqualByComparingTo("0");
        long flat = LoanPlan.flatEmi(1_00_000_00, BigDecimal.TEN, 36);
        assertThat(flat).isEqualTo(3_611_00);
        assertThat(LoanPlan.rateFor(1_00_000_00, flat, 36).doubleValue()).as("10% flat is almost 18%").isBetween(17.90, 17.93);
    }

    @Test
    void theLoanThatAnEmiCanPay() {
        long most = LoanPlan.amountFor(8_792_00, BigDecimal.TEN, 12);
        assertThat(most).isBetween(99_990_00L, 1_00_010_00L);
        assertThat(LoanPlan.amountFor(5_000_00, BigDecimal.ZERO, 6)).isEqualTo(30_000_00);
    }
}
