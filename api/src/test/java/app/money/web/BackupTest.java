package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import jakarta.servlet.http.Cookie;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;

/** A backup that was never put back is only a hope. So every table gets a row, everything goes away, and every row has to come back the same. */
@TestPropertySource(properties = "app.database-ends-on=2027-01-27")
class BackupTest extends ApiTest {
    private static final String PASSWORD = "test-password-1";
    /** The same list as in Tables: what a backup leaves out on purpose. */
    private static final List<String> LEFT_OUT = List.of("flyway_schema_history", "spring_session", "spring_session_attributes", "app_user", "backup_lock", "backup_token", "backup_log", "fund_scheme");
    private static final String HARD_TEXT = "It's \"tea\" \\ {a,b}\nதேநீர் ☕ ₹";
    /** Where the first allowed value of each column does not go together with the others. */
    private static final Map<String, String> BY_HAND = Map.of("split_part.percent", "null", "txn.deleted_at", "null");

    private byte[] clean;

    @BeforeEach
    void keep() throws Exception {
        db.sql("delete from backup_lock").update();
        clean = backup(PASSWORD).getContentAsByteArray();
        db.sql("delete from backup_log").update();
    }

    /** The other tests share this database, and need the banks and categories that the app starts with. */
    @AfterEach
    void putCleanBack() throws Exception {
        assertThat(upload("/api/backup/put-back", clean, PASSWORD).status()).isEqualTo(200);
        clock.set(now().plusSeconds(3600)); // wrong passwords are forgotten
    }

    /** Made by this app on 10 January 2027 with made-up entries. Later versions must still be able to put it back. */
    @Test
    void aFileFromAnEarlierVersionStillComesBack() throws Exception {
        byte[] old = Files.readAllBytes(Path.of("../infra/tests/sample.moneybackup"));
        assertThat(upload("/api/backup/put-back", old, "sample-password-1").num("$.entries")).isEqualTo(2);
        assertThat(db.sql("select note from txn order by amount").query(String.class).list()).containsExactly("தேநீர்", "Lunch, with\nfriends");
        assertThat(db.sql("select amount from bill where name = 'Rent'").query(Long.class).single()).isEqualTo(800000);
    }

    @Test
    void everyRowOfEveryTableComesBack() throws Exception {
        List<String> tables = tables();
        db.sql("delete from push_key").update(); // it can hold only one
        tables.forEach(this::oneRow);
        db.sql("update app_user set display_name = 'Ravi K', month_start_day = 25, overspend_uses_undiyal = false, undiyal_start = '2026-12-01'").update();
        Map<String, List<String>> before = everything(tables);
        assertThat(before).allSatisfy((table, rows) -> assertThat(rows).as("a row in " + table).isNotEmpty());
        byte[] file = backup(PASSWORD).getContentAsByteArray();

        db.sql("truncate " + String.join(", ", tables) + " cascade").update();
        db.sql("update app_user set display_name = 'Someone', month_start_day = 1, overspend_uses_undiyal = true, undiyal_start = null").update();
        db.sql("insert into person (name) values ('Not in the backup')").update();
        String passwordBefore = db.sql("select password_hash from app_user").query(String.class).single();

        Answer look = upload("/api/backup/look", file, PASSWORD);
        assertThat(look.num("$.entries")).isEqualTo(1);
        assertThat(look.num("$.entriesNow")).isZero();
        assertThat(db.sql("select count(*) from txn").query(Long.class).single()).as("looking changes nothing").isZero();
        assertThat(upload("/api/backup/put-back", file, PASSWORD).num("$.entries")).isEqualTo(1);

        assertThat(everything(tables)).isEqualTo(before);
        assertThat(db.sql("select display_name || month_start_day || overspend_uses_undiyal || undiyal_start from app_user").query(String.class).single()).isEqualTo("Ravi K25false2026-12-01");
        assertThat(db.sql("select password_hash from app_user").query(String.class).single()).as("his password of now stays").isEqualTo(passwordBefore);
        tables.stream().filter(t -> !List.of("push_key").contains(t)).filter(this::hasIdentity).forEach(t ->
                assertThat(db.sql("select nextval(pg_get_serial_sequence('" + t + "', 'id')) > (select max(id) from " + t + ")").query(Boolean.class).single()).as("the next number of " + t).isTrue());
    }

    @Test
    void itWorksOnAfterwards() throws Exception {
        add("EXPENSE", 120, "ICICI", "Food", ",\"note\":\"Dosa\"");
        add("INCOME", 50_000, "ICICI", "Salary", "");
        String home = home().body(), list = send("GET", "/api/transactions", null).body();
        byte[] file = backup(PASSWORD).getContentAsByteArray();
        add("EXPENSE", 999, "ICICI", "Food", "");
        send("POST", "/api/coach/ask", "{\"text\":\"damage panna amount\",\"topic\":\"SPENT\"}");
        assertThat(upload("/api/backup/look", file, PASSWORD).num("$.entriesNow")).isEqualTo(3);
        assertThat(upload("/api/backup/put-back", file, PASSWORD).num("$.entries")).isEqualTo(2);
        assertThat(home().body()).isEqualTo(home);
        assertThat(send("GET", "/api/transactions", null).body()).isEqualTo(list);
        assertThat(send("POST", "/api/coach/ask", "{\"text\":\"damage panna amount\"}").<Object>get("$.topic")).as("what the coach learned after the backup is gone too").isNull();
        assertThat(add("EXPENSE", 10, "ICICI", "Food", "").status()).isEqualTo(200);
        assertThat(send("GET", "/api/backup", null).<String>get("$.last.kind")).isEqualTo("HAND");
    }

    @Test
    void aWrongPasswordOrFileChangesNothing() throws Exception {
        add("EXPENSE", 120, "ICICI", "Food", "");
        assertThat(backup("not my password").getStatus()).isEqualTo(400);
        byte[] file = backup(PASSWORD).getContentAsByteArray();
        assertThat(new String(file, java.nio.charset.StandardCharsets.ISO_8859_1)).doesNotContain("txn", "ICICI", "ravi");
        for (String path : List.of("/api/backup/look", "/api/backup/put-back")) {
            assertThat(upload(path, file, "not my password").<String>get("$.code")).isEqualTo("WRONG_PASSWORD");
            byte[] damaged = file.clone();
            damaged[damaged.length / 2] ^= 1;
            assertThat(upload(path, damaged, PASSWORD).status()).isEqualTo(400);
            assertThat(upload(path, java.util.Arrays.copyOf(file, file.length - 40), PASSWORD).status()).as("half a download").isEqualTo(400);
            assertThat(upload(path, "Date,Amount\n1 Jan,5".getBytes(), PASSWORD).<String>get("$.code")).isEqualTo("NOT_A_BACKUP");
            assertThat(upload(path, new byte[0], PASSWORD).status()).isEqualTo(400);
        }
        assertThat(send("GET", "/api/backup", null).num("$.entries")).isEqualTo(1);
    }

    @Test
    void aBackupOfANewerAppIsRefused() throws Exception {
        byte[] file;
        db.sql("insert into flyway_schema_history (installed_rank, version, description, type, script, installed_by, execution_time, success) values (999, '999', 'x', 'SQL', 'x', 'x', 1, true)").update();
        try {
            file = backup(PASSWORD).getContentAsByteArray();
        } finally {
            db.sql("delete from flyway_schema_history where installed_rank = 999").update();
        }
        assertThat(upload("/api/backup/put-back", file, PASSWORD).<String>get("$.code")).isEqualTo("NEWER");
    }

    @Test
    void theNightlyScriptGetsOnlyALockedFile() throws Exception {
        add("EXPENSE", 120, "ICICI", "Food", "");
        assertThat(script("GET", "/api/nightly-backup", "guess", null).getStatus()).isEqualTo(401);
        assertThat(send("POST", "/api/backup/nightly", "{\"password\":\"wrong\"}").status()).isEqualTo(400);
        String first = send("POST", "/api/backup/nightly", "{\"password\":\"" + PASSWORD + "\"}").get("$.key");
        String key = send("POST", "/api/backup/nightly", "{\"password\":\"" + PASSWORD + "\"}").get("$.key");
        assertThat(script("GET", "/api/nightly-backup", first, null).getStatus()).as("a new key stops the old one").isEqualTo(401);
        assertThat(script("GET", "/api/home", key, null).getStatus()).as("it opens nothing else").isEqualTo(401);
        assertThat(db.sql("select count(*) from backup_token where token_hash = ?").param(key).query(Long.class).single()).isZero();

        var file = script("GET", "/api/nightly-backup", key, null);
        assertThat(file.getHeader("Content-Disposition")).contains("money-2027-01-10.moneybackup");
        assertThat(upload("/api/backup/look", file.getContentAsByteArray(), PASSWORD).num("$.entries")).isEqualTo(1);
        assertThat(send("GET", "/api/backup", null).<Object>get("$.lastNightly")).as("not safe in his Drive yet").isNull();
        assertThat(script("POST", "/api/nightly-backup/done", key, "{\"bytes\":2048}").getStatus()).isEqualTo(200);
        assertThat(send("GET", "/api/backup", null).<String>get("$.lastNightly.kind")).isEqualTo("NIGHTLY");

        send("DELETE", "/api/backup/nightly", null);
        assertThat(script("GET", "/api/nightly-backup", key, null).getStatus()).isEqualTo(401);
    }

    @Test
    void aNewPasswordLocksTheNextBackup() throws Exception {
        String key = send("POST", "/api/backup/nightly", "{\"password\":\"" + PASSWORD + "\"}").get("$.key");
        byte[] old = script("GET", "/api/nightly-backup", key, null).getContentAsByteArray();
        assertThat(password(PASSWORD, "short").status()).isEqualTo(400);
        assertThat(password("not my password", "a new password 2").status()).isEqualTo(400);
        assertThat(password(PASSWORD, "a new password 2").status()).isEqualTo(200);
        try {
            byte[] next = script("GET", "/api/nightly-backup", key, null).getContentAsByteArray();
            assertThat(upload("/api/backup/look", next, "a new password 2").status()).isEqualTo(200);
            assertThat(upload("/api/backup/look", next, PASSWORD).status()).isEqualTo(400);
            assertThat(upload("/api/backup/look", old, PASSWORD).status()).as("an old file keeps its old password").isEqualTo(200);
        } finally {
            assertThat(password("a new password 2", PASSWORD).status()).isEqualTo(200);
        }
    }

    @Test
    void itSpeaksUpInTime() throws Exception {
        assertThat(titles()).as("nothing to save yet, but the database has an end").containsExactly("Your free database is deleted on 27 January");
        for (int i = 0; i < 20; i++) add("EXPENSE", 10 + i, "ICICI", "Food", "");
        assertThat(titles()).contains("You have no backup yet");
        String key = send("POST", "/api/backup/nightly", "{\"password\":\"" + PASSWORD + "\"}").get("$.key");
        script("POST", "/api/nightly-backup/done", key, "{\"bytes\":2048}");
        at("2027-01-13", "10:00");
        assertThat(titles()).contains("The nightly backup stopped");
        at("2027-01-27", "10:00");
        assertThat(titles()).contains("Your free database is deleted today");
    }

    private List<String> titles() throws Exception {
        return send("GET", "/api/notices", null).get("$..title");
    }

    private Answer password(String now, String next) throws Exception {
        return send("POST", "/api/auth/password", "{\"now\":\"" + now + "\",\"next\":\"" + next + "\"}");
    }

    private MockHttpServletResponse backup(String password) throws Exception {
        return mvc.perform(request(HttpMethod.POST, "/api/backup/file").with(user("ravi")).cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t")
                .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"" + password + "\"}")).andReturn().getResponse();
    }

    private MockHttpServletResponse script(String method, String path, String key, String json) throws Exception {
        var req = request(HttpMethod.valueOf(method), path).header("Authorization", "Bearer " + key);
        if (json != null) req.contentType(MediaType.APPLICATION_JSON).content(json);
        return mvc.perform(req).andReturn().getResponse();
    }

    private Answer upload(String path, byte[] file, String password) throws Exception {
        var res = mvc.perform(multipart(path).file(new MockMultipartFile("file", "x.moneybackup", null, file)).param("password", password)
                .with(user("ravi")).cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t")).andReturn().getResponse();
        return new Answer(res.getStatus(), res.getContentAsString());
    }

    /** Parents first, so that a row can point to one that is there. */
    private List<String> tables() {
        List<String> all = db.sql("select table_name from information_schema.tables where table_schema = 'public' and table_type = 'BASE TABLE' and table_name not in (:out) order by 1")
                .param("out", LEFT_OUT).query(String.class).list();
        List<String> ordered = new java.util.ArrayList<>();
        while (ordered.size() < all.size()) {
            for (String t : all) if (!ordered.contains(t) && ordered.containsAll(parents(t).values().stream().filter(p -> !p.equals(t)).toList())) ordered.add(t);
        }
        return ordered;
    }

    /** Column to the table it points to. */
    private Map<String, String> parents(String table) {
        Map<String, String> out = new HashMap<>();
        db.sql("""
                select a.attname, f.relname from pg_constraint k join pg_class t on t.oid = k.conrelid join pg_class f on f.oid = k.confrelid
                join pg_attribute a on a.attrelid = t.oid and a.attnum = k.conkey[1] where k.contype = 'f' and t.relname = ?""").param(table)
                .query(rs -> { out.put(rs.getString(1), rs.getString(2)); });
        return out;
    }

    private boolean hasIdentity(String table) {
        return db.sql("select count(*) from information_schema.columns where table_name = ? and column_name = 'id' and is_identity = 'YES'").param(table).query(Integer.class).single() == 1;
    }

    private Map<String, List<String>> everything(List<String> tables) {
        Map<String, List<String>> out = new TreeMap<>();
        tables.forEach(t -> out.put(t, db.sql("select t::text from " + t + " t order by 1").query(String.class).list()));
        return out;
    }

    private static final Pattern ONE_OF = Pattern.compile("\\(*(\\w+) = ANY \\(ARRAY\\['([^']+)'"), IS = Pattern.compile("^CHECK \\(\\((\\w+) = (\\d+)\\)\\)$");

    /** One row with something in every column. What a column allows is read from its own checks. */
    private void oneRow(String table) {
        Map<String, String> allowed = new HashMap<>();
        db.sql("select pg_get_constraintdef(k.oid) from pg_constraint k join pg_class t on t.oid = k.conrelid where k.contype = 'c' and t.relname = ?").param(table).query(String.class).list().forEach(check -> {
            for (Pattern p : List.of(ONE_OF, IS)) {
                Matcher m = p.matcher(check);
                if (m.find()) allowed.put(m.group(1), "'" + m.group(2) + "'");
            }
        });
        Map<String, String> parents = parents(table), row = new TreeMap<>();
        db.sql("select column_name, udt_name, is_identity from information_schema.columns where table_schema = 'public' and table_name = ?").param(table).query(rs -> {
            String column = rs.getString(1), type = rs.getString(2);
            if (rs.getString(3).equals("YES")) return;
            row.put(column, BY_HAND.getOrDefault(table + "." + column, allowed.getOrDefault(column, parents.containsKey(column)
                    ? "(select min(" + (parents.get(column).equals("user_entities") || !hasIdentity(parents.get(column)) ? key(parents.get(column)) : "id") + ") from " + parents.get(column) + ")"
                    : switch (type) {
                        case "text", "varchar", "bpchar" -> "'" + (column.equals("last4") || column.equals("code") ? "1234" : HARD_TEXT.replace("'", "''")) + "'";
                        case "int8" -> "9007199254740993"; // more than a double can hold: a rupee must not get lost on the way
                        case "int4" -> "5";
                        case "numeric" -> "7.10";
                        case "bool" -> "true";
                        case "date" -> "'2026-12-05'";
                        case "timestamptz", "timestamp" -> "'2026-12-05 23:59:59.123456+05:30'";
                        case "uuid" -> "'0f8fad5b-d9cb-469f-a165-70867728950e'";
                        case "bytea" -> "'\\x00ff5c27'";
                        default -> throw new IllegalStateException("A new kind of column: " + table + "." + column + " " + type);
                    })));
        });
        db.sql("insert into " + table + " (" + String.join(", ", row.keySet()) + ") values (" + String.join(", ", row.values()) + ")").update();
    }

    private String key(String table) {
        return db.sql("select a.attname from pg_constraint k join pg_class t on t.oid = k.conrelid join pg_attribute a on a.attrelid = t.oid and a.attnum = k.conkey[1] where k.contype = 'p' and t.relname = ?")
                .param(table).query(String.class).single();
    }
}
