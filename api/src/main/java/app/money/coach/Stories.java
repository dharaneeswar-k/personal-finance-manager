package app.money.coach;

import app.money.category.Categories;
import app.money.category.Category;
import app.money.common.IndiaTime;
import app.money.plan.BillService;
import app.money.rules.Ahead;
import app.money.rules.coach.Paid;
import app.money.rules.coach.Replay;
import app.money.rules.coach.Replay.Fit;
import app.money.rules.coach.Replay.Past;
import app.money.transaction.Ledger;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Reads his entries for the coach. */
@Component
class Stories {
    private static final int MOST_WEEKS = 26, YEARS = 2;
    private record Fitted(LocalDate day, int hash, Fit fit) {}

    private final JdbcClient db;
    private final Ledger ledger;
    private final Categories categories;
    private final BillService bills;
    private final IndiaTime time;
    private volatile Fitted last; // checking old guesses is the slow part, and it changes only with his entries

    Stories(JdbcClient db, Ledger ledger, Categories categories, BillService bills, IndiaTime time) {
        this.db = db;
        this.ledger = ledger;
        this.categories = categories;
        this.bills = bills;
        this.time = time;
    }

    Story read() {
        LocalDate today = time.today(), first = ledger.firstDay().filter(d -> !d.isAfter(today)).orElse(today);
        List<Paid> paid = paid(today.minusYears(YEARS), today);
        int weeks = (int) Math.min(MOST_WEEKS, ChronoUnit.WEEKS.between(first, today));
        LocalDate from = today.minusWeeks(weeks);
        List<Paid> usual = paid.stream().filter(p -> !p.bill() && !p.date().isBefore(from) && p.date().isBefore(today)).sorted(Comparator.comparing(Paid::amount).reversed()).toList();
        List<Paid> once = usual.stream().limit(Ahead.oneTime(usual.stream().map(Paid::amount).toList(), Math.max(1, weeks * 7))).toList();
        List<LocalDate> salaries = salaries(today);
        long[] spent = new long[weeks * 7];
        usual.stream().skip(once.size()).forEach(p -> spent[(int) ChronoUnit.DAYS.between(p.date(), today) - 1] += p.amount());
        Past past = new Past(spent, sinceSalary(salaries, today, spent.length));
        return new Story(today, first, paid, once, past, fit(today, past), salaries, bills.salary().map(BillService.Salary::next).filter(d -> d.isAfter(today)).orElse(null),
                categories.findAll().stream().collect(Collectors.toMap(Category::getId, Function.identity())));
    }

    private Fit fit(LocalDate today, Past past) {
        int hash = Objects.hash(Arrays.hashCode(past.spent()), Arrays.hashCode(past.sinceSalary()));
        Fitted kept = last;
        if (kept != null && kept.day().equals(today) && kept.hash() == hash) return kept.fit();
        Fit fit = Replay.fit(past);
        last = new Fitted(today, hash, fit);
        return fit;
    }

    /** Only when every one of these days has a salary before it. */
    private static int[] sinceSalary(List<LocalDate> salaries, LocalDate today, int days) {
        if (days == 0 || salaries.isEmpty() || salaries.getLast().isAfter(today.minusDays(days))) return null;
        int[] out = new int[days];
        for (int d = 0; d < days; d++) {
            LocalDate day = today.minusDays(d + 1L);
            out[d] = (int) ChronoUnit.DAYS.between(salaries.stream().filter(s -> !s.isAfter(day)).findFirst().orElseThrow(), day);
        }
        return out;
    }

    private List<LocalDate> salaries(LocalDate today) {
        return db.sql("""
                        select distinct t.txn_date from txn t join category c on c.id = t.category_id
                        where t.deleted_at is null and t.status <> 'REVERSED' and t.type = 'INCOME' and lower(c.name) = 'salary' and t.txn_date <= ? order by 1 desc""")
                .param(today).query(LocalDate.class).list();
    }

    /** What is left of each payment after its refunds. A split payment is there once for each part. */
    private List<Paid> paid(LocalDate from, LocalDate to) {
        Map<Long, Boolean> daily = categories.findAll().stream().collect(Collectors.toMap(Category::getId, Category::isCountsInDailyLimit));
        return db.sql("select t.id, t.txn_date, (t.txn_at at time zone 'Asia/Kolkata')::time as at, coalesce(t.merchant, t.note) as shop, coalesce(s.category_id, t.category_id) as category, "
                        + "coalesce(s.amount, t.amount) as amount, t.amount as whole, "
                        + "(select coalesce(sum(r.amount), 0) from txn r where r.refund_of = t.id and r.deleted_at is null and r.status <> 'REVERSED') as back, (" + BillService.IS_ONE + ") as bill "
                        + "from txn t left join txn_split s on s.txn_id = t.id "
                        + "where t.deleted_at is null and t.status <> 'REVERSED' and t.type = 'EXPENSE' and t.txn_date between :from and :to order by t.txn_at, t.id, s.id")
                .param("from", from).param("to", to)
                .query((rs, n) -> {
                    Long category = rs.getObject("category", Long.class);
                    long amount = rs.getLong("amount"), whole = rs.getLong("whole"), back = rs.getLong("back");
                    long left = back == 0 ? amount : Math.max(0, amount - back * amount / whole);
                    return new Paid(rs.getLong("id"), rs.getObject("txn_date", LocalDate.class), rs.getObject("at", java.time.LocalTime.class), rs.getString("shop"), category, left,
                            category == null || daily.getOrDefault(category, true), rs.getBoolean("bill"));
                }).list().stream().filter(p -> p.amount() > 0).toList();
    }
}
