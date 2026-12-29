package app.money.insight;

import app.money.auth.AppUsers;
import app.money.common.IndiaTime;
import app.money.common.Money;
import app.money.loan.LoanBook;
import app.money.notice.NoticeSource;
import app.money.plan.BillService;
import app.money.rules.MoneyRules.Spend;
import app.money.rules.MonthPeriod;
import app.money.transaction.Ledger;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The month-end forecast, unusual spending, and how far the category model is from being useful. */
@Service
class InsightService implements NoticeSource {
    private static final int DAYS_USED = 56, NEED_ROWS = 300, NEED_CATEGORIES = 5, NEED_EACH = 15;
    private static final long ALWAYS_FINE = 50_000;

    /** state: READY, WAIT (not enough weeks yet) or OFF (the Python service does not answer). */
    record Forecast(String state, LocalDate monthEnd, int weeksNeeded, long lowPaise, long usualPaise, long highPaise) {}
    record Learning(boolean on, long checked, int needed, long fullCategories, int neededCategories, int neededEach) {}

    private record Month(LocalDate today, LocalDate monthEnd, long spentPaise, long billsDuePaise, Map<LocalDate, Long> daily) {}
    private record MonthAnswer(boolean ready, Integer weeksNeeded, Long lowPaise, Long usualPaise, Long highPaise) {}
    private record Check(long amountPaise, List<Long> pastPaise) {}
    private record CheckAnswer(boolean unusual) {}
    private record Payment(long id, long amount, long categoryId, String category, String shop) {}

    private final MlClient ml;
    private final Categoriser categoriser;
    private final Ledger ledger;
    private final BillService bills;
    private final LoanBook loans;
    private final AppUsers users;
    private final JdbcClient db;
    private final IndiaTime time;

    InsightService(MlClient ml, Categoriser categoriser, Ledger ledger, BillService bills, LoanBook loans, AppUsers users, JdbcClient db, IndiaTime time) {
        this.ml = ml;
        this.categoriser = categoriser;
        this.ledger = ledger;
        this.bills = bills;
        this.loans = loans;
        this.users = users;
        this.db = db;
        this.time = time;
    }

    @Transactional(readOnly = true)
    public Forecast forecast() {
        LocalDate today = time.today();
        MonthPeriod month = MonthPeriod.containing(today, users.theUser().getMonthStartDay());
        long spent = Ledger.spending(ledger.movements(month.from(), today)).stream().mapToLong(Spend::amount).sum();
        LocalDate first = ledger.firstDay().orElse(today);
        LocalDate from = first.isBefore(today.minusDays(DAYS_USED)) ? today.minusDays(DAYS_USED) : first;
        Map<LocalDate, Long> daily = new TreeMap<>();
        if (from.isBefore(today)) {
            Map<LocalDate, Long> spending = ledger.dailySpending(from, today.minusDays(1));
            for (LocalDate d = from; d.isBefore(today); d = d.plusDays(1)) daily.put(d, spending.getOrDefault(d, 0L));
        }
        return ml.post("/forecast", new Month(today, month.to(), spent, bills.dueUntil(month.to()) + loans.dueUntil(month.to()), daily), MonthAnswer.class)
                .map(a -> a.ready() ? new Forecast("READY", month.to(), 0, a.lowPaise(), a.usualPaise(), a.highPaise())
                        : new Forecast("WAIT", month.to(), a.weeksNeeded(), 0, 0, 0))
                .orElse(new Forecast("OFF", month.to(), 0, 0, 0, 0));
    }

    /** Counts the same rows that python -m ml.train uses. */
    @Transactional(readOnly = true)
    public Learning learning() {
        List<Long> each = db.sql("""
                select count(*) from txn t where t.deleted_at is null and t.type = 'EXPENSE' and t.status = 'OK' and t.merchant is not null and t.category_id is not null
                  and t.person_id is null group by t.category_id""").query(Long.class).list();
        return new Learning(categoriser.hasModel(), each.stream().mapToLong(Long::longValue).sum(), NEED_ROWS,
                each.stream().filter(n -> n >= NEED_EACH).count(), NEED_CATEGORIES, NEED_EACH);
    }

    /** At most one a day, and asked, not told. */
    @Override
    public List<Draft> drafts(LocalDate today) {
        String key = "unusual:" + today;
        if (db.sql("select exists (select 1 from notice where notice_key = ?)").param(key).query(Boolean.class).single()) return List.of();
        List<Payment> large = db.sql("""
                        select t.id, t.amount, c.id, c.name, t.merchant from txn t join category c on c.id = t.category_id
                        where t.deleted_at is null and t.type = 'EXPENSE' and t.status = 'OK' and t.txn_date = ? and t.amount > ?
                          and not exists (select 1 from loan_payment l where l.txn_id = t.id) and not exists (select 1 from loan_change h where h.txn_id = t.id) order by t.amount desc limit 3""")
                .param(today).param(ALWAYS_FINE)
                .query((rs, n) -> new Payment(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getString(4), rs.getString(5))).list();
        for (Payment p : large) {
            List<Long> past = db.sql("select amount from txn where deleted_at is null and type = 'EXPENSE' and status = 'OK' and category_id = ? and txn_date < ? order by txn_date desc limit 500")
                    .param(p.categoryId()).param(today).query(Long.class).list();
            if (ml.post("/unusual", new Check(p.amount(), past), CheckAnswer.class).map(CheckAnswer::unusual).orElse(false)) {
                return List.of(new Draft(key, Money.rupees(p.amount()) + " at " + p.category() + " is more than usual",
                        (p.shop() == null ? "" : p.shop() + ". ") + "Is this right?", "/entry/" + p.id()));
            }
        }
        return List.of();
    }
}
