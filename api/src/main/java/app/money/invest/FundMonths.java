package app.money.invest;

import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.rules.coach.FundPast;
import java.io.IOException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** What his funds really did: one price at the end of each month, up to ten years back. A few months each time, so neither AMFI nor the small server has much to do. */
@Component
class FundMonths {
    private static final Logger log = LoggerFactory.getLogger(FundMonths.class);
    private static final int YEARS = 10, EACH_TIME = 6, DAYS = 5, LEAST_ROWS = 100, SIP_MONTHS = 60;
    private static final double JUMP = 0.4;

    private final OldPrices source;
    private final JdbcClient db;
    private final IndiaTime time;
    private final boolean on;

    FundMonths(OldPrices source, JdbcClient db, IndiaTime time, @Value("${app.prices.history-on}") boolean on) {
        this.source = source;
        this.db = db;
        this.time = time;
        this.on = on;
    }

    /** Percent times ten, so 11.2% is 112. months: how many he has the price of. sipPaise and sip: what this much a month became in five years. all: nothing more is coming. */
    record Past(int months, LocalDate from, List<FundPast.Years> growth, FundPast.Rolling rolling, Long sipPaise, FundPast.Range sip, boolean all) {}

    @Scheduled(initialDelay = 120_000, fixedDelay = 6 * 3_600_000)
    void more() {
        if (!on) return;
        Set<String> his = new HashSet<>(db.sql("select distinct code from investment where type = 'FUND' and active and code ~ '^[0-9]+$'").query(String.class).list());
        if (his.isEmpty()) {
            log.info("Old fund prices: no fund with an AMFI number yet");
            return;
        }
        for (int i = 0; i < EACH_TIME; i++) {
            YearMonth month = missing(his);
            if (month == null || !fetch(month, his)) return;
        }
    }

    /** The newest month that is not there for one of his funds. */
    private YearMonth missing(Set<String> his) {
        YearMonth last = YearMonth.from(time.today()).minusMonths(1);
        for (YearMonth m = last; m.isAfter(last.minusYears(YEARS).minusMonths(1)); m = m.minusMonths(1)) {
            if (db.sql("select count(*) from fund_month where month = ? and code in (select code from investment where type = 'FUND' and active)").param(m.atDay(1)).query(Long.class).single() < his.size()) return m;
        }
        return null;
    }

    private boolean fetch(YearMonth month, Set<String> his) {
        try {
            var found = source.last(month.atEndOfMonth().minusDays(DAYS - 1L), month.atEndOfMonth(), his);
            if (found.rows() < LEAST_ROWS) {
                log.warn("Old fund prices of {}: only {} rows", month, found.rows());
                return false;
            }
            for (String code : his) {
                var nav = found.last().get(code);
                db.sql("insert into fund_month (code, month, nav, nav_date) values (?, ?, ?, ?) on conflict (code, month) do nothing").param(code).param(month.atDay(1)).param(nav == null ? null : nav.price()).param(nav == null ? null : nav.date()).update();
            }
            log.info("Old fund prices of {}: {} of {} funds", month, found.last().size(), his.size());
            return true;
        } catch (IOException | RuntimeException e) {
            log.warn("Old fund prices of {} could not be fetched: {}", month, e.getClass().getSimpleName());
            return false;
        }
    }

    @Transactional(readOnly = true)
    public Past past(long id) {
        record Fund(String code, Long sip) {}
        Fund fund = db.sql("select i.code, s.amount from investment i left join sip s on s.investment_id = i.id where i.id = ? and i.type = 'FUND' and i.active").param(id)
                .query((rs, n) -> new Fund(rs.getString(1), rs.getObject(2, Long.class))).optional().orElseThrow(() -> ApiException.notFound("fund"));
        record Row(LocalDate month, Double nav) {}
        List<Row> rows = db.sql("select month, nav::float8 from fund_month where code = ? order by month desc").param(fund.code()).query((rs, n) -> new Row(rs.getObject(1, LocalDate.class), rs.getObject(2, Double.class))).list();
        List<Double> prices = new ArrayList<>();
        LocalDate from = null;
        for (Row r : rows) {
            boolean gap = from != null && !r.month().equals(from.minusMonths(1));
            // A jump like this in one month is a split of the fund, not a gain. What was before it cannot be compared.
            boolean split = r.nav() != null && !prices.isEmpty() && Math.abs(prices.getFirst() / r.nav() - 1) > JUMP;
            if (r.nav() == null || gap || split) break;
            prices.addFirst(r.nav());
            from = r.month();
        }
        double[] price = prices.stream().mapToDouble(Double::doubleValue).toArray();
        long amount = fund.sip() == null ? 1_000_00 : fund.sip();
        return new Past(price.length, from, FundPast.growth(price), FundPast.rolling(price), amount, price.length > 3 * FundPast.YEAR ? FundPast.monthly(price, amount, SIP_MONTHS, time.today().toEpochDay()) : null, rows.size() > YEARS * FundPast.YEAR);
    }
}
