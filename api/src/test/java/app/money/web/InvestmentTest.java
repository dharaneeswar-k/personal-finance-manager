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
}
