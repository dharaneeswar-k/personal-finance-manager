package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Today is Sunday, 10 January 2027. The laptop loan: ₹60,000 at 14% for 12 months. */
class LoanTest extends ApiTest {
    private static final int EMI = 538700; // ₹5,387

    @BeforeEach
    void money() throws Exception {
        at("2026-09-01", "09:00");
        send("PATCH", "/api/accounts/" + account("ICICI"), "{\"openingBalancePaise\":10000000}");
        at("2027-01-10", "10:00");
    }

    private String json(String name, long rupees, String rate, int months, long emi, String first, int paid, String more) {
        return """
                {"name":"%s","kind":"PRODUCT","amountPaise":%d,"rate":%s,"floating":false,"months":%d,"emiPaise":%d,"firstDue":"%s","paidBefore":%d,"accountId":%d,"feePaise":0,"closeCharge":null,"remindDays":3%s}"""
                .formatted(name, rupees * 100, rate, months, emi, first, paid, account("ICICI"), more);
    }

    private Answer ok(String method, String path, String body) throws Exception {
        Answer a = send(method, path, body);
        assertThat(a.status()).as(path + " " + a.body()).isEqualTo(200);
        return a;
    }

    private long loan(String name, long rupees, String rate, int months, long emi, String first, int paid) throws Exception {
        return ok("POST", "/api/loans", json(name, rupees, rate, months, emi, first, paid, "")).num("$.id");
    }

    /** Four EMIs paid, the fifth is on 12 January. */
    private long laptop() throws Exception {
        return loan("Laptop", 60000, "14", 12, EMI, "2026-09-12", 4);
    }

    private Answer one(long id) throws Exception {
        return ok("GET", "/api/loans/" + id, null);
    }

    private Answer pay(long id, int number, String more) throws Exception {
        return send("POST", "/api/loans/" + id + "/paid", "{\"number\":" + number + more + "}");
    }

    private Answer problem(int status, Answer a) {
        assertThat(a.status()).as(a.body()).isEqualTo(status);
        return a;
    }

    private long worth() throws Exception {
        return ok("GET", "/api/net-worth", null).num("$.totalPaise");
    }

    // One loan

    @Test
    void aRunningLoanShowsWhatIsLeft() throws Exception {
        long id = laptop();
        Answer a = one(id);
        assertThat(a.num("$.loan.paid")).isEqualTo(4);
        assertThat(a.num("$.loan.total")).isEqualTo(12);
        assertThat(a.num("$.loan.leftPaise")).as("counted on its own: 60,000 with four EMIs at 14%/12 a month").isEqualTo(4092135);
        assertThat(a.num("$.loan.next.number")).isEqualTo(5);
        assertThat(a.<String>get("$.loan.next.due")).isEqualTo("2027-01-12");
        assertThat(a.num("$.loan.next.inDays")).isEqualTo(2);
        assertThat(a.num("$.loan.next.interestPaise") + a.num("$.loan.next.principalPaise")).isEqualTo(EMI);
        assertThat(a.<String>get("$.loan.endsOn")).isEqualTo("2027-08-12");
        assertThat(a.<List<Object>>get("$.table")).hasSize(12);
        assertThat(a.num("$.table[11].left")).isZero();
        assertThat(a.num("$.interestPaidPaise") + a.num("$.loan.interestLeftPaise")).isEqualTo(a.num("$.interestPaise"));
        assertThat(a.<List<Integer>>get("$.years[*].from")).as("April to March").containsExactly(2026, 2027);
        assertThat(a.num("$.years[0].principalPaise") + a.num("$.years[1].principalPaise")).isEqualTo(6000000);

        Answer all = ok("GET", "/api/loans", null);
        assertThat(all.num("$.perMonthPaise")).isEqualTo(EMI);
        assertThat(all.<String>get("$.freeOn")).isEqualTo("2027-08-12");
        assertThat(balance("ICICI")).as("old EMIs are not booked again").isEqualTo(10000000);
        problem(404, send("GET", "/api/loans/999", null));
    }

    @Test
    void anEmiIsPaidOnceAndCanBeTakenBack() throws Exception {
        long id = laptop();
        assertThat(ok("POST", "/api/loans/" + id + "/paid", "{\"number\":5}").<Boolean>get("$.made")).isTrue();
        assertThat(balance("ICICI")).isEqualTo(10000000 - EMI);
        assertThat(one(id).num("$.loan.paid")).isEqualTo(5);
        assertThat(one(id).<String>get("$.payments[0].paidOn")).as("paid today, two days early").isEqualTo("2027-01-10");
        problem(400, pay(id, 5, ""));
        assertThat(home().num("$.today.spentPaise")).as("an EMI is not in the daily limit").isZero();
        assertThat(home().num("$.month.spentPaise")).isEqualTo(EMI);

        ok("POST", "/api/loans/" + id + "/undo", null);
        assertThat(balance("ICICI")).isEqualTo(10000000);
        assertThat(one(id).num("$.loan.paid")).isEqualTo(4);
        problem(400, send("POST", "/api/loans/" + id + "/undo", null));
    }

    @Test
    void aPaymentFromTheBankIsUsedOnce() throws Exception {
        long id = laptop();
        long entry = add("EXPENSE", 5387, "ICICI", "Other", ",\"merchant\":\"ACH LOAN\"").num("$.id");
        db.sql("update txn set category_id = null, status = 'NEEDS_CHECK' where id = ?").param(entry).update();
        assertThat(one(id).num("$.loan.next.maybePaid.id")).isEqualTo(entry);
        assertThat(ok("POST", "/api/loans/" + id + "/paid", "{\"number\":5,\"txnId\":" + entry + "}").<Boolean>get("$.made")).isFalse();
        assertThat(balance("ICICI")).as("only once").isEqualTo(10000000 - EMI);
        assertThat(one(id).<Object>get("$.loan.next.maybePaid")).isNull();
        assertThat(db.sql("select c.name from txn t join category c on c.id = t.category_id where t.id = ?").param(entry).query(String.class).single()).isEqualTo("Bills");

        long second = laptop();
        assertThat(one(second).<Object>get("$.loan.next.maybePaid")).as("it already belongs to the first loan").isNull();
        ok("POST", "/api/loans/" + id + "/undo", null);
        assertThat(balance("ICICI")).as("his own entry stays").isEqualTo(10000000 - EMI);
    }

    @Test
    void aLateEmiIsShownAndStillOwed() throws Exception {
        long id = laptop();
        at("2027-02-14", "10:00");
        Answer a = one(id);
        assertThat(a.num("$.loan.next.late")).isEqualTo(2);
        assertThat(a.num("$.loan.next.inDays")).isEqualTo(-33);
        assertThat(a.num("$.close.interestPaise")).as("interest goes on").isGreaterThan(4092135 * 14 / 1200);
        ok("POST", "/api/loans/" + id + "/paid", "{\"number\":5,\"amountPaise\":580000}");
        assertThat(one(id).<String>get("$.payments[0].paidOn")).as("the due day, not today").isEqualTo("2027-01-12");
        assertThat(balance("ICICI")).as("with the late fee").isEqualTo(10000000 - 580000);
    }

    // Changes

    @Test
    void payingAPartEarlySavesInterest() throws Exception {
        long id = laptop();
        Answer e = ok("POST", "/api/loans/" + id + "/early", "{\"amountPaise\":1500000,\"everyMonth\":false}");
        assertThat(e.num("$.shorter.savedPaise")).isGreaterThan(e.num("$.smaller.savedPaise"));
        assertThat(e.num("$.smaller.savedPaise")).isPositive();
        assertThat(e.num("$.smaller.emiPaise")).isLessThan(EMI);
        assertThat(e.num("$.shorter.emiPaise")).isEqualTo(EMI);

        long change = ok("POST", "/api/loans/" + id + "/part", "{\"date\":\"2027-01-10\",\"amountPaise\":1500000,\"chargePaise\":0,\"keep\":\"EMI\",\"accountId\":" + account("ICICI") + "}").num("$.id");
        Answer a = one(id);
        assertThat(balance("ICICI")).isEqualTo(10000000 - 1500000);
        assertThat(a.num("$.loan.leftPaise")).isEqualTo(4092135 - 1500000);
        assertThat(a.num("$.events[0].savedPaise")).as("the same number as before").isEqualTo(e.num("$.shorter.savedPaise"));
        assertThat(a.num("$.events[0].fewer")).isEqualTo(e.num("$.shorter.fewer")).isPositive();
        assertThat(a.<String>get("$.loan.endsOn")).isEqualTo(e.get("$.shorter.endsOn"));
        problem(400, send("POST", "/api/loans/" + id + "/part", "{\"date\":\"2027-01-10\",\"amountPaise\":4000000,\"chargePaise\":0,\"keep\":\"EMI\",\"accountId\":null}"));

        ok("DELETE", "/api/loans/" + id + "/changes/" + change, null);
        assertThat(balance("ICICI")).isEqualTo(10000000);
        assertThat(one(id).num("$.loan.leftPaise")).isEqualTo(4092135);
    }

    @Test
    void aBiggerEmiEveryMonthEndsItEarlier() throws Exception {
        long id = laptop();
        Answer e = ok("POST", "/api/loans/" + id + "/early", "{\"amountPaise\":200000,\"everyMonth\":true}");
        assertThat(e.num("$.shorter.emiPaise")).isEqualTo(EMI + 200000);
        assertThat(e.<Object>get("$.smaller")).isNull();
        ok("POST", "/api/loans/" + id + "/emi", "{\"emiPaise\":" + (EMI + 200000) + "}");
        assertThat(one(id).num("$.loan.next.amountPaise")).isEqualTo(EMI + 200000);
        assertThat(one(id).<String>get("$.loan.endsOn")).isEqualTo(e.get("$.shorter.endsOn"));
        problem(400, send("POST", "/api/loans/" + id + "/emi", "{\"emiPaise\":10000}"));
        assertThat(one(id).num("$.loan.next.amountPaise")).as("a refused change saves nothing").isEqualTo(EMI + 200000);
    }

    @Test
    void aNewRateAndTheBanksOwnNumber() throws Exception {
        long id = loan("Home loan", 3000000, "8.5", 240, 2603500, "2026-02-05", 12);
        long left = one(id).num("$.loan.leftPaise");
        ok("POST", "/api/loans/" + id + "/rate", "{\"date\":\"2027-01-05\",\"rate\":9,\"keep\":\"EMI\"}");
        assertThat(one(id).num("$.loan.total")).as("same EMI, more months").isGreaterThan(240);
        assertThat(one(id).<Double>get("$.loan.rate")).isEqualTo(9.0);
        ok("DELETE", "/api/loans/" + id + "/changes/" + one(id).num("$.events[0].id"), null);
        ok("POST", "/api/loans/" + id + "/rate", "{\"date\":\"2027-01-05\",\"rate\":9,\"keep\":\"MONTHS\"}");
        assertThat(one(id).num("$.loan.total")).isEqualTo(240);
        assertThat(one(id).num("$.loan.next.amountPaise")).isGreaterThan(2603500);
        ok("POST", "/api/loans/" + id + "/left", "{\"date\":\"2027-01-10\",\"amountPaise\":" + (left - 500000) + "}");
        assertThat(one(id).num("$.loan.leftPaise")).isEqualTo(left - 500000);
        problem(400, send("POST", "/api/loans/" + id + "/rate", "{\"date\":\"2027-01-11\",\"rate\":9,\"keep\":\"EMI\"}"));
        problem(400, send("POST", "/api/loans/" + id + "/rate", "{\"date\":\"2027-01-05\",\"rate\":61,\"keep\":\"EMI\"}"));
    }

    @Test
    void closingAddsInterestAndChargeWithGst() throws Exception {
        long id = ok("POST", "/api/loans", json("Laptop", 60000, "14", 12, EMI, "2026-09-12", 4, "").replace("\"closeCharge\":null", "\"closeCharge\":4")).num("$.id");
        Answer a = one(id);
        assertThat(a.num("$.close.chargePaise")).isEqualTo(163685);
        assertThat(a.num("$.close.gstPaise")).isEqualTo(29463);
        long total = a.num("$.close.totalPaise");
        assertThat(total).isEqualTo(4092135 + a.num("$.close.interestPaise") + 163685 + 29463);
        ok("POST", "/api/loans/" + id + "/close", "{\"amountPaise\":" + total + ",\"chargePaise\":" + (163685 + 29463) + ",\"accountId\":" + account("ICICI") + "}");
        assertThat(balance("ICICI")).isEqualTo(10000000 - total);
        Answer all = ok("GET", "/api/loans", null);
        assertThat(all.num("$.leftPaise")).isZero();
        assertThat(all.<List<Object>>get("$.open")).isEmpty();
        assertThat(all.<String>get("$.over[0].overOn")).isEqualTo("2027-01-10");
        assertThat(ok("GET", "/api/dues", null).<List<Object>>get("$.items")).isEmpty();
        problem(400, pay(id, 5, ""));

        ok("DELETE", "/api/loans/" + id + "/changes/" + one(id).num("$.events[0].id"), null);
        assertThat(one(id).num("$.loan.leftPaise")).isEqualTo(4092135);
        assertThat(balance("ICICI")).isEqualTo(10000000);
    }

    @Test
    void theLastEmiEndsTheLoan() throws Exception {
        long id = loan("Phone", 12000, "0", 3, 400000, "2026-11-12", 2);
        ok("POST", "/api/loans/" + id + "/paid", "{\"number\":3}");
        assertThat(one(id).<String>get("$.loan.overOn")).isEqualTo("2027-01-10");
        assertThat(one(id).<Object>get("$.close")).isNull();
        ok("POST", "/api/loans/" + id + "/undo", null);
        assertThat(one(id).num("$.loan.next.number")).isEqualTo(3);
    }

    // The money that came with it

    @Test
    void borrowedMoneyIsNotIncome() throws Exception {
        long sms = add("INCOME", 49000, "ICICI", "Salary", "").num("$.id");
        assertThat(home().num("$.month.incomePaise")).isEqualTo(4900000);
        long id = ok("POST", "/api/loans", json("Personal loan", 50000, "16", 12, 453700, "2027-02-05", 0, ",\"money\":{\"accountId\":" + account("ICICI") + ",\"amountPaise\":4900000}")).num("$.id");
        assertThat(balance("ICICI")).as("the entry the bank had reported").isEqualTo(10000000 + 4900000);
        assertThat(home().num("$.month.incomePaise")).isZero();
        assertThat(worth()).as("poorer by the fee").isEqualTo(10000000 - 100000);
        ok("DELETE", "/api/loans/" + id, null);
        assertThat(db.sql("select type from txn where id = ?").param(sms).query(String.class).single()).isEqualTo("INCOME");
        ok("POST", "/api/loans/" + id + "/restore", null);
        assertThat(worth()).isEqualTo(10000000 - 100000);

        long other = ok("POST", "/api/loans", json("Second loan", 20000, "16", 12, 181500, "2027-02-05", 0, ",\"money\":{\"accountId\":" + account("slice") + ",\"amountPaise\":2000000}")).num("$.id");
        assertThat(balance("slice")).isEqualTo(2000000);
        ok("DELETE", "/api/loans/" + other, null);
        assertThat(balance("slice")).as("no loan, no money").isZero();
        ok("POST", "/api/loans/" + other + "/restore", null);
        assertThat(balance("slice")).isEqualTo(2000000);
        problem(400, send("POST", "/api/loans", json("Old", 20000, "16", 12, 181500, "2026-12-05", 1, ",\"money\":{\"accountId\":" + account("slice") + ",\"amountPaise\":2000000}")));
    }

    // Other screens

    @Test
    void theEmiIsInDuesHomeAndAfford() throws Exception {
        long before = ok("GET", "/api/afford", null).num("$.freePaise");
        long id = laptop();
        Answer dues = ok("GET", "/api/dues", null);
        assertThat(dues.<List<String>>get("$.items[*].kind")).as("12 January; 12 February is after 30 days").containsExactly("EMI");
        assertThat(dues.num("$.items[0].id")).isEqualTo(id);
        assertThat(home().<List<String>>get("$.payNext[*].name")).containsExactly("Laptop");
        Answer afford = ok("GET", "/api/afford", null);
        assertThat(afford.num("$.emisPaise")).isEqualTo(EMI);
        assertThat(afford.num("$.freePaise")).isEqualTo(before - EMI);
    }

    @Test
    void theLoanIsInTheNetWorthAndItsLine() throws Exception {
        add("EXPENSE", 100, "ICICI", "Food", ",\"date\":\"2027-01-02\"");
        assertThat(worth()).isEqualTo(9990000);
        long id = laptop();
        Answer w = ok("GET", "/api/net-worth", null);
        assertThat(w.num("$.loansPaise")).isEqualTo(4092135);
        assertThat(w.num("$.totalPaise")).isEqualTo(9990000 - 4092135);
        assertThat(w.num("$.line[0].amountPaise")).as("the day before his first entry: a running loan was there before").isEqualTo(10000000 - 4092135);
        at("2027-01-12", "10:00");
        ok("POST", "/api/loans/" + id + "/paid", "{\"number\":5}");
        long interest = one(id).num("$.table[4].interest");
        assertThat(worth()).as("an EMI costs only its interest").isEqualTo(9990000 - 4092135 - interest);
        assertThat(ok("GET", "/api/net-worth", null).num("$.line[0].amountPaise")).as("the past does not move").isEqualTo(10000000 - 4092135);
    }

    @Test
    void oneYearAheadTakesOnlyTheInterest() throws Exception {
        send("PUT", "/api/daily-limit", "{\"amountPaise\":20000}");
        send("POST", "/api/bills", "{\"name\":\"Salary\",\"amountPaise\":3200000,\"categoryId\":%d,\"accountId\":%d,\"repeats\":\"MONTHLY\",\"nextDue\":\"2027-02-01\",\"remindDays\":3}".formatted(category("Salary"), account("ICICI")));
        Answer before = ok("GET", "/api/net-worth/year", null);
        long id = laptop();
        Answer after = ok("GET", "/api/net-worth/year", null);
        long interest = one(id).num("$.loan.interestLeftPaise");
        assertThat(after.num("$.loans.amountPaise")).isEqualTo(interest);
        assertThat(after.num("$.thenPaise")).isEqualTo(before.num("$.thenPaise") - 4092135 - interest);
    }

    @Test
    void theReminderComesBeforeTheEmiAndWarnsAboutTheBank() throws Exception {
        long id = laptop();
        send("PATCH", "/api/accounts/" + account("ICICI"), "{\"openingBalancePaise\":300000}");
        assertThat(one(id).num("$.loan.next.missingPaise")).isEqualTo(EMI - 300000);
        List<String> titles = ok("GET", "/api/notices", null).get("$[*].title");
        assertThat(titles).contains("Laptop, EMI in 2 days", "ICICI has too little for your EMI");
        at("2027-01-13", "10:00");
        titles = ok("GET", "/api/notices", null).get("$[*].title");
        assertThat(titles).contains("Did the EMI of Laptop go through?");
    }

    // Can I take this EMI?

    @Test
    void canITakeThisEmi() throws Exception {
        Answer nothing = ok("GET", "/api/emi-check?emiPaise=300000", null);
        assertThat(nothing.<String>get("$.answer")).isEqualTo("UNKNOWN");
        assertThat(nothing.<Boolean>get("$.needsSalary")).isTrue();
        send("PUT", "/api/daily-limit", "{\"amountPaise\":20000}");
        String bill = "{\"name\":\"%s\",\"amountPaise\":%d,\"categoryId\":%d,\"accountId\":%d,\"repeats\":\"%s\",\"nextDue\":\"2027-02-01\",\"remindDays\":3}";
        send("POST", "/api/bills", bill.formatted("Salary", 3200000, category("Salary"), account("ICICI"), "MONTHLY"));
        send("POST", "/api/bills", bill.formatted("Rent", 800000, category("Bills"), account("ICICI"), "MONTHLY"));
        send("POST", "/api/bills", bill.formatted("Insurance", 600000, category("Health"), account("ICICI"), "YEARLY"));
        laptop();
        Answer a = ok("GET", "/api/emi-check?emiPaise=300000", null);
        assertThat(a.num("$.incomePaise")).isEqualTo(3200000);
        assertThat(a.num("$.billsPaise")).as("rent, and a twelfth of the insurance").isEqualTo(850000);
        assertThat(a.num("$.emisPaise")).isEqualTo(EMI);
        assertThat(a.num("$.spendingPaise")).as("200 x 365 / 12").isEqualTo(608333);
        assertThat(a.num("$.leftPaise")).isEqualTo(3200000 - 850000 - EMI - 608333 - 300000);
        assertThat(a.num("$.emiPercent")).isEqualTo(27);
        assertThat(a.<String>get("$.answer")).isEqualTo("FITS");
        assertThat(a.<Object>get("$.saveMonths")).as("no price given").isNull();
        assertThat(ok("GET", "/api/emi-check?emiPaise=300000&amountPaise=3500000", null).num("$.saveMonths")).as("35,000 at 12,029.67 a month").isEqualTo(3);
        long most = a.num("$.mostPaise");
        assertThat(most).as("40% of 32,000 less the laptop").isEqualTo(3200000 * 40 / 100 - EMI);
        assertThat(ok("GET", "/api/emi-check?emiPaise=" + most, null).<String>get("$.answer")).isEqualTo("FITS");
        assertThat(ok("GET", "/api/emi-check?emiPaise=" + (most + 100), null).<String>get("$.answer")).isEqualTo("TIGHT");
        assertThat(ok("GET", "/api/emi-check?emiPaise=1300000", null).<String>get("$.answer")).isEqualTo("TOO_MUCH");
    }

    @Test
    void theCalculatorFindsTheMissingPart() throws Exception {
        Answer rate = ok("POST", "/api/loans/sum", "{\"amountPaise\":10000000,\"months\":12,\"rate\":10}");
        assertThat(rate.num("$.emiPaise")).isEqualTo(879200);
        assertThat(rate.num("$.interestPaise")).isEqualTo(549883);
        assertThat(rate.<List<Integer>>get("$.others[*].months")).containsExactly(9, 15);
        Answer flat = ok("POST", "/api/loans/sum", "{\"amountPaise\":10000000,\"months\":36,\"flatRate\":10}");
        assertThat(flat.<Double>get("$.rate")).as("flat 10% is really 17.92%").isBetween(17.9, 17.95);
        Answer exact = ok("POST", "/api/loans/sum", "{\"amountPaise\":20000000,\"months\":12,\"flatRate\":14}");
        assertThat(exact.<Integer>get("$.interestPaise") / 100.0).as("14% of 2,00,000 for a year").isCloseTo(28_000, within(0.5));
        Answer emi = ok("POST", "/api/loans/sum", "{\"amountPaise\":10000000,\"months\":12,\"emiPaise\":879200}");
        assertThat(emi.<Double>get("$.rate")).isBetween(9.99, 10.01);
        assertThat(emi.num("$.months")).isEqualTo(12);
        assertThat(ok("POST", "/api/loans/sum", "{\"amountPaise\":3000000,\"months\":7,\"emiPaise\":428600}").num("$.months")).as("no interest, a rounded EMI").isEqualTo(7);
        problem(400, send("POST", "/api/loans/sum", "{\"amountPaise\":10000000,\"months\":12,\"emiPaise\":500000}"));
        problem(400, send("POST", "/api/loans/sum", "{\"amountPaise\":10000000,\"months\":12}"));

        Answer free = ok("POST", "/api/loans/no-cost", "{\"pricePaise\":3000000,\"months\":6,\"rate\":15,\"feePaise\":19900,\"lostPaise\":100000}");
        assertThat(free.num("$.emiPaise")).isEqualTo(500000);
        assertThat(free.num("$.totalPaise")).isEqualTo(free.num("$.gstPaise") + 19900 + 3582 + 100000);
        assertThat(free.<Double>get("$.realRate")).isBetween(17.0, 17.6);
    }

    @Test
    void whichLoanToCloseFirst() throws Exception {
        assertThat(ok("GET", "/api/loans/order?extraPaise=0", null).num("$.loans")).isZero();
        long laptop = laptop();
        long phone = loan("Phone", 20000, "24", 12, 189100, "2026-12-15", 1);
        Answer o = ok("GET", "/api/loans/order?extraPaise=200000", null);
        assertThat(o.num("$.rate.ends[0].id")).as("24% first").isEqualTo(phone);
        assertThat(o.num("$.rate.interestPaise")).isLessThan(o.num("$.now.interestPaise"));
        assertThat(o.<List<Integer>>get("$.now.ends[*].id")).contains((int) laptop, (int) phone);
    }

    @Test
    void theTableAsAFile() throws Exception {
        assertThat(send("GET", "/api/loans/" + laptop() + "/table.xlsx", null).status()).isEqualTo(200);
    }

    @Test
    void wrongLoansAreRefusedWithPlainWords() throws Exception {
        assertThat(problem(400, send("POST", "/api/loans", json("X", 60000, "14", 12, 50000, "2026-09-12", 0, ""))).<String>get("$.message")).contains("never end");
        assertThat(problem(400, send("POST", "/api/loans", json("X", 60000, "14", 12, EMI, "2026-09-12", 12, ""))).<String>get("$.message")).contains("this loan is over");
        problem(400, send("POST", "/api/loans", json(" ", 60000, "14", 12, EMI, "2026-09-12", 0, "")));
        problem(400, send("POST", "/api/loans", json("X", 60000, "61", 12, EMI, "2026-09-12", 0, "")));
        assertThat(db.sql("select count(*) from loan").query(Long.class).single()).isZero();
        long id = laptop();
        ok("POST", "/api/loans/" + id + "/paid", "{\"number\":5}");
        problem(400, send("PUT", "/api/loans/" + id, json("Laptop", 60000, "14", 12, EMI, "2026-09-12", 3, "")));
        ok("PUT", "/api/loans/" + id, json("My laptop", 60000, "13", 12, EMI, "2026-09-12", 4, ""));
        assertThat(one(id).<String>get("$.loan.name")).isEqualTo("My laptop");
    }
}
