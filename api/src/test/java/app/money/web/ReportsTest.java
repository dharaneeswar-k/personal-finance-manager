package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import app.money.report.NetWorth;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;

class ReportsTest extends ApiTest {
    @Autowired NetWorth netWorth;

    private Answer importing(String step, byte[] file, String... params) throws Exception {
        var req = multipart("/api/import/" + step).file(new MockMultipartFile("file", "x", null, file)).with(user("ravi"))
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
        for (int i = 0; i < params.length; i += 2) req.param(params[i], params[i + 1]);
        var res = mvc.perform(req).andReturn().getResponse();
        return new Answer(res.getStatus(), res.getContentAsString(StandardCharsets.UTF_8));
    }

    private Answer importing(String step, String text, String... params) throws Exception {
        return importing(step, text.getBytes(StandardCharsets.UTF_8), params);
    }

    private Answer report(String period, String date) throws Exception {
        return send("GET", "/api/reports?period=" + period + "&date=" + date, null);
    }

    /** A bit of everything, over two months. */
    private void aLife() throws Exception {
        at("2027-02-10", "18:00");
        add("INCOME", 40000, "ICICI", "Salary", ",\"date\":\"2027-01-31\"");
        add("INCOME", 41000, "ICICI", "Salary", ",\"date\":\"2027-02-01\"");
        add("EXPENSE", 300, "Cash", "Food", ",\"date\":\"2027-01-15\",\"merchant\":\"Saravana Bhavan\"");
        long shoes = add("EXPENSE", 2000, "ICICI", "Shopping", ",\"date\":\"2027-02-03\",\"merchant\":\"Shoe shop\"").num("$.id");
        add("REFUND", 500, "ICICI", null, ",\"refundOf\":" + shoes);
        long mart = add("EXPENSE", 1000, "Union Bank", "Food", ",\"date\":\"2027-02-05\",\"merchant\":\"Mart\",\"note\":\"weekly, big\"").num("$.id");
        send("POST", "/api/transactions/" + mart + "/split", "{\"parts\":[{\"categoryId\":%d,\"amountPaise\":70000},{\"categoryId\":%d,\"amountPaise\":30000}]}".formatted(category("Food"), category("Health")));
        add("TRANSFER_OUT", 5000, "ICICI", null, ",\"toAccountId\":" + account("Cash"));
        add("EXPENSE", 15, "Cash", "Food", "");
        add("EXPENSE", 15, "Cash", "Food", "");
        long friend = send("POST", "/api/people", "{\"name\":\"Kumar\"}").num("$.id");
        send("POST", "/api/people/" + friend + "/entries", "{\"type\":\"LENT\",\"amountPaise\":100000,\"accountId\":%d}".formatted(account("Cash")));
    }

    private List<Long> totals() throws Exception {
        Answer feb = report("MONTH", "2027-02-10"), jan = report("MONTH", "2027-01-10");
        return List.of(feb.num("$.incomePaise"), feb.num("$.spentPaise"), jan.num("$.incomePaise"), jan.num("$.spentPaise"),
                balance("ICICI"), balance("Cash"), balance("Union Bank"), feb.num("$.netWorth.owedToMePaise"));
    }

    @Test
    void reportTotalsEqualTheEntries() throws Exception {
        aLife();
        Answer m = report("MONTH", "2027-02-10");
        assertThat(m.num("$.incomePaise")).isEqualTo(4100000);
        assertThat(m.num("$.spentPaise")).as("2,000 - 500 + 1,000 + 15 + 15").isEqualTo(253000);
        assertThat(m.num("$.spentPaise")).isEqualTo(home().num("$.month.spentPaise"));
        assertThat(m.num("$.savedPercent")).isEqualTo(94);
        for (String part : List.of("categories", "bars", "sources")) {
            String amount = part.equals("bars") ? "spentPaise" : "amountPaise";
            long sum = m.<List<Number>>get("$." + part + "[*]." + amount).stream().mapToLong(Number::longValue).sum();
            assertThat(sum).as(part).isEqualTo(part.equals("sources") ? 4100000 : 253000);
        }
        assertThat(m.<List<String>>get("$.categories[*].name")).containsExactly("Shopping", "Food", "Health");
        assertThat(m.<List<String>>get("$.shops[*].name")).containsExactly("Shoe shop", "Mart");
        assertThat(m.num("$.shops[0].amountPaise")).as("less its refund").isEqualTo(150000);
        assertThat(m.num("$.beforeSpentPaise")).as("January up to the 10th, not all of it").isZero();
        assertThat(m.<Object>get("$.after")).isNull();
        assertThat(report("YEAR", "2027-02-10").num("$.spentPaise")).isEqualTo(283000);
        assertThat(report("YEAR", "2027-02-10").<List<Object>>get("$.bars")).hasSize(12);
        assertThat(report("WEEK", "2027-02-03").<List<Object>>get("$.bars")).hasSize(7);
        assertThat(report("WEEK", "2027-02-03").num("$.spentPaise")).isEqualTo(250000);
        long all = balance("ICICI") + balance("Cash") + balance("Union Bank") + 100000;
        assertThat(m.num("$.netWorth.totalPaise")).isEqualTo(all);
    }

    @Test
    void theNetWorthLineHasOnePointAMonth() throws Exception {
        add("INCOME", 1000, "Cash", "Salary", "");
        netWorth.saveToday();
        at("2027-01-31", "23:55");
        add("INCOME", 1000, "Cash", "Salary", "");
        netWorth.saveToday();
        at("2027-02-02", "10:00");
        assertThat(report("MONTH", "2027-02-02").<List<Number>>get("$.netWorth.line[*].amountPaise")).extracting(Number::longValue).containsExactly(200000L, 200000L);
    }

    @Test
    void exportThenImportGivesTheSameTotals() throws Exception {
        aLife();
        List<Long> before = totals();
        for (String ending : List.of("csv", "xlsx")) {
            var res = mvc.perform(get("/api/export." + ending).with(user("ravi"))).andReturn().getResponse();
            assertThat(res.getHeader("Content-Disposition")).contains("money-2027-02-10." + ending);
            byte[] file = res.getContentAsByteArray();
            assertThat(importing("preview", file).<List<String>>get("$.lines[*].state")).as("all of it is here").hasSize(10).containsOnly("SAME");
            at("2027-02-10", "18:00");
            send("POST", "/api/test/reset", null);
            assertThat(totals()).isNotEqualTo(before);
            assertThat(importing("confirm", file).num("$.saved")).as(ending).isEqualTo(10);
            assertThat(totals()).as(ending).isEqualTo(before);
            assertThat(importing("confirm", file).num("$.saved")).as("twice adds nothing").isZero();
            assertThat(totals()).isEqualTo(before);
        }
    }

    @Test
    void hisSheetIsShownFirstAndSavedOnce() throws Exception {
        add("EXPENSE", 15, "Cash", "Food", ",\"note\":\"typed by hand\"");
        String sheet = "Date,Amount,Category,Account,Note\n10/01/2027,15,Food,Cash,Tea\n10/01/2027,15,Food,Cash,Tea\n09/01/2027,200,Pets,icici bank,Dog food\n"
                + "08/01/2027,900,Freelance,Union,Logo\n11/01/2027,5,Food,Cash,tomorrow\n01/01/2027,50,Food,Paytm,\n";
        Answer p = importing("preview", sheet);
        assertThat(p.<List<String>>get("$.lines[*].state")).containsExactly("MAYBE", "NEW", "NEW", "NEW", "PROBLEM", "PROBLEM");
        assertThat(p.num("$.newInPaise")).as("Freelance is a source of income").isEqualTo(90000);
        assertThat(home().<List<Object>>get("$.recent")).as("a preview saves nothing").hasSize(1);
        Answer saved = importing("confirm", sheet, "leaveOut", "3");
        assertThat(saved.num("$.saved")).as("second tea, dog food, freelance, less row 3").isEqualTo(2);
        assertThat(saved.num("$.toCheck")).isEqualTo(1);
        assertThat(importing("confirm", sheet, "leaveOut", "3").num("$.saved")).isZero();
        assertThat(importing("confirm", sheet, "alsoTake", "2").num("$.saved")).as("he says both are real: the one he took and row 3").isEqualTo(2);
        send("POST", "/api/import/undo", "{\"ids\":" + saved.get("$.ids") + "}");
        assertThat(importing("preview", sheet).<List<String>>get("$.lines[*].state")).contains("NEW");
    }

    @Test
    void aStatementMeetsTheSms() throws Exception {
        send("PATCH", "/api/accounts/" + account("ICICI"), "{\"openingBalancePaise\":1000000}");
        String statement = "Txn Date,Narration,Ref No,Debit,Credit\n02/01/2027,SWIGGY,700100200301,250.00,\n03/01/2027,SOMEONE,700100200302,,100.00\n03/01/2027,BANK CHARGE,700100200302,5.90,\n03/01/2027,CHARGE GST,700100200301,1.10,\n";
        assertThat(importing("preview", statement).<Boolean>get("$.needsAccount")).isTrue();
        String id = Long.toString(account("ICICI"));
        Answer saved = importing("confirm", statement, "accountId", id);
        assertThat(saved.num("$.saved")).isEqualTo(4);
        assertThat(saved.num("$.toCheck")).as("Swiggy is known").isEqualTo(3);
        assertThat(balance("ICICI")).as("he typed this balance after those days").isEqualTo(1000000);
        send("POST", "/api/import/undo", "{\"ids\":" + saved.get("$.ids") + "}");
        assertThat(balance("ICICI")).isEqualTo(1000000);
        assertThat(importing("confirm", statement, "accountId", id).num("$.saved")).isEqualTo(4);
    }

    @Test
    void theSameTransferInTwoStatementsIsLinked() throws Exception {
        importing("confirm", "Date,Narration,Ref No,Debit,Credit\n02/01/2027,TO ME,700100200400,900,\n", "accountId", Long.toString(account("ICICI")));
        importing("confirm", "Date,Narration,Ref No,Debit,Credit\n02/01/2027,FROM ME,700100200400,,900\n", "accountId", Long.toString(account("Union Bank")));
        assertThat(report("MONTH", "2027-01-10").num("$.spentPaise")).isZero();
        assertThat(report("MONTH", "2027-01-10").num("$.incomePaise")).isZero();
    }

    @Test
    void wordsForFilesThatCannotBeRead() throws Exception {
        assertThat(importing("preview", "%PDF-1.7 x").<String>get("$.message")).contains("CSV and .xlsx");
        assertThat(importing("preview", "PK\u0003\u0004 broken").<String>get("$.code")).isEqualTo("UNREADABLE");
        assertThat(importing("preview", "hello").<String>get("$.code")).isEqualTo("NO_HEADINGS");
        assertThat(importing("preview", "").<String>get("$.code")).isEqualTo("EMPTY");
    }
}
