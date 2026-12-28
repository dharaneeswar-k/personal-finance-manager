package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** SIPs in one place, and a bank he adds together with its FD. Today is Sunday, 10 January 2027. */
class SipTest extends ApiTest {
    @BeforeEach
    void money() throws Exception {
        send("PATCH", "/api/accounts/" + account("ICICI"), "{\"openingBalancePaise\":1000000}");
        send("PATCH", "/api/accounts/" + account("slice"), "{\"openingBalancePaise\":100000}");
    }

    private Answer addSip(String fund, long rupees, String next, String bank, String buy) throws Exception {
        return send("POST", "/api/investments", "{\"type\":\"FUND\",\"name\":\"%s\"%s,\"sip\":{\"amountPaise\":%d,\"day\":%d,\"accountId\":%d,\"nextDue\":\"%s\"}}"
                .formatted(fund, buy, rupees * 100, Integer.parseInt(next.substring(8)), account(bank), next));
    }

    private Answer sips() throws Exception {
        return send("GET", "/api/investments/sips", null);
    }

    private Answer fdIn(String bank, long balance, long rupees, String start) throws Exception {
        return send("POST", "/api/investments/fd", "{\"newBank\":{\"name\":\"%s\",\"balancePaise\":%d},\"amountPaise\":%d,\"rate\":7,\"months\":12,\"startDate\":\"%s\"}"
                .formatted(bank, balance * 100, rupees * 100, start));
    }

    @Test
    void aNewSipNeedsNoUnitsAndGrowsMonthByMonth() throws Exception {
        assertThat(sips().num("$.perMonthPaise")).isZero();
        long id = addSip("My index fund", 2500, "2027-01-31", "ICICI", "").num("$.id");
        assertThat(balance("ICICI")).as("nothing is paid yet").isEqualTo(1000000);
        assertThat(sips().num("$.items[0].valuePaise")).isZero();
        assertThat(sips().<Object>get("$.items[0].unitsGuess")).as("no price is known").isNull();
        assertThat(send("GET", "/api/investments/" + id, null).num("$.quantity")).isZero();
        assertThat(send("GET", "/api/investments", null).<String>get("$.comingUp[0].name")).isEqualTo("Monthly SIP");
        assertThat(send("GET", "/api/net-worth", null).num("$.totalPaise")).isEqualTo(1100000);
        assertThat(send("PUT", "/api/investments/" + id + "/quantity", "{\"quantity\":5}").status()).as("there is nothing to split").isEqualTo(400);

        at("2027-01-31", "20:00");
        assertThat(send("GET", "/api/notices", null).<List<String>>get("$[*].title")).contains("Did your SIP go through?");
        assertThat(send("POST", "/api/investments/" + id + "/sip/done", "{\"due\":\"2027-01-31\",\"units\":25}").status()).isEqualTo(200);
        assertThat(balance("ICICI")).isEqualTo(750000);
        assertThat(home().num("$.month.spentPaise")).as("investing is not spending").isZero();
        Answer s = sips();
        assertThat(s.<String>get("$.items[0].nextDue")).as("a short month").isEqualTo("2027-02-28");
        assertThat(s.num("$.items[0].putInPaise")).isEqualTo(250000);
        assertThat(s.num("$.items[0].unitsGuess")).isEqualTo(25);
    }

    @Test
    void allSipsAreInOneListAndTheBankIsChecked() throws Exception {
        String before = ",\"buy\":{\"quantity\":100,\"costPaise\":3000000,\"date\":\"2026-01-05\",\"accountId\":" + account("slice") + "}";
        addSip("Fund B", 3000, "2027-02-05", "ICICI", "");
        addSip("Fund A", 700, "2027-01-12", "slice", before);
        addSip("Fund C", 500, "2027-01-15", "slice", "");
        assertThat(balance("slice")).as("units from before the app take no money again").isEqualTo(100000);
        Answer s = sips();
        assertThat(s.num("$.perMonthPaise")).isEqualTo(420000);
        assertThat(s.<List<String>>get("$.items[*].name")).as("the next one first").containsExactly("Fund A", "Fund C", "Fund B");
        assertThat(s.<List<Integer>>get("$.items[*].needsPaise")).as("₹1,000 is enough for the first, not for both").containsExactly(null, 120000, null);
        assertThat(s.num("$.items[0].putInPaise")).isEqualTo(3000000);
        assertThat(send("GET", "/api/investments", null).<String>get("$.comingUp[0].name")).as("with more than one, the fund is named").isEqualTo("SIP, Fund A");
        assertThat(send("GET", "/api/notices", null).<List<String>>get("$[*].title")).as("not before two days").isEmpty();
        add("EXPENSE", 600, "slice", "Food", "");
        at("2027-01-11", "10:00");
        assertThat(send("GET", "/api/notices", null).<List<String>>get("$[*].body")).containsExactly("slice has ₹400, and ₹700 is needed tomorrow.");
    }

    @Test
    void aFundHasOneSip() throws Exception {
        long id = addSip("Fund A", 700, "2027-01-12", "slice", "").num("$.id");
        Answer again = addSip("fund a", 900, "2027-01-20", "slice", "");
        assertThat(again.status()).isEqualTo(400);
        assertThat(again.<String>get("$.message")).contains("already have a SIP in this fund");
        assertThat(sips().num("$.perMonthPaise")).as("the first one stays").isEqualTo(70000);
        send("DELETE", "/api/investments/" + id + "/sip", null);
        assertThat(sips().<List<Object>>get("$.items")).isEmpty();
        assertThat(send("GET", "/api/investments", null).<List<Object>>get("$.holdings")).as("it never bought anything").isEmpty();
        assertThat(addSip("Fund A", 900, "2027-01-20", "slice", "").status()).as("and can start again").isEqualTo(200);
        assertThat(send("POST", "/api/investments", "{\"type\":\"FUND\",\"name\":\"Fund D\"}").status()).as("neither units nor a SIP").isEqualTo(400);
        assertThat(addSip("Fund E", 900, "2027-01-20", "slice", "").status()).isEqualTo(200);
    }

    @Test
    void afterSellingEverythingARunningSipStays() throws Exception {
        String some = ",\"buy\":{\"quantity\":10,\"costPaise\":50000,\"date\":\"2027-01-09\",\"accountId\":" + account("ICICI") + "}";
        long id = addSip("Fund A", 500, "2027-02-05", "ICICI", some).num("$.id");
        send("POST", "/api/investments/" + id + "/sell", "{\"quantity\":10,\"receivedPaise\":52000,\"date\":\"2027-01-10\",\"accountId\":" + account("ICICI") + "}");
        assertThat(sips().num("$.perMonthPaise")).isEqualTo(50000);
        send("DELETE", "/api/investments/" + id + "/sip", null);
        assertThat(send("GET", "/api/investments", null).<List<Object>>get("$.holdings")).isEmpty();
    }

    @Test
    void sipsCountInDuesAndInWhatIsFree() throws Exception {
        long free = send("GET", "/api/afford", null).num("$.freePaise");
        long id = addSip("Fund A", 700, "2027-01-20", "ICICI", "").num("$.id");
        addSip("Fund B", 900, "2027-02-08", "ICICI", "");
        Answer afford = send("GET", "/api/afford", null);
        assertThat(afford.num("$.sipsPaise")).as("only the one before the month ends").isEqualTo(70000);
        assertThat(afford.num("$.freePaise")).isEqualTo(free - 70000);
        Answer d = send("GET", "/api/dues", null);
        assertThat(d.<List<String>>get("$.items[*].kind")).containsExactly("SIP", "SIP");
        assertThat(d.num("$.items[0].id")).isEqualTo(id);
        assertThat(d.num("$.totalPaise")).isEqualTo(160000);
        at("2027-01-22", "10:00");
        assertThat(send("GET", "/api/dues", null).<List<String>>get("$.items[*].date")).as("the late one is asked about, its money may be gone").containsExactly("2027-02-08", "2027-02-20");
    }

    @Test
    void aBankAddedWithItsFd() throws Exception {
        Answer a = fdIn(" State Bank of India ", 1200, 50000, "2027-01-10");
        assertThat(a.status()).as(a.body()).isEqualTo(200);
        assertThat(a.num("$.addedBank")).isEqualTo(account("State Bank of India"));
        assertThat(balance("State Bank of India")).as("the FD's money was never counted here").isEqualTo(120000);
        Answer inv = send("GET", "/api/investments", null);
        assertThat(inv.<String>get("$.fixedDeposits[0].name")).isEqualTo("State Bank of India FD");
        assertThat(send("GET", "/api/net-worth", null).num("$.totalPaise")).isEqualTo(1000000 + 100000 + 120000 + 5000000);
        send("POST", "/api/investments/fd/" + a.num("$.id") + "/close", "{\"receivedPaise\":5000000,\"date\":\"2027-01-10\",\"accountId\":" + account("State Bank of India") + "}");
        assertThat(balance("State Bank of India")).isEqualTo(5120000);
    }

    @Test
    void aBankHeAlreadyHasIsNotAddedTwice() throws Exception {
        Answer a = fdIn("icici  Bank", 0, 2000, "2027-01-10");
        assertThat(a.<Object>get("$.addedBank")).isNull();
        assertThat(balance("ICICI")).as("this one is counted, so its money leaves").isEqualTo(800000);
        long sbi = fdIn("SBI", 0, 2000, "2027-01-10").num("$.addedBank");
        send("PATCH", "/api/accounts/" + sbi, "{\"active\":false}");
        assertThat(fdIn("sbi bank", 700, 3000, "2027-01-10").num("$.addedBank")).as("so Undo can hide it again").isEqualTo(sbi);
        assertThat(balance("SBI")).as("what he typed, and the FD takes nothing from it").isEqualTo(70000);
        assertThat(home().<List<String>>get("$.accounts.items[*].name")).as("a hidden one comes back").contains("SBI").doesNotHaveDuplicates();
        assertThat(add("EXPENSE", 200, "SBI", "Food", "").status()).isEqualTo(200);
        send("PATCH", "/api/accounts/" + sbi, "{\"active\":false}");
        fdIn("SBI", 900, 3000, "2027-01-10");
        assertThat(balance("SBI")).as("with older entries too").isEqualTo(90000);
        send("PATCH", "/api/accounts/" + sbi, "{\"active\":false}");
        assertThat(send("POST", "/api/investments/fd", "{\"newBank\":{\"name\":\"SBI\"},\"amountPaise\":100000,\"rate\":7,\"months\":12,\"startDate\":\"2027-01-10\"}").status()).isEqualTo(200);
        assertThat(balance("SBI")).as("he left it empty, so it stays").isEqualTo(90000);
        assertThat(fdIn(" ", 0, 2000, "2027-01-10").status()).isEqualTo(400);
        assertThat(send("POST", "/api/investments/fd", "{\"amountPaise\":100,\"rate\":7,\"months\":12,\"startDate\":\"2027-01-10\"}").<String>get("$.message")).isEqualTo("Choose a bank.");
    }
}
