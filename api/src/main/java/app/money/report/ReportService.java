package app.money.report;

import app.money.auth.AppUsers;
import app.money.category.Categories;
import app.money.category.Category;
import app.money.common.IndiaTime;
import app.money.rules.MoneyRules;
import app.money.rules.MoneyRules.Spend;
import app.money.rules.Movement;
import app.money.rules.ReportPeriod;
import app.money.transaction.Ledger;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** One report. Every total comes from the same ledger and rules as Home, so they always agree. */
@Service
public class ReportService {
    public record Bar(LocalDate from, LocalDate to, long incomePaise, long spentPaise) {}
    public record Slice(Long id, String name, String icon, String colour, long amountPaise, int percent, long beforePaise) {}
    public record Shop(String name, long amountPaise, long times) {}
    /** beforeSpent and beforeIncome are the same number of days of the period before, so a half month is compared with a half month. */
    public record Report(ReportPeriod.Kind period, LocalDate from, LocalDate to, LocalDate before, LocalDate after, boolean soFar,
                         long incomePaise, long spentPaise, long savedPaise, Integer savedPercent, long beforeIncomePaise, long beforeSpentPaise,
                         List<Bar> bars, List<Slice> categories, List<Slice> sources, List<Shop> shops, NetWorth.View netWorth) {}

    private final Ledger ledger;
    private final Categories categories;
    private final NetWorth netWorth;
    private final AppUsers users;
    private final JdbcClient db;
    private final IndiaTime time;

    ReportService(Ledger ledger, Categories categories, NetWorth netWorth, AppUsers users, JdbcClient db, IndiaTime time) {
        this.ledger = ledger;
        this.categories = categories;
        this.netWorth = netWorth;
        this.users = users;
        this.db = db;
        this.time = time;
    }

    @Transactional(readOnly = true)
    public Report report(ReportPeriod.Kind kind, LocalDate day) {
        int startDay = users.theUser().getMonthStartDay();
        LocalDate today = time.today();
        ReportPeriod p = ReportPeriod.containing(kind, day == null || day.isAfter(today) ? today : day, startDay);
        ReportPeriod last = ReportPeriod.containing(kind, p.from().minusDays(1), startDay);
        boolean soFar = !today.isAfter(p.to());
        LocalDate lastTo = soFar ? last.from().plusDays(ChronoUnit.DAYS.between(p.from(), today)) : last.to();
        if (lastTo.isAfter(last.to())) lastTo = last.to();

        List<Movement> now = ledger.movements(p.from(), p.to()), before = ledger.movements(last.from(), lastTo);
        List<Spend> spending = Ledger.spending(now), spendingBefore = Ledger.spending(before);
        long income = now.stream().mapToLong(MoneyRules::income).sum();
        long spent = spending.stream().mapToLong(Spend::amount).sum();
        List<Bar> bars = p.pieces().stream().map(b -> new Bar(b.from(), b.to(),
                now.stream().filter(m -> within(m.date(), b)).mapToLong(MoneyRules::income).sum(),
                spending.stream().filter(s -> within(s.date(), b)).mapToLong(Spend::amount).sum())).toList();
        return new Report(kind, p.from(), p.to(), last.from(), soFar ? null : p.to().plusDays(1), soFar, income, spent, income - spent,
                income == 0 ? null : percent(income - spent, income),
                before.stream().mapToLong(MoneyRules::income).sum(), spendingBefore.stream().mapToLong(Spend::amount).sum(),
                bars, slices(byCategory(spending), byCategory(spendingBefore), spent), slices(bySource(now), bySource(before), income),
                shops(p.from(), p.to()), netWorth.view());
    }

    private static boolean within(LocalDate day, ReportPeriod.Piece b) {
        return !day.isBefore(b.from()) && !day.isAfter(b.to());
    }

    private static Map<Long, Long> byCategory(List<Spend> spending) {
        Map<Long, Long> out = new HashMap<>(); // 0 holds spending with no category yet
        for (Spend s : spending) out.merge(s.categoryId() == null ? 0 : s.categoryId(), s.amount(), Long::sum);
        return out;
    }

    private static Map<Long, Long> bySource(List<Movement> movements) {
        Map<Long, Long> out = new HashMap<>();
        for (Movement m : movements) {
            if (MoneyRules.income(m) > 0) out.merge(m.categoryId() == null ? 0 : m.categoryId(), MoneyRules.income(m), Long::sum);
        }
        return out;
    }

    private List<Slice> slices(Map<Long, Long> amounts, Map<Long, Long> before, long total) {
        Map<Long, Category> byId = categories.findAll().stream().collect(Collectors.toMap(Category::getId, c -> c));
        return amounts.entrySet().stream().filter(e -> e.getValue() != 0).map(e -> {
            Category c = byId.get(e.getKey());
            return new Slice(c == null ? null : c.getId(), c == null ? "No category yet" : c.getName(), c == null ? "other" : c.getIcon(), c == null ? "#514E78" : c.getColour(),
                    e.getValue(), total <= 0 ? 0 : percent(e.getValue(), total), before.getOrDefault(e.getKey(), 0L));
        }).sorted(Comparator.comparingLong(Slice::amountPaise).reversed()).toList();
    }

    /** Refunds that belong to a purchase are taken off its shop. */
    private List<Shop> shops(LocalDate from, LocalDate to) {
        return db.sql("""
                select min(t.merchant), sum(t.amount - coalesce((select sum(r.amount) from txn r where r.refund_of = t.id and r.deleted_at is null and r.status <> 'REVERSED'), 0)) as total, count(*)
                from txn t where t.deleted_at is null and t.type = 'EXPENSE' and t.status <> 'REVERSED' and t.merchant is not null and t.txn_date between ? and ?
                group by lower(t.merchant) order by total desc limit 5""")
                .param(from).param(to).query((rs, n) -> new Shop(rs.getString(1), rs.getLong(2), rs.getLong(3)))
                .list().stream().filter(s -> s.amountPaise() > 0).toList();
    }

    private static int percent(long part, long whole) {
        return BigDecimal.valueOf(part).multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(whole), 0, RoundingMode.HALF_UP).intValue();
    }
}
