package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Today is Sunday, 10 January 2027. */
class DuesTest extends ApiTest {
    private long bill(String name, long rupees, String category, String repeats, String next) throws Exception {
        return send("POST", "/api/bills", """
                {"name":"%s","amountPaise":%d,"categoryId":%d,"accountId":%d,"repeats":"%s","nextDue":"%s","remindDays":3}"""
                .formatted(name, rupees * 100, category(category), account("ICICI"), repeats, next)).num("$.id");
    }

    private Answer dues() throws Exception {
        return send("GET", "/api/dues", null);
    }

    @Test
    void billsAndCardsAreInOneListByDate() throws Exception {
        assertThat(dues().<List<Object>>get("$.items")).isEmpty();
        bill("Recharge", 299, "Bills", "MONTHLY", "2027-01-18");
        long late = bill("Rent", 8000, "Bills", "MONTHLY", "2027-01-08");
        bill("Milk", 200, "Food", "WEEKLY", "2027-01-20");
        bill("Insurance", 6000, "Health", "YEARLY", "2027-02-10");
        bill("Salary", 32000, "Salary", "MONTHLY", "2027-02-01");
        long card = send("POST", "/api/cards", "{\"name\":\"FD card\",\"limitPaise\":2000000,\"owedPaise\":300000,\"billPaise\":200000,\"statementDay\":2,\"dueDay\":13,\"remindDays\":3,\"fdId\":null}").num("$.id");

        Answer d = dues();
        assertThat(d.<List<String>>get("$.items[*].name")).as("a weekly bill each time, no salary, nothing after 9 February")
                .containsExactly("Rent", "FD card", "Recharge", "Milk", "Milk", "Milk", "Rent");
        assertThat(d.num("$.totalPaise")).isEqualTo((8000 + 2000 + 299 + 3 * 200 + 8000) * 100);
        assertThat(d.num("$.items[0].inDays")).isEqualTo(-2);
        assertThat(d.num("$.items[1].id")).isEqualTo(card);
        assertThat(d.<String>get("$.items[1].kind")).isEqualTo("CARD");
        assertThat(d.num("$.havePaise")).as("a card is not money he has").isEqualTo(balance("ICICI") + balance("Cash") + balance("Union Bank") + balance("slice"));
        assertThat(home().<List<String>>get("$.payNext[*].name")).containsExactly("Rent", "FD card", "Recharge");

        send("POST", "/api/bills/" + late + "/paid", "{\"due\":\"2027-01-08\"}");
        assertThat(home().<List<String>>get("$.payNext[*].name")).containsExactly("FD card", "Recharge", "Milk");
        at("2027-01-20", "10:00");
        assertThat(dues().<List<Boolean>>get("$.items[?(@.kind=='CARD')].soFar")).as("the next card bill can still grow").containsExactly(false, true);
    }

    @Test
    void shortCountsDayByDayWithTheSalaryInIt() throws Exception {
        add("INCOME", 5000, "ICICI", "Freelance", "");
        bill("Rent", 8000, "Bills", "MONTHLY", "2027-02-05");
        assertThat(dues().num("$.shortPaise")).isEqualTo(300000);
        long salary = bill("Salary", 32000, "Salary", "MONTHLY", "2027-02-01");
        assertThat(dues().num("$.shortPaise")).as("the salary comes first").isZero();
        bill("Fees", 6000, "Bills", "ONCE", "2027-01-20");
        assertThat(dues().num("$.shortPaise")).as("this one comes before the salary").isEqualTo(100000);
        at("2027-02-01", "10:00");
        assertThat(dues().num("$.shortPaise")).as("not confirmed, so not counted").isEqualTo(900000);
        send("POST", "/api/bills/" + salary + "/paid", "{\"due\":\"2027-02-01\"}");
        assertThat(dues().num("$.shortPaise")).isZero();
    }

    @Test
    void homeAsksForTheSalaryOnlyWhenItHelps() throws Exception {
        for (String step : java.util.List.of("BALANCES", "BILLS", "LIMIT")) send("POST", "/api/setup/" + step + "/skip", null); // else the whole setup comes first
        assertThat(home().<String>get("$.ask.kind")).isEqualTo("SALARY");
        long pay = bill("Salary", 32000, "Salary", "MONTHLY", "2027-02-01");
        assertThat(home().<Object>get("$.ask")).as("not pay day yet").isNull();
        at("2027-02-01", "10:00");
        Answer h = home();
        assertThat(h.<String>get("$.ask.kind")).isEqualTo("ARRIVED");
        assertThat(h.num("$.ask.billId")).isEqualTo(pay);
        assertThat(h.num("$.ask.amountPaise")).isEqualTo(3200000);
        send("POST", "/api/bills/" + pay + "/paid", "{\"due\":\"2027-02-01\"}");
        assertThat(home().<String>get("$.ask.kind")).as("it came, so the next question is how to split it").isEqualTo("SPLIT");
        send("POST", "/api/payday/start", "{\"source\":\"ENTRY\",\"txnId\":%d,\"amountPaise\":3200000,\"nextDays\":false}".formatted(send("GET", "/api/payday", null).num("$.came.txnId")));
        assertThat(home().<Object>get("$.ask")).isNull();
        assertThat(home().num("$.month.incomePaise")).isEqualTo(3200000);
    }

    @Test
    void moneyThatCameWithoutARegularSalaryIsEnough() throws Exception {
        add("INCOME", 32000, "ICICI", "Salary", "");
        assertThat(home().<String>get("$.ask.kind")).as("never asks for a salary that came").isEqualTo("SPLIT");
    }

    @Test
    void netWorthHasItsOwnAddress() throws Exception {
        long all = balance("ICICI") + balance("Cash") + balance("Union Bank") + balance("slice");
        assertThat(send("GET", "/api/net-worth", null).num("$.totalPaise")).isEqualTo(all);
    }
}
