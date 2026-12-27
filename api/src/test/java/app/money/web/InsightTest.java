package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** The backend's side of the Python service, with a stand-in for it. Python has its own tests in ml/tests. */
class InsightTest extends ApiTest {
    private static final Map<String, String> ANSWERS = new ConcurrentHashMap<>(Map.of("/health", "{\"status\":\"UP\",\"model\":\"m1\"}"));
    private static final Map<String, String> ASKED = new ConcurrentHashMap<>();
    private static final HttpServer PYTHON = start();

    private static HttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/", x -> {
                String path = x.getRequestURI().getPath();
                ASKED.put(path, new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] body = ANSWERS.getOrDefault(path, "{}").getBytes(StandardCharsets.UTF_8);
                x.sendResponseHeaders(200, body.length);
                x.getResponseBody().write(body);
                x.close();
            });
            server.start();
            return server;
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void python(DynamicPropertyRegistry registry) {
        registry.add("app.ml.url", () -> "http://127.0.0.1:" + PYTHON.getAddress().getPort());
    }

    @Test
    void aSureModelSortsAShopNoRuleKnows() throws Exception {
        String token = send("POST", "/api/sms/token", null).get("$.token");
        ANSWERS.put("/categorise", "{\"category\":\"Food\",\"probability\":0.93,\"model\":\"m1\"}");
        assertThat(sms(token, "MADEUP MESS", "700100200511")).isEqualTo("saved");
        assertThat(db.sql("select c.name from txn t join category c on c.id = t.category_id").query(String.class).single()).isEqualTo("Food");
        assertThat(ASKED.get("/categorise")).contains("\"amountPaise\":25000", "\"account\":\"ICICI\"");
        ANSWERS.put("/categorise", "{\"category\":null,\"probability\":null,\"model\":null}");
        assertThat(sms(token, "OTHER PLACE", "700100200512")).as("not sure: ask him").isEqualTo("to-check");
    }

    /** A made-up payment in the wording of the tested ICICI format. */
    private String sms(String token, String shop, String ref) throws Exception {
        String text = "ICICI Bank: Account XXX123 is debited for Rs 250.00 on 09-Jan-27 at 10:11:12 for payment to " + shop + " via UPI App. UPI Ref. No.: " + ref;
        var res = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/ingest/sms").header("Authorization", "Bearer " + token)
                .contentType("application/json").content("{\"text\":\"" + text + "\"}")).andReturn().getResponse();
        return res.getContentAsString().replaceAll("[^a-z-]", "");
    }

    @Test
    void theForecastSendsEveryDayAndTheBills() throws Exception {
        at("2027-02-10", "10:00");
        add("EXPENSE", 100, "Cash", "Food", ",\"date\":\"2027-02-07\"");
        add("EXPENSE", 900, "Cash", "Gym", "");
        send("POST", "/api/bills", "{\"name\":\"Rent\",\"amountPaise\":800000,\"categoryId\":%d,\"accountId\":%d,\"repeats\":\"MONTHLY\",\"nextDue\":\"2027-02-28\",\"remindDays\":3}".formatted(category("Bills"), account("ICICI")));
        ANSWERS.put("/forecast", "{\"ready\":false,\"weeksNeeded\":6}");
        assertThat(send("GET", "/api/insights/forecast", null).<String>get("$.state")).isEqualTo("WAIT");
        assertThat(ASKED.get("/forecast")).contains("\"spentPaise\":100000", "\"billsDuePaise\":800000", "\"2027-02-07\":10000,\"2027-02-08\":0,\"2027-02-09\":0}").doesNotContain("\"2027-02-10\":");
        ANSWERS.put("/forecast", "{\"ready\":true,\"lowPaise\":1,\"usualPaise\":2,\"highPaise\":3}");
        assertThat(send("GET", "/api/insights/forecast", null).num("$.highPaise")).isEqualTo(3);
    }

    @Test
    void unusualSpendingIsAskedOnceADay() throws Exception {
        ANSWERS.put("/unusual", "{\"unusual\":true}");
        add("EXPENSE", 400, "Cash", "Shopping", "");
        assertThat(send("GET", "/api/notices", null).<List<Object>>get("$")).as("₹500 and below is fine").isEmpty();
        long id = add("EXPENSE", 2400, "Cash", "Shopping", ",\"merchant\":\"Shoe shop\"").num("$.id");
        add("EXPENSE", 2000, "Cash", "Shopping", "");
        Answer n = send("GET", "/api/notices", null);
        assertThat(n.<List<String>>get("$[*].title")).containsExactly("₹2,400 at Shopping is more than usual");
        assertThat(n.<String>get("$[0].body")).isEqualTo("Shoe shop. Is this right?");
        assertThat(n.<String>get("$[0].link")).isEqualTo("/entry/" + id);
        assertThat(send("GET", "/api/notices", null).<List<Object>>get("$")).hasSize(1);
        assertThat(send("GET", "/api/insights/learning", null).num("$.checked")).isEqualTo(1);
    }

    @Test
    void whatIsFreeByHand() throws Exception {
        at("2027-01-05", "10:00");
        send("PATCH", "/api/accounts/" + account("ICICI"), "{\"openingBalancePaise\":5000000}");
        assertThat(send("GET", "/api/afford", null).num("$.freePaise")).as("no plans yet").isEqualTo(5000000);
        send("PUT", "/api/daily-limit", "{\"amountPaise\":60000}");
        at("2027-01-06", "10:00");
        add("EXPENSE", 200, "Cash", "Food", "");
        String bill = "{\"name\":\"%s\",\"amountPaise\":%d,\"categoryId\":%d,\"accountId\":%d,\"repeats\":\"MONTHLY\",\"nextDue\":\"%s\",\"remindDays\":3}";
        send("POST", "/api/bills", bill.formatted("Rent", 800000, category("Bills"), account("ICICI"), "2027-01-10"));
        send("POST", "/api/bills", bill.formatted("After salary", 100000, category("Bills"), account("ICICI"), "2027-02-05"));
        send("POST", "/api/bills", bill.formatted("Pay", 4000000, category("Salary"), account("ICICI"), "2027-02-01"));
        Answer a = send("GET", "/api/afford", null);
        assertThat(a.<String>get("$.until")).isEqualTo("2027-01-31");
        assertThat(a.num("$.havePaise")).isEqualTo(4980000);
        assertThat(a.num("$.billsPaise")).isEqualTo(800000);
        assertThat(a.num("$.undiyalPaise")).as("yesterday, nothing spent").isEqualTo(60000);
        assertThat(a.num("$.dailyPaise")).as("400 left today and 25 more days at 600").isEqualTo(40000 + 25 * 60000);
        assertThat(a.num("$.freePaise")).isEqualTo(4980000 - 800000 - 60000 - 1540000);
    }
}
