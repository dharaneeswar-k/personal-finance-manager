package app.money.invest;

import app.money.rules.GoldMarket;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Keeps the daily price of every gold fund in AMFI's file. AMFI's file only has the last one. */
@Component
class GoldPrices {
    private final JdbcClient db;

    GoldPrices(JdbcClient db) {
        this.db = db;
    }

    /** Funds that hold gold themselves. A fund of funds follows them a day late, and silver or a payout would bend the line. */
    void keep() {
        db.sql("""
                insert into gold_fund (code, nav_date, nav) select code, nav_date, nav from fund_scheme
                where name ~* 'gold' and name ~* '(\\metf\\M|exchange traded)' and name !~* '(silver|fund of fund|\\mfof\\M|idcw|dividend)' and nav > 0
                on conflict (code, nav_date) do update set nav = excluded.nav""").update();
    }

    GoldMarket market() {
        Map<String, NavigableMap<LocalDate, BigDecimal>> funds = new HashMap<>();
        db.sql("select code, nav_date, nav from gold_fund").query(rs -> {
            funds.computeIfAbsent(rs.getString(1), k -> new TreeMap<>()).put(rs.getObject(2, LocalDate.class), rs.getBigDecimal(3));
        });
        return new GoldMarket(funds.values());
    }
}
