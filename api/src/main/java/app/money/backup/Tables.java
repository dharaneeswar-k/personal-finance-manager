package app.money.backup;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Which tables a backup holds, asked from the database itself, so a new table can not be forgotten. */
@Component
class Tables {
    /** Not his money, or something that belongs to one server only. app_user is handled by hand, because his password must stay out. */
    private static final Set<String> LEFT_OUT = Set.of("flyway_schema_history", "spring_session", "spring_session_attributes", "app_user", "backup_lock", "backup_token", "backup_log",
            "fund_scheme"); // 14,000 public fund prices, read again every day
    private final JdbcClient db;

    Tables(JdbcClient db) {
        this.db = db;
    }

    /** Each table with its columns. A table comes after every table it points to, so its rows can be put back in this order. */
    Map<String, List<String>> inOrder() {
        Map<String, List<String>> columns = new LinkedHashMap<>();
        db.sql("""
                select c.table_name, c.column_name from information_schema.columns c join information_schema.tables t using (table_schema, table_name)
                where c.table_schema = current_schema() and t.table_type = 'BASE TABLE' order by c.table_name, c.ordinal_position""")
                .query(rs -> {
                    if (!LEFT_OUT.contains(rs.getString(1))) columns.computeIfAbsent(rs.getString(1), t -> new ArrayList<>()).add(rs.getString(2));
                });
        Map<String, Set<String>> needs = new HashMap<>();
        db.sql("""
                select a.relname, b.relname from pg_constraint k join pg_class a on a.oid = k.conrelid join pg_class b on b.oid = k.confrelid
                where k.contype = 'f' and k.connamespace = current_schema()::regnamespace""")
                .query(rs -> {
                    if (!rs.getString(1).equals(rs.getString(2))) needs.computeIfAbsent(rs.getString(1), t -> new HashSet<>()).add(rs.getString(2));
                });
        Map<String, List<String>> out = new LinkedHashMap<>();
        while (out.size() < columns.size()) {
            int before = out.size();
            columns.forEach((table, names) -> {
                if (!out.containsKey(table) && out.keySet().containsAll(needs.getOrDefault(table, Set.of()))) out.put(table, names);
            });
            if (out.size() == before) throw new IllegalStateException("These tables point at each other in a circle");
        }
        return out;
    }

    /** The version of the tables, from their file names: V13 is 13. */
    int version() {
        return db.sql("select max(version::int) from flyway_schema_history where success and version is not null").query(Integer.class).single();
    }
}
