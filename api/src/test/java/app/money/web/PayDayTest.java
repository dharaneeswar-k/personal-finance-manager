package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** One salary, from the day it comes to the day before the next. Today is Sunday, 10 January 2027. */
class PayDayTest extends ApiTest {
    @BeforeEach
    void money() throws Exception {
        send("PATCH", "/api/accounts/" + account("ICICI"), "{\"openingBalancePaise\":500000}");
    }

    private void bill(String name, long rupees, String category, String repeats, String next) throws Exception {
        assertThat(send("POST", "/api/bills", "{\"name\":\"%s\",\"amountPaise\":%d,\"categoryId\":%d,\"accountId\":%d,\"repeats\":\"%s\",\"nextDue\":\"%s\",\"remindDays\":2}"
                .formatted(name, rupees * 100, category(category), account("ICICI"), repeats, next)).status()).isEqualTo(200);
    }

    private void goal(String name, long rupees, String by, boolean emergency) throws Exception {
        assertThat(send("POST", "/api/goals", "{\"name\":\"%s\",\"targetPaise\":%d,\"targetDate\":\"%s\",\"emergency\":%s}".formatted(name, rupees * 100, by, emergency)).status()).isEqualTo(200);
    }

    private Answer payday() throws Exception {
        return send("GET", "/api/payday", null);
    }

    private Answer start(String source, Object txn, long rupees, boolean nextDays) throws Exception {
        return send("POST", "/api/payday/start", "{\"source\":\"%s\",\"txnId\":%s,\"amountPaise\":%d,\"nextDays\":%s}".formatted(source, txn, rupees * 100, nextDays));
    }

    private long goalSaved() throws Exception {
        return send("GET", "/api/goals", null).num("$[0].savedPaise");
    }

    /** Salary ₹32,000 on the 11th. Rent, a bill that is due before it, a goal and a big cost. */
    private void aLife() throws Exception {
        bill("Salary", 32000, "Salary", "MONTHLY", "2027-01-11");
        bill("Room rent", 8000, "Bills", "MONTHLY", "2027-01-15");
        bill("Recharge", 299, "Bills", "MONTHLY", "2027-01-10");
        goal("Emergency fund", 60000, "2028-11-10", true);
        send("POST", "/api/year", "{\"name\":\"Bike insurance\",\"amountPaise\":600000,\"dueOn\":\"2027-04-05\"}");
    }

    @Test
    void withoutASalaryHeCanStartWithWhatHeHas() throws Exception {
        assertThat(payday().<String>get("$.state")).isEqualTo("NO_SALARY");
        assertThat(payday().num("$.balancePaise")).isEqualTo(500000);
        Answer now = send("GET", "/api/payday/now?amountPaise=500000", null);
        assertThat(now.<String>get("$.until")).isEqualTo("2027-02-09");
        assertThat(now.num("$.aDayPaise")).as("5000 / 31, down").isEqualTo(161_00);
        assertThat(start("TYPED", null, 5000, false).status()).as("a salary nobody knows").isEqualTo(400);
        assertThat(start("BALANCE", null, 5000, false).status()).isEqualTo(200);
        assertThat(payday().<String>get("$.state")).isEqualTo("RUNNING");
        assertThat(home().num("$.today.limitPaise")).isEqualTo(161_00);
        assertThat(balance("ICICI")).as("no money moves").isEqualTo(500000);
    }

    @Test
    void thePlanForTheNextSalaryIsReadyBeforeItComes() throws Exception {
        aLife();
        Answer p = payday();
        assertThat(p.<String>get("$.state")).isEqualTo("WAITING");
        assertThat(p.<String>get("$.plan.from")).isEqualTo("2027-01-11");
        assertThat(p.<String>get("$.plan.until")).isEqualTo("2027-02-10");
        assertThat(p.<List<String>>get("$.plan.must[*].name")).as("today's recharge is paid from older money, the next one from this").containsExactly("Room rent", "Recharge");
        assertThat(p.num("$.plan.mustPaise")).isEqualTo(8299_00);
        assertThat(p.<List<String>>get("$.plan.parts[*].name")).containsExactly("Emergency fund", "Bike insurance");
        assertThat(p.num("$.plan.parts[0].amountPaise")).as("60000 in 22 months").isEqualTo(2728_00);
        assertThat(p.num("$.plan.parts[1].amountPaise")).as("6000 in 3 months").isEqualTo(2000_00);
        long pool = 32000_00 - 8299_00 - 2728_00 - 2000_00;
        assertThat(p.num("$.plan.poolPaise")).isEqualTo(pool);
        assertThat(p.num("$.plan.aDayPaise")).isEqualTo(pool / 31 / 100 * 100);
    }

    @Test
    void theSalaryComesHeSplitsItAndCanGoBack() throws Exception {
        aLife();
        send("PUT", "/api/daily-limit", "{\"amountPaise\":50000}");
        at("2027-01-11", "09:00");
        send("PUT", "/api/daily-limit", "{\"amountPaise\":40000}");
        long txn = add("INCOME", 32500, "ICICI", "Salary", "").num("$.id");
        db.sql("update txn set category_id = null, status = 'NEEDS_CHECK' where id = ?").param(txn).update(); // as a bank message leaves it
        at("2027-01-11", "09:30");
        add("EXPENSE", 200, "ICICI", "Food", "");
        add("EXPENSE", 1000, "ICICI", "Bills", "");
        assertThat(home().<String>get("$.ask.kind")).isEqualTo("SPLIT");
        assertThat(send("GET", "/api/notices", null).<List<String>>get("$[*].title")).contains("Your salary came");
        Answer p = payday();
        assertThat(p.<String>get("$.state")).as("about the amount and the day, so it is the salary").isEqualTo("CAME");
        assertThat(p.num("$.came.amountPaise")).isEqualTo(32500_00);
        assertThat(p.num("$.plan.gonePaise")).as("the bill is gone. Today's food is today's limit").isEqualTo(1000_00);
        assertThat(p.<List<String>>get("$.plan.must[*].name")).as("the late recharge is in it now").containsExactly("Recharge", "Room rent", "Recharge");
        long pool = 32500_00 - 1000_00 - 8000_00 - 2 * 299_00 - 2728_00 - 2000_00;
        assertThat(p.num("$.plan.poolPaise")).isEqualTo(pool);

        assertThat(start("ENTRY", txn, 1, false).status()).isEqualTo(200);
        assertThat(start("ENTRY", txn, 1, false).status()).as("a second tap").isEqualTo(400);
        assertThat(home().num("$.today.limitPaise")).isEqualTo(pool / 31 / 100 * 100);
        assertThat(home().<Object>get("$.ask")).isNull();
        assertThat(send("GET", "/api/bills", null).<Object>get("$[?(@.name=='Salary')].nextDue").toString()).contains("2027-02-11");
        assertThat(send("GET", "/api/transactions/" + txn, null).<String>get("$.category")).isEqualTo("Salary");

        Answer m = payday();
        assertThat(m.<String>get("$.state")).isEqualTo("RUNNING");
        assertThat(m.num("$.month.salaryPaise")).as("what really came, not what he typed").isEqualTo(32500_00);
        List<Integer> parts = m.get("$.month.parts[*].id");
        assertThat(parts).hasSize(5);
        assertThat(send("GET", "/api/afford", null).num("$.goalsPaise")).isEqualTo(4728_00);
        send("POST", "/api/payday/parts/" + parts.get(3) + "/done", null);
        send("POST", "/api/payday/parts/" + parts.get(3) + "/done", null);
        send("POST", "/api/payday/parts/" + parts.get(4) + "/done", null);
        assertThat(goalSaved()).as("once, also after a double tap").isEqualTo(2728_00);
        assertThat(send("GET", "/api/year", null).num("$.costs[0].setAsidePaise")).isEqualTo(2000_00);
        assertThat(send("GET", "/api/afford", null).num("$.goalsPaise")).isZero();
        send("DELETE", "/api/payday/parts/" + parts.get(3) + "/done", null);
        assertThat(goalSaved()).isZero();
        send("POST", "/api/payday/parts/" + parts.get(3) + "/done", null);

        assertThat(send("POST", "/api/payday/undo", null).status()).isEqualTo(200);
        assertThat(goalSaved()).isZero();
        assertThat(send("GET", "/api/year", null).num("$.costs[0].setAsidePaise")).isZero();
        assertThat(home().num("$.today.limitPaise")).as("the limit he had set today").isEqualTo(400_00);
        assertThat(send("GET", "/api/bills", null).<Object>get("$[?(@.name=='Salary')].nextDue").toString()).contains("2027-01-11");
        assertThat(balance("ICICI")).as("the salary itself stays").isEqualTo(500000 + 32500_00 - 1200_00);
        assertThat(payday().<String>get("$.state")).isEqualTo("CAME");
    }

    @Test
    void aSalaryHeTypesInMakesItsEntry() throws Exception {
        aLife();
        assertThat(start("TYPED", null, 33000, false).status()).isEqualTo(200);
        assertThat(balance("ICICI")).isEqualTo(500000 + 33000_00);
        assertThat(payday().<String>get("$.month.until")).isEqualTo("2027-02-10");
        assertThat(payday().<String>get("$.state")).as("its own entry is not a new salary").isEqualTo("RUNNING");
        send("POST", "/api/payday/undo", null);
        assertThat(balance("ICICI")).isEqualTo(500000);
        assertThat(payday().<String>get("$.state")).isEqualTo("WAITING");
    }

    @Test
    void unusedMoneyGoesIntoThePot() throws Exception {
        start("BALANCE", null, 3100, false);
        assertThat(home().num("$.today.limitPaise")).isEqualTo(100_00);
        add("EXPENSE", 40, "ICICI", "Food", "");
        at("2027-01-11", "10:00");
        assertThat(home().num("$.today.limitPaise")).isEqualTo(100_00);
        assertThat(home().num("$.undiyal.totalPaise")).isEqualTo(60_00);
        assertThat(payday().num("$.month.leftPaise")).as("the day's 100 is used: 40 spent, 60 in the pot").isEqualTo(3000_00);
        add("EXPENSE", 460, "ICICI", "Food", "");
        at("2027-01-12", "10:00");
        Answer m = payday();
        assertThat(m.num("$.month.leftPaise")).as("460 + the 60 that left the pot are one day of 460").isEqualTo(2600_00);
        assertThat(m.num("$.month.safePaise")).as("2600 / 29").isEqualTo(89_00);
        assertThat(m.num("$.month.limitPaise")).isEqualTo(100_00);
        assertThat(send("POST", "/api/payday/again", "{}").status()).isEqualTo(200);
        assertThat(home().num("$.today.limitPaise")).isEqualTo(89_00);
        assertThat(payday().num("$.month.leftPaise")).as("nothing was used today").isEqualTo(2600_00);
    }

    @Test
    void unusedMoneyStaysForTheNextDays() throws Exception {
        start("BALANCE", null, 3100, true);
        add("EXPENSE", 40, "ICICI", "Food", "");
        assertThat(home().num("$.today.limitPaise")).as("today's own spending does not change today's limit").isEqualTo(100_00);
        at("2027-01-11", "10:00");
        assertThat(home().num("$.today.limitPaise")).as("3060 / 30").isEqualTo(102_00);
        assertThat(home().num("$.undiyal.totalPaise")).isZero();
        add("EXPENSE", 1030, "ICICI", "Food", "");
        at("2027-01-12", "10:00");
        assertThat(home().num("$.today.limitPaise")).as("2030 / 29").isEqualTo(70_00);
        bill("New phone EMI", 580, "Bills", "MONTHLY", "2027-01-20");
        assertThat(payday().<List<String>>get("$.month.fresh[*].name")).containsExactly("New phone EMI");
        send("POST", "/api/payday/again", "{}");
        assertThat(home().num("$.today.limitPaise")).as("1450 / 29").isEqualTo(50_00);
        assertThat(payday().<List<Object>>get("$.month.fresh")).isEmpty();
        send("PUT", "/api/daily-limit", "{\"amountPaise\":20000}");
        assertThat(home().num("$.today.limitPaise")).as("his own limit wins").isEqualTo(200_00);
        at("2027-01-13", "10:00");
        assertThat(home().num("$.undiyal.totalPaise")).as("and the pot fills again").isEqualTo(200_00);
        at("2027-02-15", "10:00");
        assertThat(payday().<String>get("$.state")).isEqualTo("NO_SALARY");
        assertThat(payday().num("$.last.spentPaise")).isEqualTo(1070_00);
    }

    @Test
    void afterTheLastDayTheLimitGoesOn() throws Exception {
        start("BALANCE", null, 3100, true);
        at("2027-02-09", "10:00");
        assertThat(home().num("$.today.limitPaise")).as("all that is left").isEqualTo(3100_00);
        assertThat(payday().<Boolean>get("$.month.lastDays")).isTrue();
        at("2027-02-10", "10:00");
        assertThat(home().num("$.today.limitPaise")).isEqualTo(100_00);
        assertThat(send("GET", "/api/payday/past", null).num("$[0].unusedPaise")).isEqualTo(3100_00);
    }

    @Test
    void hisOwnSplitAndPartsThatAreTooMuch() throws Exception {
        aLife();
        long goal = send("GET", "/api/goals", null).num("$[0].id");
        assertThat(send("PUT", "/api/payday/split", "{\"parts\":[{\"kind\":\"GOAL\",\"ref\":" + goal + ",\"percent\":10},{\"kind\":\"INVEST\",\"name\":\"Gold\",\"amountPaise\":100000}]}").status()).isEqualTo(200);
        Answer s = send("GET", "/api/payday/split", null);
        assertThat(s.num("$.parts[0].amountPaise")).isEqualTo(3200_00);
        assertThat(s.num("$.parts[1].amountPaise")).as("a part without a rule stays as it was").isEqualTo(2000_00);
        assertThat(s.num("$.parts[2].amountPaise")).isEqualTo(1000_00);
        long own = s.num("$.parts[2].rule.id");
        send("PUT", "/api/payday/split", "{\"parts\":[{\"id\":" + own + ",\"kind\":\"INVEST\",\"name\":\"Gold\",\"amountPaise\":3000000}]}");
        s = send("GET", "/api/payday/split", null);
        assertThat(s.num("$.parts[0].amountPaise")).as("back to what the goal needs").isEqualTo(2728_00);
        assertThat(s.num("$.parts[2].rule.id")).isEqualTo(own);
        long room = 32000_00 - 8299_00;
        assertThat(s.num("$.tooMuchPaise")).isEqualTo(34728_00 - room);
        List<Integer> fit = s.get("$.parts[*].fitPaise");
        assertThat(fit.stream().mapToLong(Integer::longValue).sum()).as("half of the rest stays for the days, when nobody knows what he spends").isEqualTo(room / 2 / 100 * 100);
        assertThat(start("TYPED", null, 32000, false).status()).isEqualTo(400);
        assertThat(balance("ICICI")).as("nothing happened").isEqualTo(500000);
        assertThat(send("PUT", "/api/payday/split", "{\"parts\":[{\"kind\":\"SAVE\",\"name\":\" \",\"amountPaise\":100}]}").status()).isEqualTo(400);
        assertThat(send("PUT", "/api/payday/split", "{\"parts\":[{\"kind\":\"SAVE\",\"name\":\"Home\",\"amountPaise\":100,\"percent\":5}]}").status()).isEqualTo(400);
        assertThat(send("PUT", "/api/payday/split", "{\"parts\":[{\"kind\":\"SAVE\",\"name\":\"Home\",\"percent\":105}]}").status()).isEqualTo(400);
    }

    @Test
    void theNextSalaryEndsTheMonthAndHisLastDaysAreTold() throws Exception {
        aLife();
        start("TYPED", null, 32000, false);
        at("2027-02-06", "10:00");
        assertThat(send("GET", "/api/notices", null).<List<String>>get("$[*].title")).contains("5 days to your next salary");
        at("2027-02-09", "10:00");
        long txn = add("INCOME", 32000, "ICICI", "Salary", "").num("$.id");
        assertThat(payday().<String>get("$.state")).as("two days early").isEqualTo("CAME");
        assertThat(start("ENTRY", txn, 1, true).status()).isEqualTo(200);
        assertThat(payday().<String>get("$.month.until")).isEqualTo("2027-03-10");
        assertThat(payday().<String>get("$.last.until")).isEqualTo("2027-02-08");
        at("2027-02-10", "10:00");
        assertThat(send("POST", "/api/payday/undo", null).status()).as("only on the same day").isEqualTo(400);
        assertThat(send("POST", "/api/payday/stop", null).status()).isEqualTo(200);
        assertThat(payday().<String>get("$.state")).isEqualTo("WAITING");
    }
}
