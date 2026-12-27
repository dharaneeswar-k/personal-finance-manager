package app.money.rules;

import static app.money.rules.TxnType.*;
import static org.assertj.core.api.Assertions.assertThat;

import app.money.rules.MoneyRules.Spend;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Every row of "What counts as spending and income" in docs/04-money-rules.md. */
class MoneyRulesTest {
    static final LocalDate DAY = LocalDate.of(2027, 1, 10);
    static final long FOOD = 1, FUN = 5;

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        // event,                          type,          spending, income, balance
        "Expense,                          EXPENSE,       10000,    0,     -10000",
        "Own accounts: money leaves,       TRANSFER_OUT,  0,        0,     -10000",
        "Own accounts: money arrives,      TRANSFER_IN,   0,        0,      10000",
        "ATM withdrawal,                   TRANSFER_OUT,  0,        0,     -10000",
        "Refund,                           REFUND,       -10000,    0,      10000",
        "Cashback,                         INCOME,        0,        10000,  10000",
        "Friend pays him back,             REPAYMENT_IN,  0,        0,      10000",
        "He lends money,                   LENT,          0,        0,     -10000",
        "He borrows money,                 BORROWED,      0,        0,      10000",
        "He pays back what he borrowed,    REPAYMENT_OUT, 0,        0,     -10000",
        "Paying a credit card bill,        TRANSFER_OUT,  0,        0,     -10000",
        "SIP or FD or gold or stocks,      TRANSFER_OUT,  0,        0,     -10000",
        "FD interest paid,                 INCOME,        0,        10000,  10000",
        "Selling stocks or funds or gold,  TRANSFER_IN,   0,        0,      10000"
    })
    void everyRow(String event, TxnType type, long spending, long income, long balance) {
        Movement m = Movement.of(type, 10000, DAY, FOOD);
        assertThat(MoneyRules.spending(m).stream().mapToLong(Spend::amount).sum()).isEqualTo(spending);
        assertThat(MoneyRules.income(m)).isEqualTo(income);
        assertThat(MoneyRules.balanceEffect(type, TxnStatus.OK, 10000)).isEqualTo(balance);
    }

    @ParameterizedTest
    @CsvSource({"EXPENSE", "INCOME", "REFUND", "TRANSFER_OUT"})
    void failedOrReversedPaymentCountsNowhere(TxnType type) {
        Movement m = new Movement(type, TxnStatus.REVERSED, 10000, DAY, FOOD, null, null, List.of());
        assertThat(MoneyRules.spending(m)).isEmpty();
        assertThat(MoneyRules.income(m)).isZero();
        assertThat(MoneyRules.balanceEffect(type, TxnStatus.REVERSED, 10000)).isZero();
    }

    @Test
    void linkedRefundCorrectsThePurchaseDayAndCategory() {
        LocalDate bought = DAY.minusMonths(1);
        Movement m = new Movement(REFUND, TxnStatus.OK, 4000, DAY, FUN, bought, FOOD, List.of());
        assertThat(MoneyRules.spending(m)).containsExactly(new Spend(bought, FOOD, -4000));
    }

    @Test
    void unlinkedRefundCountsOnTheDayItArrives() {
        assertThat(MoneyRules.spending(Movement.of(REFUND, 4000, DAY, FUN)))
                .containsExactly(new Spend(DAY, FUN, -4000));
    }

    @Test
    void splitCountsEachPartInItsOwnCategory() {
        Movement m = new Movement(EXPENSE, TxnStatus.OK, 10000, DAY, null, null, null,
                List.of(new Movement.Part(FOOD, 7000), new Movement.Part(FUN, 3000)));
        assertThat(MoneyRules.spending(m))
                .containsExactly(new Spend(DAY, FOOD, 7000), new Spend(DAY, FUN, 3000));
    }
}
