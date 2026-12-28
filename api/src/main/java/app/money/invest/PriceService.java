package app.money.invest;

import app.money.common.ApiException;
import app.money.common.IndiaTime;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Keeps the last good price of everything he owns. A failed fetch changes nothing. */
@Service
public class PriceService {
    private static final Logger log = LoggerFactory.getLogger(PriceService.class);
    private static final int MAX_AGE_DAYS = 400;
    private static final String GOLD = "GOLD"; // how the codes of his gold begin
    private final PriceSource source;
    private final GoldPrices gold;
    private final boolean on;
    private final JdbcClient db;
    private final JdbcTemplate batch;
    private final TransactionTemplate tx;
    private final IndiaTime time;

    PriceService(PriceSource source, GoldPrices gold, @Value("${app.prices.amfi-on}") boolean on, JdbcClient db, JdbcTemplate batch, TransactionTemplate tx, IndiaTime time) {
        this.source = source;
        this.gold = gold;
        this.on = on;
        this.db = db;
        this.batch = batch;
        this.tx = tx;
        this.time = time;
    }

    public record Price(BigDecimal price, LocalDate date, String source) {}
    /** A fetched price that is more than 40% away from the last one. It may be a split, so he decides. */
    public record Jump(long id, String name, BigDecimal before, BigDecimal now, LocalDate date) {}
    public record Scheme(String code, String name, BigDecimal nav, LocalDate date) {}
    public record Fetched(boolean ok, String message) {}

    @Scheduled(cron = "0 40 22 * * *", zone = "Asia/Kolkata")
    void daily() {
        if (on) refresh();
    }

    public boolean olderThan(LocalDate day) {
        return db.sql("select not exists (select 1 from fund_scheme where nav_date >= ?)").param(day).query(Boolean.class).single();
    }

    public Fetched refresh() {
        if (!on) return new Fetched(false, "Fund prices are switched off. You can type a price.");
        List<PriceSource.Quote> quotes;
        try {
            quotes = source.fetch();
        } catch (IOException | RuntimeException e) {
            log.warn("Prices could not be fetched: {}", e.getClass().getSimpleName());
            return new Fetched(false, "Could not get new prices. The last ones stay.");
        }
        if (quotes.isEmpty()) {
            log.warn("The price file had no prices in it");
            return new Fetched(false, "Could not read the new prices. The last ones stay.");
        }
        tx.executeWithoutResult(s -> save(quotes));
        return new Fetched(true, "Prices are up to date");
    }

    private void save(List<PriceSource.Quote> all) {
        LocalDate today = time.today();
        List<PriceSource.Quote> quotes = all.stream().filter(q -> !q.date().isAfter(today) && q.date().isAfter(today.minusDays(MAX_AGE_DAYS))).toList();
        batch.batchUpdate("""
                insert into fund_scheme (code, name, nav, nav_date) values (?, ?, ?, ?)
                on conflict (code) do update set name = excluded.name, nav = excluded.nav, nav_date = excluded.nav_date
                  where excluded.nav_date >= fund_scheme.nav_date""", quotes.stream().map(q -> new Object[] {q.code(), q.name(), q.price(), q.date()}).toList());
        copyToOwned();
        gold.keep();
    }

    /** Takes the price of each fund he owns out of the scheme list. Also used right after he adds one. */
    @Transactional
    public void copyToOwned() {
        var last = latest();
        db.sql("select distinct f.code, f.nav, f.nav_date from fund_scheme f join investment i on i.type = 'FUND' and i.active and i.code = f.code")
                .query((rs, n) -> new Scheme(rs.getString(1), "", rs.getBigDecimal(2), rs.getObject(3, LocalDate.class))).list()
                .forEach(s -> {
                    Price before = last.get(s.code());
                    boolean strange = before != null && before.date().isBefore(s.date())
                            && s.nav().subtract(before.price()).abs().compareTo(before.price().multiply(new BigDecimal("0.4"))) > 0;
                    db.sql("insert into price (code, price_date, price, source, status) values (?, ?, ?, 'AMFI', ?) on conflict (code, price_date, source) do nothing")
                            .param(s.code()).param(s.date()).param(s.nav()).param(strange ? "ASK" : "OK").update();
                });
    }

    /** The newest price wins; on the same day his own typed price does. Gold: the one he typed, moved as much as gold funds since then. */
    public Map<String, Price> latest() {
        return latestOn(time.today());
    }

    public Map<String, Price> latestOn(LocalDate day) {
        Map<String, Price> out = stored(day);
        if (out.keySet().stream().noneMatch(code -> code.startsWith(GOLD))) return out;
        var market = gold.market();
        out.replaceAll((code, p) -> {
            if (!code.startsWith(GOLD)) return p;
            var now = market.price(p.price(), p.date(), day);
            return now.moved() ? new Price(now.price(), now.date(), "GOLD") : p;
        });
        return out;
    }

    /** The last price he typed for his gold. Null when there is none. */
    Price typed(String code) {
        return stored(time.today()).get(code);
    }

    private Map<String, Price> stored(LocalDate day) {
        Map<String, Price> out = new HashMap<>();
        db.sql("select distinct on (code) code, price, price_date, source from price where status = 'OK' and price_date <= ? order by code, price_date desc, source desc")
                .param(day).query(rs -> {
                    out.put(rs.getString(1), new Price(rs.getBigDecimal(2), rs.getObject(3, LocalDate.class), rs.getString(4)));
                });
        return out;
    }

    /** Every price he had, by code and day. */
    Map<String, NavigableMap<LocalDate, BigDecimal>> history() {
        Map<String, NavigableMap<LocalDate, BigDecimal>> out = new HashMap<>();
        db.sql("select code, price_date, price from price where status = 'OK' and price_date <= ? order by source").param(time.today()).query(rs -> {
            out.computeIfAbsent(rs.getString(1), k -> new TreeMap<>()).put(rs.getObject(2, LocalDate.class), rs.getBigDecimal(3));
        });
        if (out.keySet().stream().noneMatch(code -> code.startsWith(GOLD))) return out;
        var market = gold.market();
        out.forEach((code, typed) -> {
            if (!code.startsWith(GOLD)) return;
            var known = new TreeMap<>(typed);
            for (LocalDate day : market.days()) {
                var base = known.floorEntry(day);
                if (base != null) typed.put(day, market.price(base.getValue(), base.getKey(), day).price());
            }
        });
        return out;
    }

    /** One share became more, or fewer. Old prices follow, so what he had on an old day stays the same. */
    @Transactional
    void split(String code, BigDecimal before, BigDecimal after) {
        db.sql("update price set price = greatest(round(price * :before / :after, 4), 0.0001) where code = :code and status = 'OK'")
                .param("before", before).param("after", after).param("code", code).update();
    }

    @Transactional
    public void type(String code, BigDecimal price) {
        type(code, price, time.today());
    }

    @Transactional
    void type(String code, BigDecimal price, LocalDate day) {
        db.sql("""
                insert into price (code, price_date, price, source) values (?, ?, ?, 'TYPED')
                on conflict (code, price_date, source) do update set price = excluded.price""").param(code).param(day).param(price).update();
    }

    public List<Jump> jumps() {
        var last = latest();
        return db.sql("""
                        select distinct on (p.id) p.id, i.name, p.code, p.price, p.price_date from price p join investment i on i.code = p.code and i.active
                        where p.status = 'ASK' and p.price_date = (select max(q.price_date) from price q where q.code = p.code and q.status = 'ASK') order by p.id""")
                .query((rs, n) -> new Jump(rs.getLong(1), rs.getString(2), last.containsKey(rs.getString(3)) ? last.get(rs.getString(3)).price() : rs.getBigDecimal(4),
                        rs.getBigDecimal(4), rs.getObject(5, LocalDate.class))).list();
    }

    @Transactional
    public void answer(long id, boolean right) {
        if (db.sql("update price set status = ? where id = ? and status = 'ASK'").param(right ? "OK" : "NO").param(id).update() == 0) throw ApiException.notFound("price");
    }

    /** Every word must be in the name. Schemes without a recent price are closed ones. */
    public List<Scheme> search(String text) {
        String[] words = text.strip().toLowerCase(java.util.Locale.ROOT).split("\\s+");
        if (text.isBlank()) return List.of();
        String sql = "select code, name, nav, nav_date from fund_scheme where nav_date > ?" + " and lower(name) like ?".repeat(words.length) + " order by length(name), name limit 30";
        var query = db.sql(sql).param(time.today().minusDays(30));
        for (String word : words) query = query.param("%" + word.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%");
        return query.query((rs, n) -> new Scheme(rs.getString(1), rs.getString(2), rs.getBigDecimal(3), rs.getObject(4, LocalDate.class))).list();
    }

    /** More than 5 trading days without a new price. */
    public boolean isOld(LocalDate date) {
        int days = 0;
        for (LocalDate d = date.plusDays(1); d.isBefore(time.today()); d = d.plusDays(1)) {
            if (d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY && ++days > 5) return true;
        }
        return false;
    }
}
