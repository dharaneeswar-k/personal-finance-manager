package app.money.web;

import static app.money.sms.ParserTest.ICICI_CREDIT;
import static app.money.sms.ParserTest.ICICI_DEBIT;
import static app.money.sms.ParserTest.SLICE_CREDIT;
import static app.money.sms.ParserTest.SLICE_DEBIT;
import static app.money.sms.ParserTest.UNION_DEBIT;
import static app.money.sms.ParserTest.UNION_MOBILE;
import static app.money.sms.ParserTest.UNION_NEFT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import app.money.sms.SmsInbox;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class SmsApiTest extends ApiTest {
    @Autowired SmsInbox inbox;
    @Autowired JsonMapper json;
    String token;

    @BeforeEach
    void key() throws Exception {
        token = send("POST", "/api/sms/token", null).get("$.token");
    }

    /** The way the Shortcut sends it: the key only, no login and no CSRF. */
    Answer sms(String text) throws Exception {
        return raw(token, json.writeValueAsString(java.util.Map.of("text", text)));
    }

    Answer raw(String key, String body) throws Exception {
        var req = post("/api/ingest/sms").contentType(MediaType.APPLICATION_JSON).content(body);
        if (key != null) req.header("Authorization", "Bearer " + key);
        var res = mvc.perform(req).andReturn().getResponse();
        return new Answer(res.getStatus(), res.getContentAsString());
    }

    void says(String text, String word) throws Exception {
        Answer a = sms(text);
        assertThat(a.status()).isEqualTo(202);
        assertThat(a.body()).isEqualTo(word);
    }

    Answer toCheck() throws Exception {
        return send("GET", "/api/transactions/to-check", null);
    }

    long count(String table) {
        return db.sql("select count(*) from " + table).query(Long.class).single();
    }

    @Test
    void everySampleStyleIsSaved() throws Exception {
        says(UNION_DEBIT, "to-check");
        says(UNION_NEFT, "to-check");
        says(UNION_MOBILE, "to-check");
        says(ICICI_CREDIT, "to-check");
        says(ICICI_DEBIT, "saved"); // Swiggy is in the seed rules
        assertThat(balance("Union Bank")).isEqualTo(900000 + 50000 - 250050);
        assertThat(balance("ICICI")).isEqualTo(100 - 125000);
        assertThat(home().num("$.toCheckCount")).isEqualTo(4);
        Answer history = send("GET", "/api/transactions?q=swiggy", null);
        assertThat(history.<String>get("$.days[0].items[0].category")).isEqualTo("Food");
        assertThat(history.<String>get("$.days[0].date")).isEqualTo("2027-01-09");
        assertThat(send("GET", "/api/sms/setup", null).<String>get("$.lastResult")).isEqualTo("saved");
    }

    @Test
    void theSameMessageTwiceIsOneEntry() throws Exception {
        says(ICICI_DEBIT, "saved");
        says(ICICI_DEBIT, "duplicate");
        at("2027-01-10", "12:00");
        says(ICICI_DEBIT.replace(" ", "  "), "duplicate");
        assertThat(count("txn")).isEqualTo(1);
        long id = db.sql("select id from txn").query(Long.class).single();
        send("DELETE", "/api/transactions/" + id, null);
        says(ICICI_DEBIT, "duplicate"); // one he deleted does not come back
        says(ICICI_DEBIT.replace("222233334444", "222233335555"), "saved"); // the same amount and shop, but another payment
        assertThat(balance("ICICI")).isEqualTo(-125000);
    }

    @Test
    void bothAutomationsAtTheSameMomentMakeOneEntry() throws Exception {
        try (var pool = Executors.newFixedThreadPool(4)) {
            Callable<Answer> send = () -> sms(ICICI_DEBIT);
            for (var f : pool.invokeAll(List.of(send, send, send, send))) assertThat(f.get().status()).isEqualTo(202);
        }
        assertThat(count("txn")).isEqualTo(1);
    }

    @Test
    void anOtpLeavesNoTrace(CapturedOutput output) throws Exception {
        says("918273 is your OTP for Rs 777.00 at SHOPX from ICICI Bank Account XX123. Never share OTP.", "ignored");
        says("Use 918273 to pay Rs 777.00 at SHOPX, ICICI Bank. Never share OTP.", "ignored");
        assertThat(count("sms_inbox") + count("txn")).isZero();
        says(ICICI_DEBIT, "saved");
        sms("ICICI Bank Acct XX123 debited Rs 777.00 in a new way to SHOPX");
        assertThat(output.getAll()).doesNotContain("918273", "777", "SHOPX", "SWIGGY", "1,250", "222233334444", token);
    }

    @Test
    void messagesWithoutMoneyMovingAreIgnored() throws Exception {
        says("Rs 500 will be debited from your ICICI Bank account XX123 on 15-Jan-27", "ignored");
        says("Your payment of Rs 500 to SWIGGY failed - Union Bank of India", "ignored");
        says("Win Rs 500 cashback on your next order!", "ignored");
        says("hello", "ignored");
        assertThat(count("sms_inbox") + count("txn")).isZero();
    }

    @Test
    void anUnknownMessageWaitsForHimMasked() throws Exception {
        says("ICICI Bank Acct XX123 debited for Rs 250.00 on 09-Jan-27; RAVI KUMAR credited. UPI:123456789012", "to-check");
        says("Payment failed. Rs 80.00 reversed to your ICICI Bank account XX123", "to-check"); // money came back
        says("Dear Customer, your a/c XX999 is debited for Rs 60.00 -Some Bank", "to-check");
        assertThat(home().num("$.toCheckCount")).isEqualTo(3);
        Answer a = toCheck();
        assertThat(a.body()).contains("Rs 250.00").doesNotContain("123456789012", "XX123", "XX999");
        assertThat(count("txn")).isZero();

        clock.set(now().plus(java.time.Duration.ofDays(31)));
        inbox.forgetOldText();
        assertThat(toCheck().<Object>get("$.messages[0].text")).isNull();
        send("POST", "/api/sms/messages/" + toCheck().num("$.messages[0].id") + "/done", null);
        assertThat(home().num("$.toCheckCount")).isEqualTo(2);
    }

    @Test
    void alwaysSortsTheNextOneByItself() throws Exception {
        String shop = ICICI_DEBIT.replace("SWIGGY", "ANNA TEA STALL");
        says(shop, "to-check");
        long id = toCheck().num("$.payments[0].entry.id");
        Answer bad = send("POST", "/api/transactions/" + id + "/answer", "{\"categoryId\":" + category("Salary") + "}");
        assertThat(bad.status()).isEqualTo(404);
        send("POST", "/api/transactions/" + id + "/answer", "{\"categoryId\":" + category("Fun") + ",\"always\":true}");
        assertThat(home().num("$.toCheckCount")).isZero();
        says(shop.replace("222233334444", "222233336666"), "saved");
        assertThat(send("GET", "/api/rules", null).<String>get("$[0].category")).isEqualTo("Fun");
        assertThat(count("category_feedback")).isEqualTo(1);
        send("DELETE", "/api/rules/" + send("GET", "/api/rules", null).num("$[0].id"), null);
        says(shop.replace("222233334444", "222233337777"), "to-check");
    }

    @Test
    void ownTransferWithTheSameReferenceIsJoined() throws Exception {
        says(ICICI_DEBIT.replace("1,250.00", "500.00").replace("SWIGGY", "MR RAVI").replace("222233334444", "444455556666"), "to-check");
        says(UNION_MOBILE.replace("17:55:29", "23:55:29"), "saved");
        Answer h = home();
        assertThat(h.num("$.toCheckCount")).isZero();
        assertThat(h.num("$.month.spentPaise")).isZero();
        assertThat(h.num("$.month.incomePaise")).isZero();
        assertThat(balance("ICICI")).isEqualTo(-50000);
        assertThat(balance("Union Bank")).isEqualTo(50000);
    }

    Answer email(String text, String at) throws Exception {
        return raw(token, json.writeValueAsString(java.util.Map.of("text", text, "at", at)));
    }

    @Test
    void sliceEmailTakesItsTimeFromTheEmail() throws Exception {
        assertThat(email(SLICE_CREDIT, "2027-01-09T10:39:00Z").body()).isEqualTo("to-check");
        assertThat(email(SLICE_CREDIT, "2027-01-09T10:39:00Z").body()).isEqualTo("duplicate");
        assertThat(toCheck().<String>get("$.payments[0].entry.at")).startsWith("2027-01-09T10:39");
        assertThat(balance("slice")).isEqualTo(100);
        // The email came after midnight, or its time makes no sense: the bank's day stays, at noon
        assertThat(email(SLICE_CREDIT.replace("666677778888", "666677770000"), "2027-01-10T01:00:00Z").body()).isEqualTo("to-check");
        assertThat(email(SLICE_CREDIT.replace("666677778888", "666677771111"), "yesterday").body()).isEqualTo("to-check");
        assertThat(db.sql("select count(*) from txn where txn_at = timestamptz '2027-01-09 12:00+05:30'").query(Long.class).single()).isEqualTo(2);
    }

    @Test
    void theLogSaysWhichBankAndWhyButNothingPrivate(CapturedOutput output) throws Exception {
        email(SLICE_CREDIT, "2027-01-09T10:39:00Z");
        email(SLICE_CREDIT.replace("RRN", "Ref id"), "2027-01-09T10:39:00Z");
        says(ICICI_DEBIT, "saved");
        assertThat(output.getAll()).contains("Bank email received: to-check", "SLICE money in, category not known",
                "SLICE, could not read it, not found: name, RRN", "ICICI money out, category known", "Bank SMS received: saved");
        assertThat(output.getAll()).doesNotContain("RAVI", "666677778888", "500.92", "4321", "09-Jan-27", "SWIGGY");
    }

    @Test
    void sliceToIciciIsOneTransfer() throws Exception {
        says(ICICI_CREDIT.replace("1.00", "1,250.50"), "to-check");
        assertThat(email(SLICE_DEBIT, "2027-01-09T18:25:00Z").body()).isEqualTo("saved");
        assertThat(home().num("$.toCheckCount")).isZero();
        assertThat(home().num("$.month.spentPaise")).isZero();
        assertThat(home().num("$.month.incomePaise")).isZero();
        assertThat(balance("slice")).isEqualTo(-125050);
        assertThat(balance("ICICI")).isEqualTo(125050);
    }

    @Test
    void equalAmountsWithoutTheSameReferenceAreOnlyAsked() throws Exception {
        says(UNION_MOBILE.replace("17:55:29", "23:00:00"), "to-check");
        says(ICICI_DEBIT.replace("1,250.00", "500.00"), "to-check"); // a known shop, but it may be a transfer
        Answer a = toCheck();
        assertThat(a.<String>get("$.payments[0].maybeTransfer.account")).isEqualTo("Union Bank");
        send("POST", "/api/transactions/link-transfer", "{\"outId\":%d,\"inId\":%d}".formatted(
                a.num("$.payments[0].entry.id"), a.num("$.payments[1].entry.id")));
        assertThat(home().num("$.toCheckCount")).isZero();
        assertThat(home().num("$.month.spentPaise")).isZero();
    }

    @Test
    void markedAsTransferBeforeTheOtherBankWrites() throws Exception {
        says(ICICI_DEBIT.replace("1,250.00", "500.00").replace("222233334444", "444455556666"), "saved");
        long id = db.sql("select id from txn").query(Long.class).single();
        send("POST", "/api/transactions/link-transfer", "{\"id\":%d,\"otherAccountId\":%d}".formatted(id, account("Union Bank")));
        says(UNION_MOBILE, "saved");
        says(UNION_MOBILE, "duplicate");
        assertThat(count("txn")).isEqualTo(2);
        assertThat(balance("Union Bank")).isEqualTo(50000);
    }

    @Test
    void oneHeTypedAlreadyKeepsHisNote() throws Exception {
        add("EXPENSE", 1250, "ICICI", "Family", ",\"note\":\"Dinner for all\"");
        says(ICICI_DEBIT, "to-check");
        Answer a = toCheck();
        long typed = a.num("$.payments[0].maybeSame.id"), copy = a.num("$.payments[0].entry.id");
        assertThat(send("POST", "/api/transactions/" + copy + "/same-as/" + typed, null).status()).isEqualTo(200);
        assertThat(balance("ICICI")).isEqualTo(-125000);
        assertThat(send("GET", "/api/transactions/" + typed, null).<String>get("$.note")).isEqualTo("Dinner for all");
        assertThat(home().num("$.toCheckCount")).isZero();
        at("2027-01-10", "12:00");
        says(ICICI_DEBIT, "duplicate");
    }

    @Test
    void refundLowersSpending() throws Exception {
        says(ICICI_DEBIT, "saved");
        says(ICICI_CREDIT, "to-check");
        long id = toCheck().num("$.payments[0].entry.id");
        send("POST", "/api/transactions/" + id + "/answer", "{\"categoryId\":" + category("Food") + ",\"refund\":true}");
        assertThat(home().num("$.month.spentPaise")).isEqualTo(124900);
        assertThat(home().num("$.month.incomePaise")).isZero();
    }

    @Test
    void theBanksBalanceIsOnlyCompared() throws Exception {
        says(UNION_DEBIT, "to-check");
        String union = "$[?(@.name=='Union Bank')]";
        Answer a = send("GET", "/api/accounts", null);
        assertThat(a.<List<Number>>get(union + ".bankOffPaise").getFirst().longValue()).isEqualTo(500025 + 250050);
        assertThat(a.<List<String>>get(union + ".lastDigits")).containsExactly("1234");
        assertThat(balance("Union Bank")).isEqualTo(-250050);
        send("PATCH", "/api/accounts/" + account("Union Bank"), "{\"openingBalancePaise\":" + (500025 + 250050) + "}");
        assertThat(balance("Union Bank")).isEqualTo(500025);
        says(UNION_NEFT, "to-check");
        assertThat(send("GET", "/api/accounts", null).<List<Number>>get(union + ".bankOffPaise").getFirst().longValue()).isZero();
    }

    @Test
    void anotherAccountInTheSameBankIsNotGuessed() throws Exception {
        says(ICICI_DEBIT, "saved");
        says(ICICI_DEBIT.replace("XX123", "XX789").replace("222233334444", "222233338888"), "to-check");
        assertThat(count("txn")).isEqualTo(1);
        assertThat(toCheck().<List<Object>>get("$.messages")).hasSize(1);
    }

    @Test
    void onlyTheKeyOpensTheAddressAndOnlyThisAddress() throws Exception {
        String body = "{\"text\":\"hello\"}";
        assertThat(raw(null, body).status()).isEqualTo(401);
        assertThat(raw("wrong", body).status()).isEqualTo(401);
        assertThat(send("POST", "/api/ingest/sms", body).status()).as("a login is not a key").isEqualTo(401);
        var home = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/home")
                .header("Authorization", "Bearer " + token)).andReturn().getResponse();
        assertThat(home.getStatus()).as("a key is not a login").isEqualTo(401);
        String old = token;
        key();
        assertThat(raw(old, body).status()).isEqualTo(401);
        assertThat(raw(token, body).status()).isEqualTo(202);
        assertThat(db.sql("select token_hash from ingest_token").query(String.class).list()).doesNotContain(token);
    }

    @Test
    void badInputAndTooManyAreRefused() throws Exception {
        assertThat(raw(token, "not json").status()).isEqualTo(400);
        assertThat(raw(token, "{}").status()).isEqualTo(400);
        assertThat(raw(token, "{\"text\":5}").status()).isEqualTo(400);
        assertThat(sms("x".repeat(2001)).status()).isEqualTo(400);
        assertThat(sms("x".repeat(20_000)).status()).isEqualTo(400);
        at("2027-01-10", "15:00");
        for (int i = 0; i < 60; i++) assertThat(sms("hello").status()).isEqualTo(202);
        assertThat(sms("hello").status()).isEqualTo(429);
        at("2027-01-10", "15:01");
        assertThat(sms("hello").status()).isEqualTo(202);
    }
}
