package app.money.budget;

import app.money.auth.AppUsers;
import app.money.category.Categories;
import app.money.category.Category;
import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.common.Money;
import app.money.notice.NoticeSource;
import app.money.rules.MoneyRules.Spend;
import app.money.rules.MonthPeriod;
import app.money.transaction.Ledger;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A monthly limit per category. A change starts this month, so earlier months keep their old limit. */
@Service
public class BudgetService implements NoticeSource {
    /** The picture icons he can give a new budget, with the colour of its bar. */
    static final Map<String, String> ICONS = Map.ofEntries(
            Map.entry("food", "#CF4328"), Map.entry("travel", "#C98306"), Map.entry("shopping", "#6A44D6"),
            Map.entry("bills", "#2467D6"), Map.entry("fun", "#C9357F"), Map.entry("health", "#178A54"),
            Map.entry("gym", "#3D5A99"), Map.entry("family", "#0B7F7A"), Map.entry("other", "#514E78"),
            Map.entry("gift", "#B8326B"), Map.entry("study", "#2F5FB8"), Map.entry("phone", "#5B3FC4"), Map.entry("trip", "#1D7FA8"));

    private final JdbcClient db;
    private final Categories categories;
    private final Ledger ledger;
    private final AppUsers users;
    private final IndiaTime time;

    BudgetService(JdbcClient db, Categories categories, Ledger ledger, AppUsers users, IndiaTime time) {
        this.db = db;
        this.categories = categories;
        this.ledger = ledger;
        this.users = users;
        this.time = time;
    }

    /** hasLimit is false for a starting category he has not given a limit yet. */
    public record BudgetView(long categoryId, String category, String icon, String colour, boolean hasLimit, boolean countsInDailyLimit,
                             long limitPaise, long spentPaise, long leftPaise, int barPercent) {}

    @Transactional(readOnly = true)
    public List<BudgetView> thisMonth() {
        MonthPeriod month = month();
        return view(month, Ledger.spending(ledger.movements(month.from(), month.to())));
    }

    /** The eight starting categories are always there; others appear once they have a limit. */
    public List<BudgetView> view(MonthPeriod month, List<Spend> spending) {
        Map<Long, Long> limits = new HashMap<>();
        db.sql("select distinct on (category_id) category_id, amount from budget where valid_from <= ? order by category_id, valid_from desc")
                .param(month.to()).query(rs -> {
                    limits.put(rs.getLong(1), rs.getLong(2));
                });
        return categories.findAllByOrderBySortAscIdAsc().stream()
                .filter(c -> c.isActive() && c.getKind() == Category.Kind.EXPENSE)
                .filter(c -> limits.getOrDefault(c.getId(), 0L) > 0 || c.isStarting())
                .map(c -> {
                    long limit = limits.getOrDefault(c.getId(), 0L);
                    long spent = spending.stream().filter(s -> c.getId().equals(s.categoryId())).mapToLong(Spend::amount).sum();
                    int percent = limit == 0 ? 0 : Math.clamp((spent * 100 + limit / 2) / limit, 0, 100);
                    return new BudgetView(c.getId(), c.getName(), c.getIcon(), c.getColour(), limit > 0, c.isCountsInDailyLimit(),
                            limit, spent, limit - spent, percent);
                }).toList();
    }

    /** Zero takes the limit away. */
    @Transactional
    public void set(long categoryId, long amount) {
        categories.findById(categoryId).filter(c -> c.getKind() == Category.Kind.EXPENSE).orElseThrow(() -> ApiException.notFound("category"));
        LocalDate from = month().from();
        db.sql("delete from budget where category_id = ? and valid_from >= ?").param(categoryId).param(from).update();
        db.sql("insert into budget (category_id, amount, valid_from) values (?, ?, ?)").param(categoryId).param(amount).param(from).update();
    }

    /** A new budget is a new category with a limit. A name he already has gets the limit instead. */
    @Transactional
    public long add(String name, String icon, long amount, boolean countsInDailyLimit) {
        String clean = name.strip();
        Category category = categories.findAll().stream()
                .filter(c -> c.getKind() == Category.Kind.EXPENSE && c.getName().equalsIgnoreCase(clean)).findFirst()
                .orElseGet(() -> {
                    if (!ICONS.containsKey(icon)) throw ApiException.bad("INVALID", "Choose a picture.");
                    return categories.saveAndFlush(new Category(clean, Category.Kind.EXPENSE, icon, ICONS.get(icon), countsInDailyLimit));
                });
        category.setActive(true);
        category.setCountsInDailyLimit(countsInDailyLimit);
        set(category.getId(), amount);
        return category.getId();
    }

    @Override
    public List<Draft> drafts(LocalDate today) {
        MonthPeriod month = month();
        String resets = month.to().plusDays(1).format(DateTimeFormatter.ofPattern("d MMMM", java.util.Locale.ENGLISH));
        List<Draft> out = new ArrayList<>();
        for (BudgetView b : thisMonth()) {
            if (!b.hasLimit() || b.spentPaise() * 100 < b.limitPaise() * 80) continue;
            boolean over = b.spentPaise() >= b.limitPaise();
            String key = "budget:%d:%s:%d:%d".formatted(b.categoryId(), month.from(), b.limitPaise(), over ? 100 : 80);
            out.add(over
                    ? new Draft(key, b.category() + " budget is used up", "You spent " + Money.rupees(b.spentPaise()) + " of " + Money.rupees(b.limitPaise())
                            + ". It starts fresh on " + resets + ".", "/budget/" + b.categoryId())
                    : new Draft(key, "80% of " + b.category() + " is used", Money.rupees(b.leftPaise()) + " left until " + resets + ".", "/budget/" + b.categoryId()));
        }
        return out;
    }

    private MonthPeriod month() {
        return MonthPeriod.containing(time.today(), users.theUser().getMonthStartDay());
    }
}
