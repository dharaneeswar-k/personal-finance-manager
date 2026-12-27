package app.money.home;

import app.money.account.Account;
import app.money.account.AccountService;
import app.money.account.AccountService.AccountView;
import app.money.auth.AppUser;
import app.money.auth.AppUsers;
import app.money.category.Categories;
import app.money.category.Category;
import app.money.common.IndiaTime;
import app.money.rules.MoneyRules;
import app.money.rules.MoneyRules.Spend;
import app.money.rules.MonthPeriod;
import app.money.rules.TxnStatus;
import app.money.sms.SmsInbox;
import app.money.transaction.Ledger;
import app.money.transaction.TransactionService;
import app.money.transaction.Txns;
import app.money.undiyal.DailyLimits;
import app.money.undiyal.UndiyalService;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Everything the Home screen needs, in the shape of reference-data/home.json. */
@RestController
public class HomeController {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH);
    private final AppUsers users;
    private final AccountService accounts;
    private final Categories categories;
    private final Ledger ledger;
    private final Txns txns;
    private final TransactionService transactions;
    private final DailyLimits limits;
    private final UndiyalService undiyal;
    private final IndiaTime time;
    private final JdbcClient db;
    private final SmsInbox inbox;

    HomeController(AppUsers users, AccountService accounts, Categories categories, Ledger ledger, Txns txns,
                   TransactionService transactions, DailyLimits limits, UndiyalService undiyal, IndiaTime time, JdbcClient db, SmsInbox inbox) {
        this.users = users;
        this.accounts = accounts;
        this.categories = categories;
        this.ledger = ledger;
        this.txns = txns;
        this.transactions = transactions;
        this.limits = limits;
        this.undiyal = undiyal;
        this.time = time;
        this.db = db;
        this.inbox = inbox;
    }

    public record Today(boolean limitSet, long leftPaise, long spentPaise, long limitPaise, long overPaise) {}
    public record Month(long incomePaise, long spentPaise, long savedPaise) {}
    public record Pot(boolean started, long totalPaise, Long yesterdayPaise) {}
    public record Budget(long categoryId, String category, String icon, String colour, long limitPaise, long spentPaise, long leftPaise, int barPercent) {}
    public record AccountItem(long id, String name, long balancePaise) {}
    public record AccountList(long totalPaise, List<AccountItem> items) {}
    public record Recent(long id, String name, String when, String account, long amountPaise) {}
    public record Home(String name, LocalDate date, Today today, Month month, Pot undiyal, long toCheckCount,
                       List<Budget> budgets, AccountList accounts, List<Recent> recent) {}

    @GetMapping("/api/home")
    @Transactional(readOnly = true)
    public Home home() {
        AppUser user = users.theUser();
        LocalDate date = time.today();
        MonthPeriod month = MonthPeriod.containing(date, user.getMonthStartDay());
        var movements = ledger.movements(month.from(), month.to());
        List<Spend> spending = Ledger.spending(movements);
        long spent = spending.stream().mapToLong(Spend::amount).sum();
        long income = movements.stream().mapToLong(MoneyRules::income).sum();

        var pot = undiyal.view();
        long limit = pot.today().limitPaise(), spentToday = pot.today().spentPaise();
        List<AccountItem> items = accounts.list().stream()
                .filter(a -> a.active() && a.type() != Account.Type.INVESTMENT)
                .map((AccountView a) -> new AccountItem(a.id(), a.name(), a.balancePaise())).toList();
        List<Recent> recent = transactions.views(txns.latest(date, Limit.of(4))).stream()
                .map(t -> new Recent(t.id(), t.name(), when(t.date(), date), t.account(), t.amountPaise())).toList();

        return new Home(user.getDisplayName(), date,
                new Today(!limits.all().isEmpty(), Math.max(0, limit - spentToday), spentToday, limit, Math.max(0, spentToday - limit)),
                new Month(income, spent, income - spent),
                new Pot(pot.started(), pot.totalPaise(), pot.yesterdayPaise()),
                txns.countByStatusAndDeletedAtIsNull(TxnStatus.NEEDS_CHECK) + inbox.countUnread(),
                budgets(month, spending),
                new AccountList(items.stream().mapToLong(AccountItem::balancePaise).sum(), items), recent);
    }

    private List<Budget> budgets(MonthPeriod month, List<Spend> spending) {
        Map<Long, Category> byId = categories.findAll().stream().collect(Collectors.toMap(Category::getId, Function.identity()));
        return db.sql("""
                        select b.category_id, b.amount from budget b join category c on c.id = b.category_id
                        where b.amount > 0 and c.active and b.valid_from =
                          (select max(x.valid_from) from budget x where x.category_id = b.category_id and x.valid_from <= :to)
                        order by c.sort, c.id""")
                .param("to", month.to())
                .query((rs, n) -> {
                    Category c = byId.get(rs.getLong(1));
                    long limit = rs.getLong(2);
                    long spent = spending.stream().filter(s -> c.getId().equals(s.categoryId())).mapToLong(Spend::amount).sum();
                    long percent = Math.clamp((spent * 100 + limit / 2) / limit, 0, 100);
                    return new Budget(c.getId(), c.getName(), c.getIcon(), c.getColour(), limit, spent, limit - spent, (int) percent);
                }).list();
    }

    static String when(LocalDate date, LocalDate today) {
        if (date.equals(today)) return "Today";
        if (date.equals(today.minusDays(1))) return "Yesterday";
        return date.format(DAY);
    }
}
