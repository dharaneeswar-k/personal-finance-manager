package app.money.transaction;

import app.money.category.Categories;
import app.money.category.Category;
import app.money.rules.MoneyRules;
import app.money.rules.MoneyRules.Spend;
import app.money.rules.Movement;
import app.money.rules.TxnStatus;
import app.money.rules.TxnType;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Reads transactions and hands them to the money rules. The rules decide; this only fetches. */
@Component
public class Ledger {
    private final JdbcClient db;
    private final Categories categories;

    Ledger(JdbcClient db, Categories categories) {
        this.db = db;
        this.categories = categories;
    }

    /** Everything that counts as spending or income between two days. A linked refund counts on the day of its purchase. */
    public List<Movement> movements(LocalDate from, LocalDate to) {
        return movements(from, to, "");
    }

    private List<Movement> movements(LocalDate from, LocalDate to, String only) {
        record Row(long id, Movement movement) {}
        String counted = """
                from txn t
                left join txn p on p.id = t.refund_of and p.deleted_at is null and p.status <> 'REVERSED'
                where t.deleted_at is null and t.type in ('EXPENSE', 'REFUND', 'INCOME')
                  and coalesce(p.txn_date, t.txn_date) between :from and :to
                """ + only;
        Map<Long, List<Movement.Part>> parts = new HashMap<>();
        db.sql("select s.txn_id, s.category_id, s.amount from txn_split s where s.txn_id in (select t.id " + counted + ") order by s.id")
                .param("from", from).param("to", to)
                .query(rs -> {
                    parts.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>()).add(new Movement.Part(rs.getLong(2), rs.getLong(3)));
                });
        return db.sql("select t.id, t.type, t.status, t.amount, t.txn_date, t.category_id, p.txn_date as p_date, p.category_id as p_category " + counted)
                .param("from", from).param("to", to)
                .query((rs, n) -> new Row(rs.getLong("id"), new Movement(
                        TxnType.valueOf(rs.getString("type")), TxnStatus.valueOf(rs.getString("status")), rs.getLong("amount"),
                        rs.getObject("txn_date", LocalDate.class), rs.getObject("category_id", Long.class),
                        rs.getObject("p_date", LocalDate.class), rs.getObject("p_category", Long.class),
                        parts.getOrDefault(rs.getLong("id"), List.of()))))
                .list().stream().map(Row::movement).toList();
    }

    public static List<Spend> spending(List<Movement> movements) {
        return movements.stream().flatMap(m -> MoneyRules.spending(m).stream()).toList();
    }

    /**
     * Only spending in categories that count in the daily limit, by day. Spending with no category yet counts.
     * The database adds up the plain payments of a day, because the pot asks for all days since it started. The rules see the sum as one payment.
     */
    public Map<LocalDate, Long> dailySpending(LocalDate from, LocalDate to) {
        Set<Long> leftOut = categories.findAll().stream().filter(c -> !c.isCountsInDailyLimit())
                .map(Category::getId).collect(Collectors.toSet());
        List<Movement> plain = db.sql("""
                        select t.txn_date, t.status, sum(t.amount) from txn t left join category c on c.id = t.category_id
                        where t.deleted_at is null and t.type = 'EXPENSE' and t.txn_date between ? and ? and coalesce(c.counts_in_daily_limit, true)
                          and not exists (select 1 from txn_split s where s.txn_id = t.id) group by 1, 2""").params(from, to)
                .query((rs, n) -> new Movement(TxnType.EXPENSE, TxnStatus.valueOf(rs.getString(2)), rs.getLong(3), rs.getObject(1, LocalDate.class), null, null, null, List.of())).list();
        List<Movement> others = movements(from, to, " and (t.type = 'REFUND' or t.type = 'EXPENSE' and exists (select 1 from txn_split s where s.txn_id = t.id))");
        return Stream.concat(plain.stream(), others.stream()).flatMap(m -> MoneyRules.spending(m).stream())
                .filter(s -> s.categoryId() == null || !leftOut.contains(s.categoryId()))
                .collect(Collectors.groupingBy(Spend::date, Collectors.summingLong(Spend::amount)));
    }

    /** The day of his first entry. */
    public Optional<LocalDate> firstDay() {
        return db.sql("select min(txn_date) from txn where deleted_at is null").query(LocalDate.class).optional();
    }

    /** What each day after this one added to all he has. Money between his own accounts, or with a friend, adds nothing. */
    public NavigableMap<LocalDate, Long> earnedLessSpent(LocalDate after) {
        NavigableMap<LocalDate, Long> out = new TreeMap<>();
        db.sql("select txn_date, type, status, sum(amount) from txn where deleted_at is null and type in ('EXPENSE', 'REFUND', 'INCOME') and txn_date > ? group by 1, 2, 3")
                .param(after).query(rs -> {
                    out.merge(rs.getObject(1, LocalDate.class), MoneyRules.balanceEffect(TxnType.valueOf(rs.getString(2)), TxnStatus.valueOf(rs.getString(3)), rs.getLong(4)), Long::sum);
                });
        return out;
    }

    public Map<Long, Long> movedByAccount() {
        Map<Long, Long> out = new HashMap<>();
        db.sql("select account_id, type, status, sum(amount) from txn where deleted_at is null group by account_id, type, status")
                .query(rs -> {
                    out.merge(rs.getLong(1), MoneyRules.balanceEffect(TxnType.valueOf(rs.getString(2)),
                            TxnStatus.valueOf(rs.getString(3)), rs.getLong(4)), Long::sum);
                });
        return out;
    }

    /** Everything that moved in one account up to a moment, to compare with the balance in a bank message. */
    public long movedUntil(long accountId, Instant until) {
        return db.sql("select type, status, amount from txn where deleted_at is null and account_id = ? and txn_at <= ?")
                .param(accountId).param(Timestamp.from(until))
                .query((rs, n) -> MoneyRules.balanceEffect(TxnType.valueOf(rs.getString(1)), TxnStatus.valueOf(rs.getString(2)), rs.getLong(3)))
                .list().stream().mapToLong(Long::longValue).sum();
    }

    /** Everything that moved in one account up to the end of a day. */
    public long movedUpTo(long accountId, LocalDate day) {
        return effects(accountId, "<=", day).stream().mapToLong(Long::longValue).sum();
    }

    /** Only the money that came into an account after a day. */
    public long cameAfter(long accountId, LocalDate day) {
        return effects(accountId, ">", day).stream().filter(e -> e > 0).mapToLong(Long::longValue).sum();
    }

    /**
     * What left his banks, wallets and cash after a moment, more than came in. Moves between them add up to nothing.
     * What he spent from them today is left out when it counts in the daily limit: today still has its own limit.
     */
    public long goneAfter(Instant moment, LocalDate today) {
        long net = db.sql("""
                        select t.type, t.status, sum(t.amount) from txn t join account a on a.id = t.account_id
                        where t.deleted_at is null and t.txn_at > ? and a.type in ('BANK', 'WALLET', 'CASH') group by 1, 2""").param(Timestamp.from(moment))
                .query((rs, n) -> MoneyRules.balanceEffect(TxnType.valueOf(rs.getString(1)), TxnStatus.valueOf(rs.getString(2)), rs.getLong(3)))
                .list().stream().mapToLong(Long::longValue).sum();
        long byCard = db.sql("""
                        select coalesce(sum(t.amount), 0) from txn t join account a on a.id = t.account_id left join category c on c.id = t.category_id
                        where t.deleted_at is null and t.status <> 'REVERSED' and t.type = 'EXPENSE' and t.txn_date = ? and a.type = 'CARD' and coalesce(c.counts_in_daily_limit, true)""")
                .param(today).query(Long.class).single();
        return Math.max(0, -net - Math.max(0, dailySpending(today, today).getOrDefault(today, 0L) - byCard));
    }

    private List<Long> effects(long accountId, String when, LocalDate day) {
        return db.sql("select type, status, amount from txn where deleted_at is null and account_id = ? and txn_date " + when + " ?").param(accountId).param(day)
                .query((rs, n) -> MoneyRules.balanceEffect(TxnType.valueOf(rs.getString(1)), TxnStatus.valueOf(rs.getString(2)), rs.getLong(3))).list();
    }

    public Map<Long, Long> usesByCategorySince(LocalDate day) {
        Map<Long, Long> out = new HashMap<>();
        db.sql("select category_id, count(*) from txn where deleted_at is null and category_id is not null and txn_date >= :day group by category_id")
                .param("day", day)
                .query(rs -> {
                    out.put(rs.getLong(1), rs.getLong(2));
                });
        return out;
    }
}
