package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class TransactionsTest extends ApiTest {

    @Test
    void teaInCashChangesEverythingAndUndoPutsItBack() throws Exception {
        send("PUT", "/api/daily-limit", "{\"amountPaise\":60000}");
        long id = add("EXPENSE", 15, "Cash", "Food", ",\"note\":\"Tea\"").num("$.id");
        Answer h = home();
        assertThat(h.num("$.today.leftPaise")).isEqualTo(58500);
        assertThat(h.num("$.month.spentPaise")).isEqualTo(1500);
        assertThat(balance("Cash")).isEqualTo(-1500);
        assertThat(h.<String>get("$.recent[0].name")).isEqualTo("Tea");
        assertThat(h.<String>get("$.recent[0].account")).isEqualTo("cash");
        assertThat(send("DELETE", "/api/transactions/" + id, null).status()).isEqualTo(200);
        h = home();
        assertThat(h.num("$.today.leftPaise")).isEqualTo(60000);
        assertThat(balance("Cash")).isZero();
        assertThat(h.<List<?>>get("$.recent")).isEmpty();
        send("POST", "/api/transactions/" + id + "/restore", null);
        assertThat(balance("Cash")).isEqualTo(-1500);
    }

    @Test
    void transferIsNeitherSpendingNorIncomeAndIsOneLine() throws Exception {
        long id = add("TRANSFER_OUT", 500, "ICICI", null, ",\"toAccountId\":" + account("Cash")).num("$.id");
        assertThat(balance("ICICI")).isEqualTo(-50000);
        assertThat(balance("Cash")).isEqualTo(50000);
        Answer h = home();
        assertThat(h.num("$.month.spentPaise")).isZero();
        assertThat(h.num("$.month.incomePaise")).isZero();
        assertThat(h.num("$.accounts.totalPaise")).isZero();
        assertThat(h.<List<?>>get("$.recent")).hasSize(1);
        send("PATCH", "/api/transactions/" + id, "{\"amountPaise\":20000}");
        assertThat(balance("Cash")).isEqualTo(20000);
        send("DELETE", "/api/transactions/" + id, null);
        assertThat(balance("ICICI")).isZero();
        assertThat(balance("Cash")).isZero();
        assertThat(add("TRANSFER_OUT", 5, "Cash", null, ",\"toAccountId\":" + account("Cash")).status()).isEqualTo(400);
    }

    @Test
    void linkedRefundCorrectsThePurchaseMonth() throws Exception {
        long bought = add("EXPENSE", 1000, "ICICI", "Shopping", ",\"date\":\"2026-12-20\"").num("$.id");
        String link = ",\"refundOf\":" + bought;
        assertThat(add("REFUND", 1500, "ICICI", null, link).status()).isEqualTo(400);
        assertThat(add("REFUND", 400, "ICICI", null, link).status()).isEqualTo(200);
        assertThat(add("REFUND", 700, "ICICI", null, link).status()).isEqualTo(400);
        assertThat(home().num("$.month.spentPaise")).isZero();
        assertThat(home().num("$.month.incomePaise")).isZero();
        at("2026-12-31", "10:00");
        assertThat(home().num("$.month.spentPaise")).isEqualTo(60000);
        at("2027-01-10", "10:00");
        add("REFUND", 50, "ICICI", "Food", "");
        assertThat(home().num("$.month.spentPaise")).isEqualTo(-5000);
    }

    @Test
    void splitCountsEachPartAndMustAddUp() throws Exception {
        send("PUT", "/api/daily-limit", "{\"amountPaise\":60000}");
        long id = add("EXPENSE", 500, "slice", "Food", "").num("$.id");
        long food = category("Food"), bills = category("Bills");
        String url = "/api/transactions/" + id + "/split";
        String parts = "{\"parts\":[{\"categoryId\":%d,\"amountPaise\":%d},{\"categoryId\":%d,\"amountPaise\":%d}]}";
        assertThat(send("POST", url, parts.formatted(food, 10000, bills, 30000)).status()).isEqualTo(400);
        assertThat(send("POST", url, parts.formatted(food, 10000, bills, 40000)).status()).isEqualTo(200);
        assertThat(home().num("$.today.spentPaise")).as("Bills is not in the daily limit").isEqualTo(10000);
        assertThat(home().num("$.month.spentPaise")).isEqualTo(50000);
        assertThat(send("PATCH", "/api/transactions/" + id, "{\"amountPaise\":100}").status()).isEqualTo(400);
        assertThat(send("GET", "/api/transactions?categoryId=" + bills, null).<List<?>>get("$.days")).hasSize(1);
        send("POST", url, "{\"parts\":[]}");
        assertThat(home().num("$.today.spentPaise")).isEqualTo(50000);
    }

    @Test
    void markAsTransferBothWays() throws Exception {
        long out = add("EXPENSE", 300, "ICICI", "Other", "").num("$.id");
        long in = add("INCOME", 300, "slice", "Salary", "").num("$.id");
        assertThat(send("POST", "/api/transactions/link-transfer", "{\"outId\":%d,\"inId\":%d}".formatted(out, in)).status()).isEqualTo(200);
        long atm = add("EXPENSE", 200, "ICICI", "Other", "").num("$.id");
        send("POST", "/api/transactions/link-transfer", "{\"id\":%d,\"otherAccountId\":%d}".formatted(atm, account("Cash")));
        assertThat(home().num("$.month.spentPaise")).isZero();
        assertThat(home().num("$.month.incomePaise")).isZero();
        assertThat(balance("ICICI")).isEqualTo(-50000);
        assertThat(balance("Cash")).isEqualTo(20000);
    }

    @Test
    void theSameSendTwiceIsSavedOnce() throws Exception {
        long a = add("EXPENSE", 15, "Cash", "Food", ",\"clientKey\":\"k1\"").num("$.id");
        long b = add("EXPENSE", 15, "Cash", "Food", ",\"clientKey\":\"k1\"").num("$.id");
        assertThat(a).isEqualTo(b);
        assertThat(balance("Cash")).isEqualTo(-1500);
        add("EXPENSE", 15, "Cash", "Food", ",\"clientKey\":\"k2\"");
        assertThat(balance("Cash")).as("two teas are normal").isEqualTo(-3000);
    }

    @Test
    void historySearchAndFilters() throws Exception {
        add("EXPENSE", 250, "slice", "Food", ",\"merchant\":\"Swiggy\"");
        add("EXPENSE", 185, "ICICI", "Travel", ",\"note\":\"100% metro\",\"date\":\"2027-01-08\"");
        add("INCOME", 40, "slice", "Cashback", "");
        assertThat(send("GET", "/api/transactions", null).<List<?>>get("$.days")).hasSize(2);
        assertThat(send("GET", "/api/transactions", null).num("$.days[0].spentPaise")).isEqualTo(25000);
        for (String q : List.of("q=swig", "q=250", "q=100%25", "direction=in", "from=2027-01-09&q=food", "to=2027-01-08", "accountId=" + account("ICICI"))) {
            Answer a = send("GET", "/api/transactions?" + q, null);
            assertThat(a.<List<?>>get("$.days[*].items[*]")).as(q).hasSize(1);
        }
        assertThat(send("GET", "/api/transactions?q=nothing", null).<List<?>>get("$.days")).isEmpty();
    }

    @Test
    void historyPagesAreWholeDays() throws Exception {
        for (int d = 1; d <= 25; d++) add("EXPENSE", d, "Cash", "Food", ",\"date\":\"2026-12-%02d\"".formatted(d));
        Answer first = send("GET", "/api/transactions", null);
        assertThat(first.<List<?>>get("$.days")).hasSize(20);
        Answer second = send("GET", "/api/transactions?before=" + first.get("$.next"), null);
        assertThat(second.<List<?>>get("$.days")).hasSize(5);
        assertThat(second.<Object>get("$.next")).isNull();
    }

    @Test
    void badInputIsRefusedInPlainWords() throws Exception {
        assertThat(add("EXPENSE", 0, "Cash", "Food", "").<String>get("$.message")).isEqualTo("Type an amount above ₹0.");
        assertThat(add("EXPENSE", 5, "Cash", null, "").<String>get("$.message")).isEqualTo("Choose a category.");
        assertThat(add("EXPENSE", 5, "Cash", "Salary", "").status()).isEqualTo(404);
        assertThat(add("EXPENSE", 5, "Cash", "Food", ",\"date\":\"2027-01-11\"").<String>get("$.code")).isEqualTo("FUTURE");
        assertThat(send("POST", "/api/transactions", "{\"type\":\"NOPE\"}").<String>get("$.code")).isEqualTo("INVALID");
        assertThat(send("GET", "/api/nothing", null).status()).isEqualTo(404);
    }
}
