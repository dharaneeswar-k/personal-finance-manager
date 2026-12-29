package app.money.home;

import app.money.account.Account;
import app.money.account.AccountService;
import app.money.account.AccountService.AccountView;
import app.money.auth.AppUser;
import app.money.auth.AppUsers;
import app.money.budget.BudgetService;
import app.money.budget.BudgetService.BudgetView;
import app.money.common.IndiaTime;
import app.money.dues.DueService;
import app.money.dues.DueService.Due;
import app.money.notice.NoticeService;
import app.money.payday.PayDayService;
import app.money.plan.BillService;
import app.money.rules.MoneyRules;
import app.money.rules.MoneyRules.Spend;
import app.money.rules.MonthPeriod;
import app.money.rules.TxnStatus;
import app.money.setup.SetupService;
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
import org.springframework.data.domain.Limit;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Everything the Home screen needs, in the shape of reference-data/home.json. */
@RestController
public class HomeController {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH);
    private final AppUsers users;
    private final AccountService accounts;
    private final Ledger ledger;
    private final Txns txns;
    private final TransactionService transactions;
    private final DailyLimits limits;
    private final UndiyalService undiyal;
    private final IndiaTime time;
    private final BudgetService budgets;
    private final NoticeService notices;
    private final SmsInbox inbox;
    private final DueService dues;
    private final BillService bills;
    private final PayDayService payDay;
    private final SetupService setup;

    HomeController(AppUsers users, AccountService accounts, Ledger ledger, Txns txns,
                   TransactionService transactions, DailyLimits limits, UndiyalService undiyal, IndiaTime time, SmsInbox inbox, BudgetService budgets, NoticeService notices,
                   DueService dues, BillService bills, PayDayService payDay, SetupService setup) {
        this.users = users;
        this.accounts = accounts;
        this.ledger = ledger;
        this.txns = txns;
        this.transactions = transactions;
        this.limits = limits;
        this.undiyal = undiyal;
        this.time = time;
        this.budgets = budgets;
        this.notices = notices;
        this.inbox = inbox;
        this.dues = dues;
        this.bills = bills;
        this.payDay = payDay;
        this.setup = setup;
    }

    public record Today(boolean limitSet, long leftPaise, long spentPaise, long limitPaise, long overPaise) {}
    public record Month(long incomePaise, long spentPaise, long savedPaise) {}
    public record Pot(boolean started, long totalPaise, Long yesterdayPaise) {}
    public record AccountItem(long id, String name, long balancePaise) {}
    public record AccountList(long totalPaise, List<AccountItem> items) {}
    public record Recent(long id, String name, String when, String account, long amountPaise) {}
    /**
     * The one question Home asks him. SPLIT: his salary is here and not split yet. ARRIVED: did this regular money come?
     * SETUP: the app is new and most of it is empty. SALARY: nothing came this month, and I do not know his pay day.
     */
    public record Ask(String kind, Long billId, String name, Long amountPaise) {}
    public record Home(String name, LocalDate date, Today today, Month month, Pot undiyal, long toCheckCount, long unread, Ask ask, List<Due> payNext,
                       List<BudgetView> budgets, AccountList accounts, List<Recent> recent) {}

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
                txns.countByStatusAndDeletedAtIsNull(TxnStatus.NEEDS_CHECK) + inbox.countUnread(), notices.unread(),
                ask(income), dues.next30Days().stream().limit(3).toList(),
                budgets.view(month, spending),
                new AccountList(items.stream().mapToLong(AccountItem::balancePaise).sum(), items), recent);
    }

    private Ask ask(long income) {
        var salary = payDay.salaryToSplit();
        if (salary.isPresent()) return new Ask("SPLIT", null, null, salary.get());
        var late = bills.shouldHaveCome();
        if (late.isPresent()) return new Ask("ARRIVED", late.get().id(), late.get().name(), late.get().amountPaise());
        if (setup.isNew()) return new Ask("SETUP", null, null, null);
        return income == 0 && setup.isOpen(SetupService.Step.SALARY) ? new Ask("SALARY", null, null, null) : null;
    }

    static String when(LocalDate date, LocalDate today) {
        if (date.equals(today)) return "Today";
        if (date.equals(today.minusDays(1))) return "Yesterday";
        return date.format(DAY);
    }
}
