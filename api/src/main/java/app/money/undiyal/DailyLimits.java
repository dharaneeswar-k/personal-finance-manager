package app.money.undiyal;

import app.money.common.IndiaTime;
import app.money.rules.SalarySplit;
import app.money.transaction.Ledger;
import java.time.LocalDate;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Every daily limit and the day it started, so old days keep their old limit.
 * Two kinds: a fixed amount for each day, or a pool, where the money he does not spend stays for the next days.
 */
@Component
public class DailyLimits {
    private final JdbcClient db;
    private final Ledger ledger;
    private final IndiaTime time;

    DailyLimits(JdbcClient db, Ledger ledger, IndiaTime time) {
        this.db = db;
        this.ledger = ledger;
        this.time = time;
    }

    private record Pool(LocalDate starts, LocalDate until, LocalDate ends, long amount) {
        boolean has(LocalDate day) {
            return !day.isBefore(starts) && !day.isAfter(ends);
        }
    }

    public NavigableMap<LocalDate, Long> all() {
        NavigableMap<LocalDate, Long> out = new TreeMap<>();
        db.sql("select valid_from, amount from daily_limit").query(rs -> {
            out.put(rs.getObject(1, LocalDate.class), rs.getLong(2));
        });
        LocalDate today = time.today();
        for (Pool p : pools()) {
            LocalDate last = p.ends().isBefore(today) ? p.ends() : today;
            NavigableMap<LocalDate, Long> days = SalarySplit.sharedLimits(p.starts(), p.until(), last, p.amount(), ledger.dailySpending(p.starts(), last));
            out.putAll(days);
            // After its last day the limit is again what a day had at the start, until he sets another.
            if (p.ends().equals(p.until()) && !days.isEmpty()) out.putIfAbsent(p.until().plusDays(1), days.firstEntry().getValue());
        }
        return out;
    }

    /** Days whose unused money stays for the next days. */
    boolean inPool(LocalDate day, List<Pool> pools) {
        return pools.stream().anyMatch(p -> p.has(day));
    }

    List<Pool> pools() {
        return db.sql("select starts, until, ends, amount from daily_pool order by starts").query((rs, n) -> new Pool(
                rs.getObject(1, LocalDate.class), rs.getObject(2, LocalDate.class), rs.getObject(3, LocalDate.class), rs.getLong(4))).list();
    }

    void set(LocalDate from, long amount) {
        endPool(from);
        db.sql("insert into daily_limit (amount, valid_from) values (:amount, :from) on conflict (valid_from) do update set amount = excluded.amount")
                .param("amount", amount).param("from", from).update();
    }

    void share(LocalDate from, LocalDate until, long amount) {
        endPool(from);
        db.sql("insert into daily_pool (starts, until, ends, amount) values (?, ?, ?, ?)").params(from, until, until, amount).update();
    }

    /** The limit he set himself for this very day, or null. */
    Long setOn(LocalDate day) {
        return db.sql("select amount from daily_limit where valid_from = ?").param(day).query(Long.class).optional().orElse(null);
    }

    /** Everything as it was before a limit started on this day. */
    void takeBack(LocalDate from, Long before) {
        db.sql("delete from daily_pool where starts = ?").param(from).update();
        db.sql("update daily_pool set ends = until where ends = ? and until > ends").param(from.minusDays(1)).update();
        db.sql("delete from daily_limit where valid_from = ?").param(from).update();
        if (before != null) set(from, before);
    }

    private void endPool(LocalDate from) {
        db.sql("delete from daily_pool where starts >= ?").param(from).update();
        db.sql("update daily_pool set ends = ? where ends >= ?").param(from.minusDays(1)).param(from).update();
    }
}
