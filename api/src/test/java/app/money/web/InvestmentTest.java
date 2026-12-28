package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

class InvestmentTest extends ApiTest {
    private static final HttpServer AMFI;
    private static volatile String file = "";
    private static volatile int status = 200;

    static {
        try {
            AMFI = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        AMFI.createContext("/", x -> {
            byte[] body = file.getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
            try (var out = x.getResponseBody()) {
                out.write(body);
            }
        });
        AMFI.start();
    }

    @DynamicPropertySource
    static void source(DynamicPropertyRegistry r) {
        r.add("app.prices.amfi-url", () -> "http://127.0.0.1:" + AMFI.getAddress().getPort() + "/");
        r.add("app.prices.amfi-on", () -> true);
    }

    @BeforeEach
    void money() throws Exception {
        status = 200;
        send("PATCH", "/api/accounts/" + account("ICICI"), "{\"openingBalancePaise\":10000000}");
    }

    private Answer inv() throws Exception {
        return send("GET", "/api/investments", null);
    }

    private long fd(String start) throws Exception {
        Answer a = send("POST", "/api/investments/fd", "{\"accountId\":%d,\"amountPaise\":5000000,\"rate\":7,\"months\":12,\"startDate\":\"%s\"}".formatted(account("ICICI"), start));
        assertThat(a.status()).as(a.body()).isEqualTo(200);
        return a.num("$.id");
    }

    private String holding(String type, String name, String code, String quantity, long rupees, String more) {
        return "{\"type\":\"%s\",\"name\":\"%s\",\"code\":\"%s\",\"buy\":{\"quantity\":%s,\"costPaise\":%d,\"date\":\"2027-01-10\",\"accountId\":%d}%s}"
                .formatted(type, name, code, quantity, rupees * 100, account("ICICI"), more);
    }

    @Test
    void anFdIsNotSpending() throws Exception {
        send("PUT", "/api/daily-limit", "{\"amountPaise\":60000}");
        long id = fd("2027-01-10");
        assertThat(balance("ICICI")).isEqualTo(5000000);
        assertThat(home().num("$.today.leftPaise")).isEqualTo(60000);
        assertThat(home().num("$.month.spentPaise")).isZero();
        assertThat(home().<List<String>>get("$.accounts.items[*].name")).doesNotContain("Investments");
        assertThat(balance("ICICI") + inv().num("$.worthPaise")).as("net worth").isEqualTo(10000000);
        send("DELETE", "/api/investments/" + id, null);
        assertThat(balance("ICICI")).isEqualTo(10000000);
        send("POST", "/api/investments/" + id + "/restore", null);
        assertThat(balance("ICICI")).isEqualTo(5000000);
    }

    @Test
    void anFdFromBeforeTheAppDoesNotTakeMoneyAgain() throws Exception {
        fd("2026-06-27");
        assertThat(balance("ICICI")).isEqualTo(10000000);
        at("2026-12-27", "10:00");
        assertThat(inv().num("$.worthPaise")).isEqualTo(5177023);
        assertThat(inv().num("$.fixedDeposits[0].barPercent")).isEqualTo(50);
    }

    @Test
    void anFdMaturesAndComesBack() throws Exception {
        long id = fd("2027-01-10");
        at("2028-01-04", "10:00");
        assertThat(send("GET", "/api/notices", null).<String>get("$[0].title")).isEqualTo("ICICI FD matures in 6 days");
        at("2028-01-10", "10:00");
        assertThat(send("GET", "/api/notices", null).<List<String>>get("$[*].title")).contains("ICICI FD has matured");
        assertThat(inv().<Boolean>get("$.fixedDeposits[0].matured")).isTrue();
        send("PUT", "/api/investments/fd/" + id, "{\"bankMaturityPaise\":5360000}");
        assertThat(inv().num("$.worthPaise")).isEqualTo(5360000);
        send("POST", "/api/investments/fd/" + id + "/close", "{\"receivedPaise\":5360000,\"date\":\"2028-01-10\",\"accountId\":" + account("ICICI") + "}");
        assertThat(balance("ICICI")).isEqualTo(10360000);
        assertThat(home().num("$.month.incomePaise")).as("only the interest is income").isEqualTo(360000);
        assertThat(inv().num("$.worthPaise")).isZero();
    }

    @Test
    void renewPayoutAndEarlyRenew() throws Exception {
        long id = fd("2027-01-10");
        String renew = "{\"amountPaise\":5359295,\"rate\":6.5,\"months\":12}";
        assertThat(send("POST", "/api/investments/fd/" + id + "/renew", renew).status()).isEqualTo(400);
        send("PUT", "/api/investments/fd/" + id, "{\"interestPaidOut\":true}");
        at("2027-08-10", "10:00");
        assertThat(inv().num("$.worthPaise")).isEqualTo(5000000);
        at("2028-01-12", "10:00");
        send("POST", "/api/investments/fd/" + id + "/renew", renew);
        assertThat(inv().<String>get("$.fixedDeposits[0].startDate")).isEqualTo("2028-01-10");
        assertThat(balance("ICICI")).isEqualTo(5000000);
    }

    @Test
    void stocksBuySellSplitAndLoss() throws Exception {
        long id = send("POST", "/api/investments", holding("STOCK", "Company A", "compa", "10", 12000, "")).num("$.id");
        assertThat(send("POST", "/api/investments", holding("STOCK", "Company A", "COMPA", "5", 9000, "")).num("$.id")).isEqualTo(id);
        assertThat(inv().<String>get("$.holdings[0].detail")).isEqualTo("15 shares, bought at ₹1,400");
        send("PUT", "/api/investments/" + id + "/price", "{\"price\":1000}");
        assertThat(inv().num("$.profitPaise")).as("a loss").isEqualTo(1500000 - 2100000);
        String sell = "{\"quantity\":%s,\"receivedPaise\":1200000,\"date\":\"2027-01-10\",\"accountId\":" + account("ICICI") + "}";
        assertThat(send("POST", "/api/investments/" + id + "/sell", sell.formatted("16")).status()).isEqualTo(400);
        assertThat(send("POST", "/api/investments/" + id + "/sell", sell.formatted("12")).num("$.profitPaise")).isEqualTo(1200000 - 1200000 - 360000);
        assertThat(home().num("$.month.incomePaise")).isZero();
        assertThat(balance("ICICI")).isEqualTo(10000000 - 2100000 + 1200000);
        send("PUT", "/api/investments/" + id + "/quantity", "{\"quantity\":6}");
        Answer d = send("GET", "/api/investments/" + id, null);
        assertThat(d.num("$.holding.putInPaise")).isEqualTo(540000);
        assertThat(d.num("$.holding.valuePaise")).as("a split alone changes no value").isEqualTo(300000);
        assertThat(send("POST", "/api/investments/" + id + "/sell", sell.formatted("6")).status()).isEqualTo(200);
        assertThat(inv().<List<Object>>get("$.holdings")).isEmpty();
    }

    @Test
    void fundPricesAndASip() throws Exception {
        file = "100001;-;-;Sample Index Fund - Direct - Growth;200.00;08-Jan-2027\n100002;-;-;Closed Fund;9;01-Mar-2026\n";
        assertThat(send("POST", "/api/prices/refresh", null).<Boolean>get("$.ok")).isTrue();
        assertThat(send("GET", "/api/funds/search?q=index%20direct", null).<List<Object>>get("$")).hasSize(1);
        assertThat(send("GET", "/api/funds/search?q=closed", null).<List<Object>>get("$")).isEmpty();
        assertThat(send("GET", "/api/funds/search?q=%25", null).<List<Object>>get("$")).isEmpty();
        long id = send("POST", "/api/investments", holding("FUND", "Sample Index Fund - Direct - Growth", "100001", "100", 25000,
                ",\"sip\":{\"amountPaise\":250000,\"day\":31,\"accountId\":" + account("ICICI") + ",\"nextDue\":\"2027-01-31\"}")).num("$.id");
        Answer o = inv();
        assertThat(o.num("$.worthPaise")).isEqualTo(2000000);
        assertThat(o.<String>get("$.pricesFrom")).isEqualTo("2027-01-08");
        assertThat(o.<String>get("$.holdings[0].detail")).isEqualTo("Monthly SIP");
        assertThat(o.num("$.comingUp[0].inDays")).isEqualTo(21);

        at("2027-01-31", "23:00");
        assertThat(send("GET", "/api/investments/" + id, null).<Double>get("$.sip.unitsGuess")).isEqualTo(12.5);
        assertThat(send("GET", "/api/investments/" + id, null).<Boolean>get("$.priceOld")).isTrue();
        String done = "{\"due\":\"2027-01-31\",\"units\":12.5}";
        assertThat(send("POST", "/api/investments/" + id + "/sip/done", done).status()).isEqualTo(200);
        assertThat(send("POST", "/api/investments/" + id + "/sip/done", done).status()).as("a double tap").isEqualTo(400);
        assertThat(inv().<String>get("$.comingUp[0].date")).isEqualTo("2027-02-28");

        for (String broken : List.of("", "<html>down</html>")) {
            file = broken;
            assertThat(send("POST", "/api/prices/refresh", null).<Boolean>get("$.ok")).isFalse();
        }
        status = 503;
        assertThat(send("POST", "/api/prices/refresh", null).<Boolean>get("$.ok")).isFalse();
        assertThat(inv().<String>get("$.pricesFrom")).as("the last price stays").isEqualTo("2027-01-08");

        status = 200;
        file = "100001;-;-;Sample Index Fund - Direct - Growth;20.00;29-Jan-2027\n";
        send("POST", "/api/prices/refresh", null);
        assertThat(inv().num("$.worthPaise")).as("a strange jump waits for him").isEqualTo(2250000);
        send("POST", "/api/prices/" + inv().num("$.priceQuestions[0].id") + "/answer", "{\"right\":true}");
        assertThat(inv().num("$.worthPaise")).isEqualTo(225000);
    }

    @Test
    void aBankSmsForAnInvestmentIsNotCountedTwice() throws Exception {
        long txn = add("EXPENSE", 12000, "ICICI", "Other", "").num("$.id");
        assertThat(send("POST", "/api/transactions/link-transfer", "{\"id\":" + txn + ",\"otherAccountId\":" + account("Investments") + "}").status()).isEqualTo(200);
        assertThat(inv().num("$.notPlacedPaise")).isEqualTo(1200000);
        send("POST", "/api/investments", holding("STOCK", "Company A", "A", "10", 12000, ""));
        assertThat(balance("ICICI")).isEqualTo(10000000 - 1200000);
        assertThat(inv().num("$.notPlacedPaise")).isZero();
        send("POST", "/api/investments", holding("GOLD", "Gold", "", "2", 20000, ",\"purity\":22"));
        assertThat(inv().<String>get("$.holdings[1].detail")).isEqualTo("2 grams, 22 carat");
    }

    /** Four gold funds that all moved from 100 to nav, and what must not be read as one. */
    private void goldFile(String day, String nav) {
        StringBuilder out = new StringBuilder("Scheme Code;ISIN Div Payout/ ISIN Growth;ISIN Div Reinvestment;Scheme Name;Plan;Option;Net Asset Value;Date\n");
        List<String> names = List.of("Sample Gold ETF;;", "Example ETF Gold BeES;;", "Other Gold Exchange Traded Fund;;", "Fourth Gold ETF;;",
                "Sample Gold ETF Fund of Fund;Direct Plan;Growth", "Sample Gold and Silver ETF;;", "Sample Silver ETF;;", "Sample Gold ETF FOF;Regular Plan;Growth");
        for (int i = 0; i < names.size(); i++) out.append("%d;-;-;%s;%s;%s\n".formatted(200001 + i, names.get(i), i < 4 ? nav : "500", day));
        file = out.toString();
    }

    private Answer refreshed(String day, String nav, String clock) throws Exception {
        at(clock, "23:00");
        goldFile(day, nav);
        assertThat(send("POST", "/api/prices/refresh", null).<Boolean>get("$.ok")).isTrue();
        return inv();
    }

    @Test
    void goldMovesWithTheGoldFunds() throws Exception {
        refreshed("08-Jan-2027", "100", "2027-01-09");
        at("2027-01-10", "10:00"); // a Sunday
        long id = send("POST", "/api/investments", holding("GOLD", "Gold", "", "10", 110000, ",\"purity\":22,\"priceToday\":10000")).num("$.id");
        assertThat(inv().num("$.worthPaise")).as("today's shop price, not what he paid with making charges").isEqualTo(10000000);
        assertThat(inv().<List<Object>>get("$.gold[*].day")).containsOnlyNulls();
        assertThat(send("GET", "/api/investments/" + id, null).<Boolean>get("$.gold.follows")).isTrue();

        Answer up = refreshed("11-Jan-2027", "102.5", "2027-01-11");
        assertThat(up.num("$.worthPaise")).isEqualTo(10250000);
        assertThat(up.num("$.gold[0].gramPaise")).isEqualTo(1025000);
        assertThat(up.<String>get("$.gold[0].day.from")).isEqualTo("2027-01-08");
        assertThat(up.num("$.gold[0].day.gramPaise")).isEqualTo(25000);
        assertThat(up.num("$.gold[0].day.worthPaise")).isEqualTo(250000);
        Answer d = send("GET", "/api/investments/" + id, null);
        assertThat(d.<Double>get("$.gold.percent")).isEqualTo(2.5);
        assertThat(d.num("$.gold.funds")).as("silver and funds of funds are not read").isEqualTo(4);
        assertThat(d.<Boolean>get("$.priceTyped")).isFalse();
        assertThat(d.<List<Object>>get("$.gold.line")).hasSize(2);
        assertThat(send("GET", "/api/net-worth", null).num("$.investmentsPaise")).isEqualTo(10250000);
        assertThat(notices()).contains("Gold went up 2.5% in a day", "1 gram is about ₹10,250 now. Your gold is worth ₹2,500 more.");

        assertThat(refreshed("12-Jan-2027", "101", "2027-01-12").num("$.worthPaise")).as("1% above the typed price").isEqualTo(10100000);
        assertThat(notices()).as("a small move is not news").doesNotContain("Gold went down");
        send("PUT", "/api/investments/" + id + "/price", "{\"price\":10500}");
        assertThat(inv().num("$.worthPaise")).as("the shop price he types wins").isEqualTo(10500000);
        Answer down = refreshed("13-Jan-2027", "97.97", "2027-01-13");
        assertThat(down.num("$.worthPaise")).as("3% down from what he typed").isEqualTo(10185000);
        assertThat(notices()).contains("Gold went down 3% in a day");
        status = 503;
        at("2027-01-14", "23:00");
        send("POST", "/api/prices/refresh", null);
        assertThat(inv().num("$.worthPaise")).as("no new file: the last price stays").isEqualTo(10185000);
        at("2027-01-25", "10:00");
        assertThat(send("GET", "/api/investments/" + id, null).<Boolean>get("$.priceOld")).isTrue();
    }

    @Test
    void oldGoldWaitsForTodaysPrice() throws Exception {
        refreshed("08-Jan-2027", "100", "2027-01-09");
        refreshed("11-Jan-2027", "101", "2027-01-11");
        long id = send("POST", "/api/investments", holding("GOLD", "Gold", "", "2", 12000, ",\"purity\":24").replace("2027-01-10", "2023-05-04")).num("$.id");
        assertThat(inv().num("$.worthPaise")).isEqualTo(1200000);
        assertThat(send("GET", "/api/investments/" + id, null).<Boolean>get("$.gold.follows")).isFalse();
        assertThat(inv().<List<Boolean>>get("$.gold[*].follows")).containsExactly(false);
        send("PUT", "/api/investments/" + id + "/price", "{\"price\":12000}");
        Answer d = send("GET", "/api/investments/" + id, null);
        assertThat(d.<Boolean>get("$.gold.follows")).isTrue();
        assertThat(d.num("$.gold.moves[0].gramPaise")).as("12000 - 12000 / 1.01").isEqualTo(11881);
        assertThat(refreshed("12-Jan-2027", "102.01", "2027-01-12").num("$.worthPaise")).isEqualTo(2424000);
    }

    private String notices() throws Exception {
        return send("GET", "/api/notices", null).body();
    }
}
