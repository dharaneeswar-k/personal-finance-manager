package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Today is Sunday, 10 January 2027. One year from then has 365 days. */
class NetWorthTest extends ApiTest {
    @BeforeEach
    void money() throws Exception {
        at("2027-01-01", "09:00");
        send("PATCH", "/api/accounts/" + account("ICICI"), "{\"openingBalancePaise\":10000000}");
        at("2027-01-10", "10:00");
    }

    private Answer worth() throws Exception {
        return send("GET", "/api/net-worth", null);
    }

    private Answer year() throws Exception {
        Answer a = send("GET", "/api/net-worth/year", null);
        assertThat(a.status()).as(a.body()).isEqualTo(200);
        return a;
    }

    private List<Long> line(Answer a) {
        return a.<List<Number>>get("$.line[*].amountPaise").stream().map(Number::longValue).toList();
    }

    private long bill(String name, long rupees, String category, String repeats, String next) throws Exception {
        return send("POST", "/api/bills", """
                {"name":"%s","amountPaise":%d,"categoryId":%d,"accountId":%d,"repeats":"%s","nextDue":"%s","remindDays":3}"""
                .formatted(name, rupees * 100, category(category), account("ICICI"), repeats, next)).num("$.id");
    }

    private void limit(long rupees) throws Exception {
        send("PUT", "/api/daily-limit", "{\"amountPaise\":" + rupees * 100 + "}");
    }

    private String on(String day) {
        return ",\"date\":\"" + day + "\"";
    }

    private long fd(long rupees, String start) throws Exception {
        return send("POST", "/api/investments/fd", "{\"accountId\":%d,\"amountPaise\":%d,\"rate\":7,\"months\":12,\"startDate\":\"%s\"}".formatted(account("ICICI"), rupees * 100, start)).num("$.id");
    }

    private long stock(String quantity, long rupees, String day) throws Exception {
        return send("POST", "/api/investments", "{\"type\":\"STOCK\",\"name\":\"Company A\",\"code\":\"COMPA\",\"buy\":{\"quantity\":%s,\"costPaise\":%d,\"date\":\"%s\",\"accountId\":%d}}"
                .formatted(quantity, rupees * 100, day, account("ICICI"))).num("$.id");
    }

    // The line

    @Test
    void theLineIsCountedBackFromToday() throws Exception {
        assertThat(line(worth())).as("no entries: only today").containsExactly(10000000L);
        add("INCOME", 5000, "ICICI", "Salary", on("2027-01-07"));
        add("EXPENSE", 300, "Cash", "Food", on("2027-01-09"));
        assertThat(line(worth())).as("6, 7, 8, 9 and 10 January").containsExactly(10000000L, 10500000L, 10500000L, 10470000L, 10470000L);
        add("EXPENSE", 200, "Cash", "Food", on("2027-01-08"));
        assertThat(line(worth())).as("an old entry corrects the days from then on").containsExactly(10000000L, 10500000L, 10480000L, 10450000L, 10450000L);
    }

    @Test
    void movingMoneyDoesNotChangeTheLine() throws Exception {
        add("INCOME", 1000, "ICICI", "Salary", on("2027-01-06"));
        add("TRANSFER_OUT", 500, "ICICI", null, ",\"toAccountId\":" + account("Cash"));
        long friend = send("POST", "/api/people", "{\"name\":\"Kumar\"}").num("$.id");
        send("POST", "/api/people/" + friend + "/entries", "{\"type\":\"LENT\",\"amountPaise\":100000,\"accountId\":%d}".formatted(account("Cash")));
        fd(20000, "2027-01-10");
        stock("10", 12000, "2027-01-10");
        var line = line(worth());
        assertThat(line.subList(1, line.size())).as("since the income").containsOnly(worth().num("$.totalPaise"));
    }

    @Test
    void aLongLineHasOnePointAWeekAndOneYearAtMost() throws Exception {
        add("INCOME", 1000, "Cash", "Salary", on("2026-11-10"));
        assertThat(line(worth())).as("9 November to 10 January").hasSize(63);
        add("INCOME", 1000, "Cash", "Salary", on("2026-11-09"));
        assertThat(line(worth())).as("one day more").hasSize(10);
        add("INCOME", 1000, "Cash", "Salary", on("2024-01-01"));
        Answer w = worth();
        assertThat(line(w)).hasSize(53);
        assertThat(w.<String>get("$.line[0].date")).isEqualTo("2026-01-11");
        assertThat(w.<String>get("$.line[52].date")).isEqualTo("2027-01-10");
    }

    @Test
    void thisMonthIsWhatHeSavedAndWhatGrew() throws Exception {
        add("INCOME", 30000, "ICICI", "Salary", on("2026-12-31"));
        add("INCOME", 5000, "ICICI", "Freelance", on("2027-01-02"));
        add("EXPENSE", 1200, "ICICI", "Food", on("2027-01-05"));
        long id = stock("10", 10000, "2027-01-04");
        assertThat(worth().num("$.monthPaise")).as("December is not in it").isEqualTo(380000);
        assertThat(worth().num("$.monthGrowthPaise")).isZero();
        send("PUT", "/api/investments/" + id + "/price", "{\"price\":1100}");
        assertThat(worth().num("$.monthPaise")).isEqualTo(480000);
        assertThat(worth().num("$.monthGrowthPaise")).isEqualTo(100000);
        var line = line(worth());
        assertThat(line.getLast() - line.get(line.size() - 2)).as("it grew today").isEqualTo(100000);
    }

    @Test
    void aSplitDoesNotMoveTheLine() throws Exception {
        add("EXPENSE", 10, "Cash", "Food", on("2027-01-03"));
        long id = stock("10", 10000, "2027-01-04");
        var before = line(worth());
        send("PUT", "/api/investments/" + id + "/quantity", "{\"quantity\":20}");
        assertThat(line(worth())).isEqualTo(before);
    }

    @Test
    void sellingBooksTheGainOnce() throws Exception {
        add("EXPENSE", 10, "Cash", "Food", on("2027-01-03"));
        long id = stock("10", 10000, "2027-01-04");
        send("POST", "/api/investments/" + id + "/sell", "{\"quantity\":4,\"receivedPaise\":480000,\"date\":\"2027-01-08\",\"accountId\":" + account("ICICI") + "}");
        Answer w = worth();
        assertThat(w.num("$.monthGrowthPaise")).as("sold for 4,800 what cost 4,000").isEqualTo(80000);
        assertThat(w.num("$.monthPaise")).isEqualTo(80000 - 1000);
        assertThat(line(w).getFirst()).as("before everything").isEqualTo(10000000);
    }

    // One year ahead

    @Test
    void theYearNeedsASalaryAndAWayToCountSpending() throws Exception {
        Answer y = year();
        assertThat(y.<Boolean>get("$.ready")).isFalse();
        assertThat(y.<Boolean>get("$.needsSalary")).isTrue();
        assertThat(y.<Boolean>get("$.needsLimit")).isTrue();
        limit(400);
        bill("Salary", 32000, "Salary", "MONTHLY", "2027-02-01");
        y = year();
        assertThat(y.<Boolean>get("$.ready")).isTrue();
        assertThat(y.<Boolean>get("$.needsSalary")).isFalse();
        assertThat(y.<Boolean>get("$.needsLimit")).isFalse();
        limit(0);
        assertThat(year().<Boolean>get("$.needsLimit")).as("no limit and no entries").isTrue();
    }

    @Test
    void theYearIsASumOfItsParts() throws Exception {
        limit(400);
        bill("Salary", 32000, "Salary", "MONTHLY", "2027-02-01");
        bill("Rent", 8000, "Bills", "MONTHLY", "2027-01-08");
        bill("Insurance", 6000, "Health", "YEARLY", "2027-06-10");
        send("POST", "/api/year", "{\"name\":\"Laptop\",\"amountPaise\":5000000,\"dueOn\":\"2027-08-01\"}");
        send("POST", "/api/year", "{\"name\":\"Far away\",\"amountPaise\":5000000,\"dueOn\":\"2028-08-01\"}");
        fd(50000, "2027-01-10");
        Answer y = year();
        assertThat(y.<String>get("$.until")).isEqualTo("2028-01-10");
        assertThat(y.num("$.nowPaise")).isEqualTo(10000000);
        assertThat(y.num("$.income.amountPaise")).as("12 salaries").isEqualTo(12 * 3200000);
        assertThat(y.num("$.bills.amountPaise")).as("13 rents, the late one too, and one insurance").isEqualTo(13 * 800000 + 600000);
        assertThat(y.<List<String>>get("$.bills.names")).containsExactly("Rent", "Insurance");
        assertThat(y.<List<String>>get("$.costs.names")).containsExactly("Laptop");
        assertThat(y.<Object>get("$.weeks")).as("his limit, not enough entries").isNull();
        assertThat(y.num("$.spendingPaise")).isEqualTo(365 * 40000);
        assertThat(y.num("$.interestPaise")).as("the bank's own sum for 7% and 12 months").isEqualTo(5359295 - 5000000);
        long then = 10000000 + 12 * 3200000L - 13 * 800000 - 600000 - 5000000 - 365 * 40000 + 359295;
        assertThat(y.num("$.thenPaise")).isEqualTo(then);
        assertThat(y.num("$.savedPerMonthPaise")).isEqualTo((then - 10000000 - 359295) / 12);
        assertThat(line(y)).hasSize(12).last().isEqualTo(then);
    }

    @Test
    void realSpendingIsUsedAfterFourWeeks() throws Exception {
        limit(400);
        bill("Salary", 32000, "Salary", "MONTHLY", "2027-02-01");
        long rent = bill("Rent", 8000, "Bills", "MONTHLY", "2027-01-05");
        send("POST", "/api/bills/" + rent + "/paid", "{\"due\":\"2027-01-05\"}");
        for (int day = 13; day <= 31; day++) add("EXPENSE", 280, "Cash", "Food", on("2026-12-" + day));
        assertThat(year().<Object>get("$.weeks")).as("exactly four weeks need the 13th: here they are").isEqualTo(4);
        assertThat(year().num("$.spendingPaise")).as("19 x 280 in 28 days; the rent is a bill").isEqualTo(Math.round(19 * 28000 * 365 / 28.0));
        add("EXPENSE", 8000, "ICICI", "Bills", on("2026-12-20"));
        assertThat(year().num("$.spendingPaise")).as("the amount and category of the rent: not counted twice").isEqualTo(Math.round(19 * 28000 * 365 / 28.0));
        add("EXPENSE", 45000, "ICICI", "Shopping", on("2026-12-24") + ",\"merchant\":\"Phone shop\"");
        Answer y = year();
        assertThat(y.<List<String>>get("$.oneTime[*].name")).containsExactly("Phone shop");
        assertThat(y.num("$.spendingPaise")).isEqualTo(Math.round(19 * 28000 * 365 / 28.0));
        long shirt = add("EXPENSE", 1000, "ICICI", "Shopping", on("2026-12-26")).num("$.id");
        add("REFUND", 1000, "ICICI", null, ",\"refundOf\":" + shirt);
        assertThat(year().num("$.spendingPaise")).as("bought and given back").isEqualTo(Math.round(19 * 28000 * 365 / 28.0));
    }

    @Test
    void whatIsNotInTheSumIsTold() throws Exception {
        limit(400);
        bill("Salary", 32000, "Salary", "MONTHLY", "2027-02-01");
        stock("10", 12000, "2027-01-10");
        send("POST", "/api/goals", "{\"name\":\"Bike\",\"targetPaise\":9000000,\"targetDate\":\"2027-10-01\",\"emergency\":false}");
        Answer y = year();
        assertThat(y.num("$.pricedPaise")).isEqualTo(1200000);
        assertThat(y.num("$.goalsPaise")).isEqualTo(9000000);
        assertThat(y.num("$.thenPaise")).as("neither changes it").isEqualTo(10000000 + 12 * 3200000L - 365 * 40000);
    }
}
