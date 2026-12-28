package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Today is 10 January 2027. The bill of the 2nd is due on the 22nd. */
class CardTest extends ApiTest {
    private String card(long limit, String owed, String bill, Long fd) {
        return "{\"name\":\"FD card\",\"limitPaise\":%d,\"owedPaise\":%s,\"billPaise\":%s,\"statementDay\":2,\"dueDay\":22,\"remindDays\":3,\"fdId\":%s}".formatted(limit * 100, owed, bill, fd);
    }

    private long addCard(String owed, String bill, Long fd) throws Exception {
        return send("POST", "/api/cards", card(20000, owed, bill, fd)).num("$.id");
    }

    private Answer cards() throws Exception {
        return send("GET", "/api/cards", null);
    }

    private Answer pay(long id, String from, long rupees) throws Exception {
        return send("POST", "/api/cards/" + id + "/pay", "{\"accountId\":%d,\"amountPaise\":%d}".formatted(account(from), rupees * 100));
    }

    private List<String> notices() throws Exception {
        return send("GET", "/api/notices", null).get("$[*].title");
    }

    private void owes(long all, long bill, long next) throws Exception {
        Answer c = cards();
        assertThat(List.of(c.num("$[0].owedPaise"), c.num("$[0].details.bill.openPaise"), c.num("$[0].details.next.openPaise"))).containsExactly(all * 100, bill * 100, next * 100);
    }

    private long fd(int months, String start) throws Exception {
        return send("POST", "/api/investments/fd", "{\"accountId\":%d,\"amountPaise\":2500000,\"rate\":7,\"months\":%d,\"startDate\":\"%s\"}".formatted(account("ICICI"), months, start)).num("$.id");
    }

    @Test
    void shoppingCountsOnceAndPayingIsNotSpending() throws Exception {
        long id = addCard("300000", "200000", null);
        owes(3000, 2000, 1000);
        add("EXPENSE", 500, "FD card", "Food", "");
        owes(3500, 2000, 1500);
        assertThat(cards().num("$[0].details.leftPaise")).isEqualTo(1650000);
        assertThat(home().num("$.today.spentPaise")).isEqualTo(50000);
        long bank = balance("ICICI");

        Answer part = pay(id, "ICICI", 1500);
        assertThat(part.<Boolean>get("$.made")).isTrue();
        owes(2000, 500, 1500);
        pay(id, "ICICI", 500);
        owes(1500, 0, 1500);
        assertThat(cards().<Boolean>get("$[0].details.billPaid")).isTrue();
        assertThat(balance("ICICI")).isEqualTo(bank - 200000);
        assertThat(home().num("$.today.spentPaise")).as("only the shopping").isEqualTo(50000);
        assertThat(home().num("$.month.spentPaise")).isEqualTo(50000);

        send("DELETE", "/api/transactions/" + part.num("$.txnId"), null);
        owes(3000, 1500, 1500);
        long owned = balance("ICICI") + balance("Cash") + balance("Union Bank") + balance("slice");
        assertThat(send("GET", "/api/reports?period=MONTH&date=2027-01-10", null).num("$.netWorth.totalPaise")).as("card debt is taken away").isEqualTo(owned - 300000);
        assertThat(pay(id, "FD card", 5).status()).isEqualTo(400);
    }

    @Test
    void theNextBillTakesOverByItself() throws Exception {
        long id = addCard("300000", "200000", null);
        add("EXPENSE", 500, "FD card", "Food", "");
        at("2027-02-02", "10:00");
        add("EXPENSE", 100, "FD card", "Food", "");
        at("2027-02-03", "10:00");
        add("EXPENSE", 70, "FD card", "Food", "");
        owes(3670, 3600, 70);
        assertThat(cards().<String>get("$[0].details.bill.dueDate")).isEqualTo("2027-02-22");
        add("REFUND", 100, "FD card", "Food", "");
        owes(3570, 3500, 70);
        pay(id, "Cash", 4000);
        assertThat(cards().num("$[0].owedPaise")).as("paid too much").isEqualTo(-43000);
    }

    @Test
    void whatHeTypesAboutTheBillIsKept() throws Exception {
        long id = addCard("300000", null, null);
        owes(3000, 3000, 0);
        pay(id, "ICICI", 1000);
        assertThat(send("PUT", "/api/cards/" + id, card(30000, null, "50000", null)).status()).isEqualTo(200);
        owes(2000, 500, 1500);
        send("PUT", "/api/cards/" + id, card(30000, "100000", "100000", null));
        owes(1000, 1000, 0);
        assertThat(send("PUT", "/api/cards/" + id, card(30000, "100000", "200000", null)).status()).isEqualTo(400);
        assertThat(send("PUT", "/api/cards/" + id, card(30000, null, null, 999L)).status()).isEqualTo(404);
        assertThat(send("PUT", "/api/cards/" + id, card(30000, null, null, null).replace(":22", ":2")).status()).isEqualTo(400);
        assertThat(send("POST", "/api/cards", card(0, "0", null, null)).status()).isEqualTo(400);
    }

    @Test
    void aCardAccountFromSettingsWaitsForItsDates() throws Exception {
        send("POST", "/api/accounts", "{\"name\":\"Old card\",\"type\":\"CARD\",\"openingBalancePaise\":-40000}");
        assertThat(cards().<Object>get("$[0].details")).isNull();
        assertThat(send("GET", "/api/afford", null).num("$.cardsPaise")).isEqualTo(40000);
        long id = account("Old card");
        send("PUT", "/api/cards/" + id, card(20000, null, null, null));
        owes(400, 400, 0);
        send("PATCH", "/api/accounts/" + id, "{\"active\":false}");
        assertThat(cards().<List<Object>>get("$")).isEmpty();
    }

    @Test
    void remindsOnlyWhileTheBillIsOpen() throws Exception {
        long id = addCard("300000", "200000", null);
        assertThat(notices()).isEmpty();
        at("2027-01-19", "10:00");
        assertThat(notices()).containsExactly("FD card bill is due in 3 days");
        at("2027-01-20", "10:00");
        assertThat(notices()).as("told once").hasSize(1);
        at("2027-01-22", "10:00");
        assertThat(notices()).contains("FD card bill is due today").hasSize(2);
        pay(id, "ICICI", 2000);
        at("2027-01-23", "10:00");
        assertThat(notices()).as("paid, so not late").hasSize(2);
    }

    @Test
    void affordTakesTheBillAway() throws Exception {
        long before = send("GET", "/api/afford", null).num("$.freePaise");
        addCard("300000", "200000", null);
        Answer a = send("GET", "/api/afford", null);
        assertThat(a.num("$.cardsPaise")).as("due this month").isEqualTo(200000);
        assertThat(a.num("$.freePaise")).isEqualTo(before - 200000);
    }

    @Test
    void aPaymentTheBankReportedIsUsed() throws Exception {
        long id = addCard("300000", "200000", null);
        long entry = add("EXPENSE", 2000, "ICICI", "Food", "").num("$.id");
        db.sql("update txn set status = 'NEEDS_CHECK', category_id = null where id = ?").param(entry).update();
        long bank = balance("ICICI");
        Answer paid = pay(id, "ICICI", 2000);
        assertThat(paid.<Boolean>get("$.made")).isFalse();
        assertThat(balance("ICICI")).as("not taken twice").isEqualTo(bank);
        owes(1000, 0, 1000);
        assertThat(home().num("$.month.spentPaise")).isZero();
    }

    @Test
    void theFdBehindTheCard() throws Exception {
        long fd = fd(12, "2026-01-20");
        long id = addCard("0", null, fd);
        assertThat(cards().num("$[0].details.fd.id")).isEqualTo(fd);
        assertThat(notices()).contains("The FD behind FD card matures in 10 days");
        at("2027-01-20", "10:00");
        long next = send("POST", "/api/investments/fd/" + fd + "/renew", "{\"amountPaise\":2600000,\"rate\":7,\"months\":12}").num("$.id");
        assertThat(cards().num("$[0].details.fd.id")).as("the renewed FD").isEqualTo(next);
        send("POST", "/api/investments/fd/" + next + "/close", "{\"receivedPaise\":2600000,\"date\":\"2027-01-20\",\"accountId\":%d}".formatted(account("ICICI")));
        assertThat(cards().<Boolean>get("$[0].details.fdGone")).isTrue();
        send("PUT", "/api/cards/" + id, card(20000, null, null, null));
        assertThat(cards().<Boolean>get("$[0].details.fdGone")).isFalse();
    }
}
