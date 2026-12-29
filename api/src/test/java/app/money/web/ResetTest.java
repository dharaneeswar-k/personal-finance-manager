package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;

class ResetTest extends ApiTest {
    /** The login and what belongs to this phone or server. */
    private static final Set<String> KEPT = Set.of("app_user", "spring_session", "spring_session_attributes", "user_entities", "user_credentials",
            "push_key", "push_device", "ingest_token", "backup_log", "backup_lock", "backup_token", "fund_scheme", "gold_fund", "outside_number", "flyway_schema_history");

    @Autowired DataSource source;

    @Test
    void afterAResetItIsTheSameAsANewDatabase() throws Exception {
        add("EXPENSE", 50, "Cash", "Food", "");
        send("PUT", "/api/daily-limit", "{\"amountPaise\":50000}");
        send("PATCH", "/api/settings", "{\"monthStartDay\":5,\"overspendUsesUndiyal\":false}");
        send("PATCH", "/api/categories/" + category("Fun"), "{\"name\":\"Party\"}");
        send("POST", "/api/accounts", "{\"name\":\"Extra\",\"type\":\"BANK\",\"openingBalancePaise\":100}");
        db.sql("delete from favourite").update();
        db.sql("insert into setup_skip values ('face')").update();
        db.sql("insert into coach_phrase values ('chai', 'FOOD', '2027-01-10')").update();
        db.sql("insert into ingest_token (token_hash, created_at) values ('keep-me', now())").update();
        String hash = db.sql("select password_hash from app_user").query(String.class).single();

        assertThat(reset("test-password-1").status()).isEqualTo(200);

        Flyway.configure().dataSource(source).schemas("fresh").load().migrate();
        var fresh = rows("fresh");
        db.sql("drop schema fresh cascade").update(); // other tests look at all tables
        assertThat(rows("public")).isEqualTo(fresh);
        assertThat(send("GET", "/api/settings", null).body()).isEqualTo("{\"monthStartDay\":1,\"overspendUsesUndiyal\":true,\"dailyLimitPaise\":null}");
        assertThat(db.sql("select undiyal_start is null from app_user").query(Boolean.class).single()).isTrue();
        assertThat(db.sql("select password_hash from app_user").query(String.class).single()).isEqualTo(hash);
        assertThat(db.sql("select count(*) from ingest_token").query(Long.class).single()).isEqualTo(1);
        assertThat(add("EXPENSE", 20, "Cash", "Food", "").status()).as("it can be used at once").isEqualTo(200);
    }

    /** A new table has to be chosen for one of the two lists. */
    @Test
    void everyTableIsEmptiedOrKeptOnPurpose() throws Exception {
        String sql = new ClassPathResource("db/reset.sql").getContentAsString(StandardCharsets.UTF_8);
        String names = sql.substring(sql.indexOf("truncate ") + 9, sql.indexOf(" restart identity"));
        assertThat(rows("public").keySet()).containsExactlyInAnyOrder(names.split(",\\s*"));
    }

    @Test
    void aWrongPasswordDeletesNothing() throws Exception {
        add("EXPENSE", 50, "Cash", "Food", "");
        assertThat(reset("wrong").status()).isEqualTo(400);
        assertThat(reset("").status()).isEqualTo(400);
        assertThat(db.sql("select count(*) from txn").query(Long.class).single()).isEqualTo(1);
        assertThat(reset("test-password-1").status()).isEqualTo(200);
        assertThat(db.sql("select count(*) from txn").query(Long.class).single()).isZero();
    }

    private Answer reset(String password) throws Exception {
        return send("POST", "/api/settings/reset", "{\"password\":\"" + password + "\"}");
    }

    private Map<String, List<String>> rows(String schema) {
        Map<String, List<String>> all = new TreeMap<>();
        for (String table : db.sql("select table_name from information_schema.tables where table_schema = ?").param(schema).query(String.class).list()) {
            String row = table.equals("merchant_rule") ? "to_jsonb(t) - 'id'" : "to_jsonb(t)"; // Postgres fills these in any order
            if (!KEPT.contains(table)) all.put(table, db.sql("select (" + row + ")::text from " + schema + "." + table + " t order by 1").query(String.class).list());
        }
        return all;
    }
}
