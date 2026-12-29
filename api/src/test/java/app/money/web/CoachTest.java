package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The money coach with a made-up life. Today is Sunday, 10 January 2027. */
class CoachTest extends ApiTest {
    private static final LocalDate TODAY = LocalDate.of(2027, 1, 10);

    private void paid(LocalDate day, String at, String shop, String category, long rupees, String type) {
        db.sql("insert into txn (account_id, type, amount, txn_at, txn_date, merchant, category_id) values (?, ?, ?, (?::text || ' ' || ?)::timestamp at time zone 'Asia/Kolkata', ?, ?, ?)")
                .param(account("ICICI")).param(type).param(rupees * 100).param(day).param(at).param(day).param(shop).param(category == null ? null : category(category)).update();
    }

    private void bill(String name, long rupees, String category, String next) throws Exception {
        assertThat(send("POST", "/api/bills", "{\"name\":\"%s\",\"amountPaise\":%d,\"categoryId\":%d,\"accountId\":%d,\"repeats\":\"MONTHLY\",\"nextDue\":\"%s\",\"remindDays\":2}"
                .formatted(name, rupees * 100, category(category), account("ICICI"), next)).status()).isEqualTo(200);
    }

    private void balanceIs(long rupees) throws Exception {
        long now = balance("ICICI"), opening = db.sql("select opening_balance from account where id = ?").param(account("ICICI")).query(Long.class).single();
        db.sql("update account set opening_balance = ? where id = ?").param(opening + rupees * 100 - now).param(account("ICICI")).update();
        assertThat(balance("ICICI")).isEqualTo(rupees * 100);
    }

    /** Ten weeks: Swiggy ₹180 to ₹220 a day and ₹600 on Saturdays, a salary on the 1st, a subscription that got dearer, and rent on the 20th. */
    private void aLife(long balance) throws Exception {
        for (int d = 1; d <= 70; d++) {
            LocalDate day = TODAY.minusDays(d);
            paid(day, "20:00", "Swiggy", "Food", day.getDayOfWeek() == DayOfWeek.SATURDAY ? 600 : 180 + d * 7 % 5 * 10, "EXPENSE");
        }
        for (String m : List.of("2026-11-01", "2026-12-01", "2027-01-01")) paid(LocalDate.parse(m), "09:00", "Office", "Salary", 32000, "INCOME");
        paid(LocalDate.of(2026, 11, 8), "08:00", "Netflix", "Fun", 149, "EXPENSE");
        paid(LocalDate.of(2026, 12, 8), "08:00", "Netflix", "Fun", 149, "EXPENSE");
        paid(LocalDate.of(2027, 1, 8), "08:00", "Netflix", "Fun", 199, "EXPENSE");
        bill("Salary", 32000, "Salary", "2027-02-01");
        bill("Room rent", 8000, "Bills", "2027-01-20");
        balanceIs(balance);
    }

    private Answer coach() throws Exception {
        return send("GET", "/api/coach", null);
    }

    private Answer ask(String text) throws Exception {
        Answer a = send("POST", "/api/coach/ask", "{\"text\":\"" + text + "\"}");
        assertThat(a.status()).as(text + ": " + a.body()).isEqualTo(200);
        return a;
    }

    @Test
    void anEmptyAppSaysWhatIsMissing() throws Exception {
        Answer c = coach();
        assertThat(c.status()).as(c.body()).isEqualTo(200);
        assertThat(c.<String>get("$.month.from")).isEqualTo("NOTHING");
        assertThat(c.<List<String>>get("$.tips[*].key")).startsWith("SALARY", "BALANCE");
        for (String page : List.of("ahead", "tips", "health", "learned", "why", "save", "week", "prices", "goals", "challenges")) assertThat(send("GET", "/api/coach/" + page, null).status()).as(page).isEqualTo(200);
        assertThat(send("GET", "/api/coach/what-if?salary=0", null).<Object>get("$.now")).isNull();
        for (String q : List.of("how much did i spend", "why did i spend more", "can i afford 500", "how much can i spend today", "will my money last", "next bill", "net worth", "my balance", "where can i save", "how much did i save", "how are my goals",
                "what if i lose my job", "how am i doing", "how much came in", "which loan should i close first", "can i take a new loan", "what are my habits", "my subscriptions", "how are my investments", "what is my gold worth", "what is inflation", "which stock should i buy",
                "how much is my card bill", "who owes me money", "how was my week", "give me a challenge", "what can i ask", "biggest expense", "how many times did i pay")) assertThat(ask(q).<String>get("$.topic")).as(q).isNotNull();
    }

    @Test
    void withFewDaysItCountsWithHisLimitAndSaysSo() throws Exception {
        bill("Salary", 32000, "Salary", "2027-02-01");
        bill("Room rent", 8000, "Bills", "2027-01-20");
        balanceIs(20000);
        send("PUT", "/api/daily-limit", "{\"amountPaise\":50000}");
        add("EXPENSE", 200, "ICICI", "Food", "");
        Answer c = coach();
        assertThat(c.<String>get("$.month.from")).isEqualTo("LIMIT");
        assertThat(c.<String>get("$.month.until")).isEqualTo("2027-01-31");
        assertThat(c.num("$.month.limitEndPaise")).as("19800 - 8000 - 300 today - 21 x 500").isEqualTo(1000_00);
        assertThat(c.num("$.month.aDayPaise")).as("(19800 + 200 - 8000) / 22, down").isEqualTo(545_00);
        assertThat(c.<Object>get("$.month.safe")).as("no chances before 4 weeks").isNull();
        send("PUT", "/api/daily-limit", "{\"amountPaise\":60000}");
        assertThat(coach().<String>get("$.tips[0].title")).isEqualTo("Your daily limit is more than you have");
        assertThat(coach().num("$.tips[0].act.paise")).isEqualTo(545_00);
    }

    @Test
    void rentThatIsNotSafeComesFirstWithAnAmountThatMakesItSafe() throws Exception {
        aLife(9000);
        Answer c = coach();
        assertThat(c.<String>get("$.month.from")).isEqualTo("DAYS");
        assertThat(c.num("$.month.weeks")).isEqualTo(10);
        assertThat(c.<String>get("$.month.goes[0].name")).isEqualTo("Room rent");
        assertThat(c.num("$.month.goes[0].chance")).as("9000 - 10 usual days of about 260 is less than 8000").isLessThan(20);
        assertThat(c.<String>get("$.tips[0].title")).isEqualTo("Room rent is not safe yet");
        assertThat(c.<Boolean>get("$.tips[0].danger")).isTrue();
        assertThat(c.num("$.tips[0].act.paise")).as("1000 / 22, down").isEqualTo(45_00);
        assertThat(send("GET", "/api/notices", null).<List<String>>get("$[*].title")).contains("Room rent is not safe yet");
        assertThat(ask("will my money last till salary").<String>get("$.title")).isEqualTo("Not if you go on like this");
        assertThat(ask("can i buy shoes for 2000").<String>get("$.title")).startsWith("Not before");
    }

    @Test
    void withEnoughMoneyItIsSafeAndTheRangeHoldsTheUsualSpending() throws Exception {
        aLife(20000);
        Answer m = send("GET", "/api/coach/ahead", null);
        assertThat(m.num("$.month.safe")).isGreaterThan(97);
        long usual = m.num("$.month.usualADayPaise") * 22, low = m.num("$.month.spends.lowPaise"), high = m.num("$.month.spends.highPaise");
        assertThat(usual).isBetween(low, high);
        assertThat(m.num("$.month.ends.middlePaise")).as("money - rent - spending").isEqualTo(20000_00 - 8000_00 - m.num("$.month.spends.middlePaise"));
        assertThat(m.<List<Object>>get("$.month.line")).hasSize(22);
        assertThat(m.<List<Object>>get("$.guesses")).as("old weeks it guessed again").isNotEmpty();
        assertThat(m.num("$.month.right") * 10).as("8 of 10 is the aim").isGreaterThanOrEqualTo(m.num("$.month.checks") * 6);
        assertThat(ask("can i buy shoes for 2000").<String>get("$.title")).isEqualTo("Yes, it fits");
        assertThat(ask("can i buy a phone for 15k").<String>get("$.title")).isEqualTo("Not before 1 Feb");
        assertThat(ask("will my money last").<String>get("$.title")).isEqualTo("Yes, it lasts");
        assertThat(ask("what if my salary stops").<String>get("$.title")).startsWith("Your money lasts 1.");
    }

    @Test
    void itLearnsHabitsAndRegularPayments() throws Exception {
        aLife(20000);
        Answer l = send("GET", "/api/coach/learned", null);
        assertThat(l.<List<String>>get("$.habits[*].title")).contains("You spend the most on Saturdays", "Your favourite is Swiggy");
        assertThat(l.<String>get("$.repeats[0].shop")).isEqualTo("Netflix");
        assertThat(l.num("$.repeats[0].beforePaise")).isEqualTo(149_00);
        assertThat(l.<List<String>>get("$.later[*].text")).as("8 weeks with a salary before them are there").isEmpty();
        Answer dearer = send("GET", "/api/coach/tips", null);
        assertThat(dearer.<List<String>>get("$[*].title")).contains("Netflix costs more now");
        assertThat(dearer.<List<Integer>>get("$[?(@.title == 'Netflix costs more now')].sum[2].paise")).containsExactly(600_00);
    }

    @Test
    void tipsHeHidesStayAwayAndComeBackWithUndo() throws Exception {
        aLife(20000);
        String key = "DEARER:netflix-19900";
        assertThat(send("GET", "/api/coach/tips", null).<List<String>>get("$[*].key")).contains(key);
        assertThat(send("POST", "/api/coach/tips/answer", "{\"key\":\"" + key + "\",\"answer\":\"LATER\"}").status()).isEqualTo(200);
        assertThat(send("GET", "/api/coach/tips", null).<List<String>>get("$[*].key")).doesNotContain(key);
        send("POST", "/api/coach/tips/undo", "{\"key\":\"" + key + "\"}");
        assertThat(send("GET", "/api/coach/tips", null).<List<String>>get("$[*].key")).contains(key);
        send("POST", "/api/coach/tips/answer", "{\"key\":\"" + key + "\",\"answer\":\"LATER\"}");
        at("2027-01-25", "10:00");
        assertThat(send("GET", "/api/coach/tips", null).<List<String>>get("$[*].key")).as("15 days later").contains(key);
        assertThat(send("POST", "/api/coach/tips/answer", "{\"key\":\"drop table\",\"answer\":\"LATER\"}").status()).isEqualTo(400);
    }

    @Test
    void aDangerHeHidesComesBackTheNextDay() throws Exception {
        aLife(9500);
        String key = send("GET", "/api/coach/tips", null).get("$[0].key");
        assertThat(key).startsWith("SHORT:");
        send("POST", "/api/coach/tips/answer", "{\"key\":\"" + key + "\",\"answer\":\"WRONG\"}");
        assertThat(send("GET", "/api/coach/tips", null).<List<String>>get("$[*].key")).doesNotContain(key);
        at("2027-01-11", "09:00");
        assertThat(send("GET", "/api/coach/tips", null).<String>get("$[0].key")).isEqualTo(key);
    }

    @Test
    void answersQuestionsWithTheRightSums() throws Exception {
        aLife(20000);
        paid(TODAY, "09:00", "Tea stall", "Food", 40, "EXPENSE");
        long january = db.sql("select sum(amount) from txn where type = 'EXPENSE' and txn_date >= '2027-01-01'").query(Long.class).single();
        Answer month = ask("hw much did i spend this mnth");
        assertThat(month.<String>get("$.topic")).isEqualTo("SPENT");
        assertThat(month.<String>get("$.title").replaceAll("[^0-9]", "")).isEqualTo(Long.toString(january / 100));
        assertThat(ask("how much did i spend on food yesterday").<String>get("$.title")).isEqualTo("₹600 on Food yesterday");
        assertThat(ask("how many times did i order from swigy last week").<String>get("$.title")).as("28 December to 3 January").isEqualTo("7 times last week");
        assertThat(ask("how much came in this month").<String>get("$.title")).isEqualTo("₹32,000 came in this month");
        assertThat(ask("how much should i save each month for 60000 in 12 months").<String>get("$.title")).isEqualTo("₹5,000 a month");
        assertThat(ask("is an emi of 5000 okay").<String>get("$.title")).isEqualTo("It stays under 40%");
        assertThat(ask("is an emi of 13000 okay").<String>get("$.title")).isEqualTo("It is too much");
        assertThat(ask("which stock should i buy").<String>get("$.title")).isEqualTo("I never say what to buy");
        assertThat(ask("what is my balance").<String>get("$.title")).isEqualTo("₹19,960");
        assertThat(send("POST", "/api/coach/ask", "{\"text\":\" \"}").status()).isEqualTo(400);
        assertThat(send("POST", "/api/coach/ask", "{\"text\":\"%s\"}".formatted("a ".repeat(150))).status()).isEqualTo(400);
    }

    @Test
    void whenItDoesNotKnowItAsksAndRemembers() throws Exception {
        aLife(20000);
        String slang = "damage panna amount sollu";
        Answer first = ask(slang);
        assertThat(first.<Object>get("$.topic")).isNull();
        assertThat(first.<List<Object>>get("$.others")).hasSize(3);
        Answer picked = send("POST", "/api/coach/ask", "{\"text\":\"" + slang + "\",\"topic\":\"SPENT\"}");
        assertThat(picked.<String>get("$.topic")).isEqualTo("SPENT");
        assertThat(ask(slang).<String>get("$.topic")).as("the next time it knows").isEqualTo("SPENT");
        assertThat(db.sql("select phrase from coach_phrase").query(String.class).list()).hasSize(1);
        assertThat(send("POST", "/api/coach/ask", "{\"text\":\"x\",\"topic\":\"NOPE\"}").status()).isEqualTo(400);
        ask("how much did i spend 987654 on something odd");
        assertThat(db.sql("select count(*) from coach_phrase where phrase ~ '[0-9]'").query(Long.class).single()).as("never a number of his").isZero();
    }

    @Test
    void oneYearAheadAddsUp() throws Exception {
        aLife(20000);
        Answer w = send("GET", "/api/coach/what-if?salary=0", null);
        long perDay = w.num("$.perDayPaise");
        assertThat(w.num("$.now.steps[0].amountPaise")).isEqualTo(20000_00);
        // 31 days: one salary, one rent.
        assertThat(w.num("$.now.steps[1].amountPaise")).isBetween(20000_00 + 32000_00 - 8000_00 - 31 * (perDay + 100), 20000_00 + 32000_00 - 8000_00 - 31 * (perDay - 100));
        assertThat(w.num("$.now.steps[1].amountPaise") - w.num("$.then.steps[1].amountPaise")).as("only the salary is missing").isEqualTo(32000_00);
        assertThat(w.<Object>get("$.now.emptyOn")).isNull();
        assertThat(w.<String>get("$.then.emptyOn")).isEqualTo("2027-02-20");
        assertThat(w.num("$.then.safe")).isLessThan(5);
        Answer emi = send("GET", "/api/coach/what-if?emiPaise=500000&months=3&buyPaise=100000", null);
        assertThat(emi.num("$.now.endPaise") - emi.num("$.then.endPaise")).as("3 EMIs and one buy").isEqualTo(3 * 5000_00 + 1000_00);
        Answer less = send("GET", "/api/coach/what-if?spend=90", null);
        assertThat(less.num("$.then.endPaise") - less.num("$.now.endPaise")).as("a tenth of a year").isBetween(perDay * 365 / 10 - 100, perDay * 365 / 10 + 5000);
        assertThat(send("GET", "/api/coach/what-if?prices=5", null).num("$.then.endPaise")).isLessThan(less.num("$.now.endPaise"));
        assertThat(send("GET", "/api/coach/what-if?spend=900", null).status()).isEqualTo(400);
    }

    @Test
    void aChallengeForOneWeek() throws Exception {
        aLife(20000);
        Answer c = send("GET", "/api/coach/challenges", null);
        assertThat(c.<List<String>>get("$.ideas[*].title")).contains("1 day without spending", "One week without Swiggy");
        long food = category("Food");
        long id = send("POST", "/api/coach/challenges", "{\"kind\":\"LESS\",\"categoryId\":%d,\"target\":100000}".formatted(food)).num("$.id");
        assertThat(send("POST", "/api/coach/challenges", "{\"kind\":\"QUIET\",\"target\":2}").<String>get("$.code")).isEqualTo("ONE");
        add("EXPENSE", 400, "ICICI", "Food", "");
        Answer now = send("GET", "/api/coach/challenges", null);
        assertThat(now.<String>get("$.now.state")).isEqualTo("RUNNING");
        assertThat(now.num("$.now.done")).isEqualTo(400_00);
        assertThat(now.num("$.now.daysLeft")).isEqualTo(7);
        at("2027-01-17", "09:00");
        Answer over = send("GET", "/api/coach/challenges", null);
        assertThat(over.<Object>get("$.now")).isNull();
        assertThat(over.<String>get("$.past[0].state")).isEqualTo("WON");
        assertThat(send("GET", "/api/notices", null).<List<String>>get("$[*].title")).contains("Challenge won");
        assertThat(send("DELETE", "/api/coach/challenges/" + id, null).status()).isEqualTo(200);
        assertThat(send("GET", "/api/coach/challenges", null).<List<Object>>get("$.past")).isEmpty();
        assertThat(send("POST", "/api/coach/challenges", "{\"kind\":\"LESS\",\"target\":5}").status()).isEqualTo(400);
    }

    @Test
    void theWeekIsReadyOnMonday() throws Exception {
        aLife(20000);
        at("2027-01-11", "08:00");
        Answer w = send("GET", "/api/coach/week?ago=1", null);
        assertThat(w.<String>get("$.from")).isEqualTo("2027-01-04");
        long real = db.sql("select sum(amount) from txn where type = 'EXPENSE' and txn_date between '2027-01-04' and '2027-01-10'").query(Long.class).single();
        assertThat(w.num("$.spentPaise")).isEqualTo(real);
        assertThat(w.<Boolean>get("$.over")).isTrue();
        assertThat(send("GET", "/api/notices", null).<List<String>>get("$[*].title")).contains("Your week is ready");
        assertThat(send("GET", "/api/coach/week", null).<List<Object>>get("$.days")).as("only today so far").hasSize(1);
    }

    @Test
    void theHealthCheckShowsEverySum() throws Exception {
        aLife(20000);
        Answer h = send("GET", "/api/coach/health", null);
        assertThat(h.<List<String>>get("$.checks[?(@.id == 'SAVED')].state")).containsExactly("GOOD");
        assertThat(h.<List<String>>get("$.checks[?(@.id == 'BAD_DAYS')].state")).containsExactly("LOOK");
        assertThat(h.<List<String>>get("$.checks[?(@.id == 'EMI')].value")).containsExactly("None");
        assertThat(h.<List<String>>get("$.checks[?(@.id == 'LIMIT')].state")).as("he never set one").containsExactly("UNKNOWN");
        assertThat(h.num("$.known")).isLessThan(h.<List<Object>>get("$.checks").size());
    }

    @Test
    void whatHisFundDidBefore() throws Exception {
        long id = send("POST", "/api/investments", "{\"type\":\"FUND\",\"name\":\"Madeup Index Fund\",\"code\":\"900001\",\"buy\":{\"quantity\":10,\"costPaise\":100000,\"date\":\"2027-01-05\",\"accountId\":%d}}".formatted(account("ICICI"))).num("$.id");
        assertThat(send("GET", "/api/investments/" + id + "/past", null).num("$.months")).isZero();
        // 10% every year, for 5 years. Before that the fund was split, so its price fell from 1000 to 100.
        for (int m = 0; m <= 72; m++) {
            double price = m > 60 ? 1000 : 100 * Math.pow(1.1, (60 - m) / 12.0);
            db.sql("insert into fund_month (code, month, nav, nav_date) values ('900001', ?, ?, ?)").param(LocalDate.of(2026, 12, 1).minusMonths(m)).param(price).param(LocalDate.of(2026, 12, 1).minusMonths(m)).update();
        }
        Answer p = send("GET", "/api/investments/" + id + "/past", null);
        assertThat(p.num("$.months")).isEqualTo(61);
        assertThat(p.<List<Integer>>get("$.growth[*].perYear")).containsExactly(100, 100, 100);
        assertThat(p.num("$.rolling.worst")).isEqualTo(100);
        assertThat(p.num("$.sip.middle")).as("1000 a month at 10% a year for 5 years").isBetween(77_000_00L, 77_300_00L);
        assertThat(p.<Boolean>get("$.all")).isFalse();
        assertThat(send("GET", "/api/investments/999999/past", null).status()).isEqualTo(404);
    }
}
