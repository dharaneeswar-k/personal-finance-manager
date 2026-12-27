package app.money.undiyal;

import java.time.LocalDate;
import java.util.NavigableMap;
import java.util.TreeMap;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Every daily limit he has set and the day it started, so old days keep their old limit. */
@Component
public class DailyLimits {
    private final JdbcClient db;

    DailyLimits(JdbcClient db) {
        this.db = db;
    }

    public NavigableMap<LocalDate, Long> all() {
        NavigableMap<LocalDate, Long> out = new TreeMap<>();
        db.sql("select valid_from, amount from daily_limit").query(rs -> {
            out.put(rs.getObject(1, LocalDate.class), rs.getLong(2));
        });
        return out;
    }

    void set(LocalDate from, long amount) {
        db.sql("insert into daily_limit (amount, valid_from) values (:amount, :from) on conflict (valid_from) do update set amount = excluded.amount")
                .param("amount", amount).param("from", from).update();
    }
}
