package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class UndiyalApiTest extends ApiTest {

    void limit(int rupees) throws Exception {
        assertThat(send("PUT", "/api/daily-limit", "{\"amountPaise\":" + rupees * 100 + "}").status()).isEqualTo(200);
    }

    long pot() throws Exception {
        return send("GET", "/api/undiyal", null).num("$.totalPaise") / 100;
    }

    @Test
    void midnightInIndiaSplitsTheDays() throws Exception {
        limit(400);
        at("2027-01-10", "23:59");
        add("EXPENSE", 100, "Cash", "Food", "");
        assertThat(pot()).as("today waits until midnight").isZero();
        at("2027-01-11", "00:01");
        add("EXPENSE", 150, "Cash", "Food", "");
        assertThat(pot()).isEqualTo(300);
        assertThat(home().num("$.today.leftPaise")).isEqualTo(25000);
        assertThat(home().num("$.undiyal.yesterdayPaise")).isEqualTo(30000);
    }

    @Test
    void lateEntryEditAndDeleteCorrectOldDays() throws Exception {
        limit(400);
        at("2027-01-12", "09:00");
        assertThat(pot()).isEqualTo(800);
        long id = add("EXPENSE", 50, "Cash", "Food", ",\"date\":\"2027-01-10\"").num("$.id");
        assertThat(pot()).isEqualTo(750);
        send("PATCH", "/api/transactions/" + id, "{\"amountPaise\":10000}");
        assertThat(pot()).isEqualTo(700);
        send("DELETE", "/api/transactions/" + id, null);
        assertThat(pot()).isEqualTo(800);
    }

    @Test
    void transferBillAndLendingDoNotTouchIt() throws Exception {
        limit(400);
        add("TRANSFER_OUT", 5000, "ICICI", null, ",\"toAccountId\":" + account("Cash"));
        add("EXPENSE", 900, "ICICI", "Bills", "");
        add("LENT", 200, "ICICI", null, "");
        assertThat(home().num("$.today.spentPaise")).isZero();
        at("2027-01-11", "09:00");
        assertThat(pot()).isEqualTo(400);
    }

    @Test
    void newLimitKeepsOldDays() throws Exception {
        limit(400);
        at("2027-01-11", "09:00");
        limit(600);
        assertThat(pot()).isEqualTo(400);
        at("2027-01-12", "09:00");
        assertThat(pot()).isEqualTo(1000);
    }

    @Test
    void overspending() throws Exception {
        limit(400);
        at("2027-01-11", "09:00");
        add("EXPENSE", 550, "Cash", "Food", "");
        assertThat(home().num("$.today.leftPaise")).isZero();
        assertThat(home().num("$.today.overPaise")).isEqualTo(15000);
        at("2027-01-12", "09:00");
        assertThat(pot()).isEqualTo(250);
        send("PATCH", "/api/settings", "{\"overspendUsesUndiyal\":false}");
        assertThat(pot()).isEqualTo(400);
    }

    @Test
    void moveToSavingsAndUndo() throws Exception {
        limit(400);
        at("2027-01-11", "09:00");
        assertThat(send("POST", "/api/undiyal/moves", "{\"amountPaise\":50000}").status()).isEqualTo(400);
        long id = send("POST", "/api/undiyal/moves", "{\"amountPaise\":30000}").num("$.id");
        assertThat(pot()).isEqualTo(100);
        at("2027-01-12", "09:00");
        assertThat(pot()).isEqualTo(500);
        send("DELETE", "/api/undiyal/moves/" + id, null);
        assertThat(pot()).isEqualTo(800);
    }

    @Test
    void midnightJobSavesACopy() throws Exception {
        limit(400);
        at("2027-01-13", "00:00");
        send("POST", "/api/test/midnight", null);
        send("POST", "/api/test/midnight", null);
        assertThat(db.sql("select total from undiyal_day order by day").query(Long.class).list()).containsExactly(40000L, 80000L, 120000L);
    }
}
