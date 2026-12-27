package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class PlanTest extends ApiTest {
    private Answer get(String path) throws Exception {
        return send("GET", path, null);
    }

    @Test
    void budgetsShowLeftAndKeepOldMonths() throws Exception {
        assertThat(home().<List<Object>>get("$.budgets")).hasSize(8);
        assertThat(home().<Boolean>get("$.budgets[0].hasLimit")).isFalse();
        send("PUT", "/api/budgets/" + category("Food"), "{\"amountPaise\":100000}");
        add("EXPENSE", 850, "Cash", "Food", "");
        Answer h = home();
        assertThat(h.num("$.budgets[0].leftPaise")).isEqualTo(15000);
        assertThat(h.num("$.budgets[0].barPercent")).isEqualTo(85);
        assertThat(get("/api/notices").<String>get("$[0].title")).isEqualTo("80% of Food is used");
        add("EXPENSE", 200, "Cash", "Food", "");
        assertThat(get("/api/notices").<List<String>>get("$[*].title")).contains("Food budget is used up").hasSize(2);
        assertThat(get("/api/notices").<List<Object>>get("$")).as("told once").hasSize(2);
        assertThat(home().num("$.unread")).isEqualTo(2);
        send("POST", "/api/notices/read", null);
        assertThat(home().num("$.unread")).isZero();
        at("2027-02-03", "10:00");
        send("PUT", "/api/budgets/" + category("Food"), "{\"amountPaise\":500000}");
        assertThat(home().num("$.budgets[0].leftPaise")).isEqualTo(500000);
        at("2027-01-20", "10:00");
        assertThat(home().num("$.budgets[0].limitPaise")).as("January keeps its limit").isEqualTo(100000);
    }

    @Test
    void aNewBudgetIsANewCategory() throws Exception {
        assertThat(send("POST", "/api/budgets", "{\"name\":\"Pets\",\"icon\":\"nope\",\"amountPaise\":5000}").status()).isEqualTo(400);
        send("POST", "/api/budgets", "{\"name\":\"Pets\",\"icon\":\"gift\",\"amountPaise\":50000,\"countsInDailyLimit\":false}");
        assertThat(home().<List<Object>>get("$.budgets")).hasSize(9);
        send("POST", "/api/budgets", "{\"name\":\"food\",\"icon\":\"gift\",\"amountPaise\":70000}");
        assertThat(home().<List<Object>>get("$.budgets")).hasSize(9);
        send("DELETE", "/api/budgets/" + category("Pets"), null);
        assertThat(home().<List<Object>>get("$.budgets")).hasSize(8);
    }

    private String bill(String name, long rupees, String category, String repeats, String due) {
        return "{\"name\":\"%s\",\"amountPaise\":%d,\"categoryId\":%d,\"accountId\":%d,\"repeats\":\"%s\",\"nextDue\":\"%s\",\"remindDays\":3}"
                .formatted(name, rupees * 100, category(category), account("ICICI"), repeats, due);
    }

    @Test
    void aBillIsPaidOnceAndMovesOn() throws Exception {
        long id = send("POST", "/api/bills", bill("Rent", 8000, "Bills", "MONTHLY", "2027-01-31")).num("$.id");
        assertThat(get("/api/notices").<List<Object>>get("$")).isEmpty();
        at("2027-01-31", "09:00");
        assertThat(get("/api/notices").<String>get("$[0].title")).isEqualTo("Rent is due today");
        String paid = "{\"due\":\"2027-01-31\"}";
        assertThat(send("POST", "/api/bills/" + id + "/paid", paid).status()).isEqualTo(200);
        assertThat(send("POST", "/api/bills/" + id + "/paid", paid).status()).as("a double tap").isEqualTo(400);
        assertThat(balance("ICICI")).isEqualTo(-800000);
        assertThat(get("/api/bills").<String>get("$[0].nextDue")).isEqualTo("2027-02-28");
        send("POST", "/api/bills/" + id + "/undo", null);
        assertThat(balance("ICICI")).isZero();
        assertThat(get("/api/bills").<String>get("$[0].nextDue")).isEqualTo("2027-01-31");
        send("POST", "/api/bills/" + id + "/skip", paid);
        assertThat(balance("ICICI")).isZero();
        send("DELETE", "/api/bills/" + id, null);
        assertThat(get("/api/bills").<List<Object>>get("$")).isEmpty();
    }

    @Test
    void anEntryHeAlreadyHasIsOffered() throws Exception {
        long id = send("POST", "/api/bills", bill("Recharge", 299, "Bills", "MONTHLY", "2027-01-12")).num("$.id");
        long entry = add("EXPENSE", 299, "slice", "Bills", "").num("$.id");
        assertThat(get("/api/bills").num("$[0].maybePaid.id")).isEqualTo(entry);
        send("POST", "/api/bills/" + id + "/paid", "{\"due\":\"2027-01-12\",\"txnId\":" + entry + "}");
        assertThat(home().num("$.month.spentPaise")).as("not counted twice").isEqualTo(29900);
        send("POST", "/api/bills/" + id + "/undo", null);
        assertThat(home().num("$.month.spentPaise")).as("his own entry stays").isEqualTo(29900);
    }

    @Test
    void salaryComesInOnlyWhenHeSaysSo() throws Exception {
        long id = send("POST", "/api/bills", bill("Salary", 32000, "Salary", "MONTHLY", "2027-01-10")).num("$.id");
        assertThat(get("/api/bills").<Boolean>get("$[0].moneyIn")).isTrue();
        assertThat(get("/api/notices").<String>get("$[0].title")).isEqualTo("Did Salary arrive?");
        assertThat(home().num("$.month.incomePaise")).isZero();
        send("POST", "/api/bills/" + id + "/paid", "{\"due\":\"2027-01-10\",\"amountPaise\":3150000}");
        assertThat(home().num("$.month.incomePaise")).isEqualTo(3150000);
    }

    @Test
    void goalsAndTheYear() throws Exception {
        send("POST", "/api/goals", "{\"name\":\"Bike\",\"targetPaise\":10000000,\"targetDate\":\"2028-01-10\"}");
        Answer g = get("/api/goals");
        assertThat(g.num("$[0].perMonthPaise")).isEqualTo(833400);
        long id = g.num("$[0].id");
        long entry = send("POST", "/api/goals/" + id + "/entries", "{\"amountPaise\":2500000}").num("$.id");
        assertThat(get("/api/goals").num("$[0].barPercent")).isEqualTo(25);
        assertThat(send("POST", "/api/goals/" + id + "/entries", "{\"amountPaise\":-2600000}").status()).isEqualTo(400);
        assertThat(send("POST", "/api/goals/" + id + "/entries", "{\"amountPaise\":0}").status()).isEqualTo(400);
        send("DELETE", "/api/goals/" + id + "/entries/" + entry, null);
        assertThat(get("/api/goals").num("$[0].savedPaise")).isZero();
        send("DELETE", "/api/goals/" + id, null);
        assertThat(get("/api/goals").<List<Object>>get("$")).isEmpty();

        send("POST", "/api/year", "{\"name\":\"Pongal\",\"amountPaise\":500000,\"dueOn\":\"2027-06-14\"}");
        Answer y = get("/api/year");
        assertThat(y.num("$.perMonthPaise")).isEqualTo(100000);
        send("PUT", "/api/year/" + y.num("$.costs[0].id"), "{\"name\":\"Pongal\",\"amountPaise\":500000,\"dueOn\":\"2027-06-14\",\"done\":true}");
        assertThat(get("/api/year").num("$.totalPaise")).isZero();
    }

    @Test
    void lendingIsNotSpending() throws Exception {
        long id = send("POST", "/api/people", "{\"name\":\"Kumar\"}").num("$.id");
        assertThat(send("POST", "/api/people", "{\"name\":\" kumar \"}").num("$.id")).isEqualTo(id);
        String entry = "{\"type\":\"%s\",\"amountPaise\":%d,\"accountId\":" + account("Cash") + "}";
        send("POST", "/api/people/" + id + "/entries", entry.formatted("LENT", 50000));
        assertThat(get("/api/people").num("$.owedToMePaise")).isEqualTo(50000);
        assertThat(balance("Cash")).isEqualTo(-50000);
        assertThat(home().num("$.month.spentPaise")).isZero();
        assertThat(send("DELETE", "/api/people/" + id, null).status()).isEqualTo(400);
        send("POST", "/api/people/" + id + "/entries", entry.formatted("REPAYMENT_IN", 70000));
        assertThat(get("/api/people").num("$.iOwePaise")).isEqualTo(20000);
        assertThat(home().num("$.month.incomePaise")).isZero();
        assertThat(send("POST", "/api/people/" + id + "/entries", entry.formatted("EXPENSE", 100)).status()).isEqualTo(400);
        long txn = add("EXPENSE", 200, "Cash", "Food", "").num("$.id");
        send("POST", "/api/people/" + id + "/assign", "{\"txnId\":" + txn + ",\"type\":\"REPAYMENT_OUT\"}");
        assertThat(get("/api/people").num("$.people[0].balancePaise")).isZero();
        assertThat(home().num("$.month.spentPaise")).isZero();
        assertThat(send("DELETE", "/api/people/" + id, null).status()).isEqualTo(200);
    }
}
