package app.money.backup;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * All of his data as lines of text: "A" is about the backup, "T" starts a table, "R" is one row, "E" is the end.
 * The database writes and reads each row itself, so an amount or a time never passes through another number type.
 */
@Component
class BackupFile {
    static final int FORMAT = 1;
    private static final int AT_ONCE = 500;
    private final JdbcClient db;
    private final Tables tables;
    private final JsonMapper json;

    BackupFile(JdbcClient db, Tables tables, JsonMapper json) {
        this.db = db;
        this.tables = tables;
        this.json = json;
    }

    /** version: of the tables. username: passkeys belong to a name. The rest of the user is his settings, never his password. */
    record About(String app, int format, int version, Instant madeAt, long entries, LocalDate lastDay, String username, String name, int monthStartDay,
                 boolean overspendUsesUndiyal, LocalDate undiyalStart) {}

    record Table(String name, List<String> columns) {}

    /** rows: each one as the database wrote it. */
    record Content(About about, Map<Table, List<String>> rows) {}

    /** One moment in time, also when an entry is saved in the middle. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public byte[] write(Instant now) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (Writer to = new OutputStreamWriter(new GZIPOutputStream(out), StandardCharsets.UTF_8)) {
            to.write("A" + json.writeValueAsString(about(now)) + "\n");
            for (var table : tables.inOrder().entrySet()) {
                to.write("T" + json.writeValueAsString(new Table(table.getKey(), table.getValue())) + "\n");
                db.sql("select row_to_json(t)::text from " + quoted(table.getKey()) + " t order by 1").withFetchSize(AT_ONCE).query(rs -> {
                    try {
                        to.write("R" + rs.getString(1) + "\n");
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
            }
            to.write("E\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    private About about(Instant now) {
        return db.sql("""
                        select (select count(*) from txn where deleted_at is null and type <> 'TRANSFER_IN'), (select max(txn_date) from txn where deleted_at is null),
                               username, display_name, month_start_day, overspend_uses_undiyal, undiyal_start from app_user""")
                .query((rs, n) -> new About("money", FORMAT, tables.version(), now, rs.getLong(1), rs.getObject(2, LocalDate.class), rs.getString(3), rs.getString(4), rs.getInt(5),
                        rs.getBoolean(6), rs.getObject(7, LocalDate.class))).single();
    }

    Content read(byte[] file) throws Safe.NotABackup {
        About about = null;
        Map<Table, List<String>> rows = new LinkedHashMap<>();
        List<String> current = null;
        boolean ended = false;
        try (var from = new BufferedReader(new InputStreamReader(new GZIPInputStream(new ByteArrayInputStream(file)), StandardCharsets.UTF_8))) {
            for (String line = from.readLine(); line != null && !line.isEmpty() && !ended; line = from.readLine()) {
                String rest = line.substring(1);
                switch (line.charAt(0)) {
                    case 'A' -> about = json.readValue(rest, About.class);
                    case 'T' -> rows.put(json.readValue(rest, Table.class), current = new java.util.ArrayList<>());
                    case 'R' -> {
                        if (current == null) throw new Safe.NotABackup();
                        current.add(rest);
                    }
                    case 'E' -> ended = true;
                    default -> throw new Safe.NotABackup();
                }
            }
        } catch (IOException | JacksonException e) {
            throw new Safe.NotABackup();
        }
        if (about == null || !ended) throw new Safe.NotABackup();
        return new Content(about, rows);
    }

    /** Replaces everything there is now. Tables and columns that this app does not know are left out, and the names in the file are never trusted. */
    @Transactional
    public void putBack(Content content) {
        About a = content.about();
        Map<String, List<String>> known = tables.inOrder();
        boolean sameUser = db.sql("select username from app_user").query(String.class).single().equals(a.username());
        if (!sameUser) List.of("user_entities", "user_credentials").forEach(known::remove);
        Map<String, Map.Entry<Table, List<String>>> inFile = new LinkedHashMap<>();
        for (var e : content.rows().entrySet()) if (known.containsKey(e.getKey().name())) inFile.put(e.getKey().name(), e);

        db.sql("truncate " + String.join(", ", inFile.keySet().stream().map(BackupFile::quoted).toList()) + " cascade").update();
        known.forEach((table, columns) -> {
            var there = inFile.get(table);
            if (there == null || there.getValue().isEmpty()) return;
            String names = String.join(", ", columns.stream().filter(there.getKey().columns()::contains).map(BackupFile::quoted).toList());
            db.sql("insert into %1$s (%2$s) overriding system value select %2$s from json_populate_recordset(null::%1$s, cast(? as json))".formatted(quoted(table), names))
                    .param("[" + String.join(",", there.getValue()) + "]").update();
        });
        for (String[] id : identities()) {
            if (inFile.containsKey(id[0])) {
                db.sql("select setval(pg_get_serial_sequence('%1$s', '%2$s'), coalesce(max(%2$s), 1), max(%2$s) is not null) from %1$s".formatted(id[0], id[1])).query(Long.class).single();
            }
        }
        db.sql("update app_user set display_name = ?, month_start_day = ?, overspend_uses_undiyal = ?, undiyal_start = ?")
                .param(a.name()).param(a.monthStartDay()).param(a.overspendUsesUndiyal()).param(a.undiyalStart()).update();
    }

    private List<String[]> identities() {
        return db.sql("select table_name, column_name from information_schema.columns where table_schema = current_schema() and is_identity = 'YES'")
                .query((rs, n) -> new String[] {rs.getString(1), rs.getString(2)}).list();
    }

    private static String quoted(String name) {
        return '"' + name.replace("\"", "\"\"") + '"';
    }
}
