package app.money.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class CardBillTest {
    private static CardBill last(String today, int statement, int due) {
        return CardBill.last(LocalDate.parse(today), statement, due);
    }

    private static CardBill bill(String statement, String due) {
        return new CardBill(LocalDate.parse(statement), LocalDate.parse(due));
    }

    @Test
    void theLastBillIsTheOneThatIsFinished() {
        assertThat(last("2027-01-10", 15, 5)).isEqualTo(bill("2026-12-15", "2027-01-05"));
        assertThat(last("2027-01-15", 15, 5)).as("shopping on the bill day still goes on it").isEqualTo(bill("2026-12-15", "2027-01-05"));
        assertThat(last("2027-01-16", 15, 5)).isEqualTo(bill("2027-01-15", "2027-02-05"));
        assertThat(last("2027-01-16", 15, 5).next(15, 5)).isEqualTo(bill("2027-02-15", "2027-03-05"));
    }

    @Test
    void aLateDueDayIsInTheSameMonth() {
        assertThat(last("2027-01-10", 2, 22)).isEqualTo(bill("2027-01-02", "2027-01-22"));
    }

    @Test
    void shortMonths() {
        assertThat(last("2027-03-01", 31, 20)).isEqualTo(bill("2027-02-28", "2027-03-20"));
        assertThat(last("2027-03-01", 31, 20).next(31, 20)).as("back to the 31st").isEqualTo(bill("2027-03-31", "2027-04-20"));
        assertThat(last("2027-03-05", 28, 30)).as("never due on the bill day").isEqualTo(bill("2027-02-28", "2027-03-30"));
    }

    @Test
    void moneyPaysTheBillFirst() {
        assertThat(CardBill.open(5000, 0, 7000)).isEqualTo(5000);
        assertThat(CardBill.open(5000, 2000, 5000)).isEqualTo(3000);
        assertThat(CardBill.open(5000, 6000, 1000)).isZero();
        assertThat(CardBill.open(5000, 0, 4000)).as("never more than he owes").isEqualTo(4000);
        assertThat(CardBill.open(-300, 0, -300)).isZero();
    }
}
