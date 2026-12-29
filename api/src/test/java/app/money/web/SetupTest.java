package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** The first setup: what is there counts as done by itself, and he can skip any step. */
@ExtendWith(OutputCaptureExtension.class)
class SetupTest extends ApiTest {

    private List<String> steps(String what) throws Exception {
        return send("GET", "/api/setup", null).get("$[?(@." + what + "==true)].step");
    }

    @Test
    void eachStepIsDoneWhenTheThingIsThere() throws Exception {
        assertThat(send("GET", "/api/setup", null).<List<String>>get("$[*].step")).containsExactly("BALANCES", "SALARY", "BILLS", "LIMIT", "FACE", "NOTIFY", "SMS", "BACKUP");
        assertThat(steps("done")).isEmpty();
        assertThat(home().<String>get("$.ask.kind")).isEqualTo("SETUP");

        send("PATCH", "/api/accounts/" + account("ICICI"), "{\"balancePaise\":2500000}");
        assertThat(steps("done")).containsExactly("BALANCES");
        String bill = "{\"name\":\"%s\",\"amountPaise\":%d,\"categoryId\":%d,\"accountId\":" + account("ICICI") + ",\"repeats\":\"MONTHLY\",\"nextDue\":\"2027-01-31\",\"remindDays\":3}";
        send("POST", "/api/bills", bill.formatted("Salary", 5_000_000, category("Salary")));
        assertThat(steps("done")).containsExactly("BALANCES", "SALARY");
        assertThat(home().<String>get("$.ask.kind")).as("two money steps are still open").isEqualTo("SETUP");
        send("POST", "/api/bills", bill.formatted("Rent", 800_000, category("Bills")));
        send("PUT", "/api/daily-limit", "{\"amountPaise\":50000}");
        assertThat(steps("done")).containsExactly("BALANCES", "SALARY", "BILLS", "LIMIT");
        assertThat(home().<Object>get("$.ask")).isNull();
    }

    @Test
    void heCanSkipAndComeBack() throws Exception {
        for (String step : List.of("BALANCES", "BILLS", "LIMIT")) send("POST", "/api/setup/" + step + "/skip", null);
        assertThat(steps("skipped")).containsExactly("BALANCES", "BILLS", "LIMIT");
        assertThat(home().<String>get("$.ask.kind")).as("only the salary is open").isEqualTo("SALARY");
        send("POST", "/api/setup/SALARY/skip", null);
        assertThat(home().<Object>get("$.ask")).as("he said no, so nobody asks again").isNull();
        send("DELETE", "/api/setup/LIMIT/skip", null);
        assertThat(steps("skipped")).containsExactly("BALANCES", "SALARY", "BILLS");
        assertThat(send("POST", "/api/setup/NONSENSE/skip", null).status()).isEqualTo(400);
    }

    @Test
    void theBalanceOfNowFitsWhatHeAlreadyTyped() throws Exception {
        add("EXPENSE", 300, "ICICI", "Food", "");
        add("INCOME", 1_000, "ICICI", "Salary", "");
        send("PATCH", "/api/accounts/" + account("ICICI"), "{\"balancePaise\":1234567}");
        assertThat(balance("ICICI")).isEqualTo(1_234_567);
        add("EXPENSE", 100, "ICICI", "Food", "");
        assertThat(balance("ICICI")).isEqualTo(1_224_567);
        assertThat(db.sql("select opening_balance from account where name = 'ICICI'").query(Long.class).single()).isEqualTo(1_234_567 - 70_000);
    }

    @Test
    void aBrokenScreenIsLoggedWithoutAnythingPrivate(CapturedOutput out) throws Exception {
        send("POST", "/api/problems", "{\"kind\":\"TypeError\",\"page\":\"/history/4821\",\"at\":\"assets/index-abc.js:12:345\"}");
        assertThat(out).contains("A screen broke: TypeError on /history/N at assets/index-abc.js:12:345");
        send("POST", "/api/problems", "{\"kind\":\"Rent 8000\\n2027-01-01 ERROR false line\",\"page\":null,\"at\":null}");
        assertThat(out).contains("A screen broke: Rent80002027-01-01ERRORfalseline on ? at ?").doesNotContain("false line");
        for (int i = 0; i < 40; i++) send("POST", "/api/problems", "{\"kind\":\"Again\"}");
        assertThat(out.toString().split("A screen broke: Again", -1).length - 1).as("at most 30 an hour").isLessThanOrEqualTo(30);
    }
}
