package app.money.plan;

import app.money.account.Account;
import app.money.account.AccountService;
import app.money.auth.AppUsers;
import app.money.card.CardService;
import app.money.common.IndiaTime;
import app.money.invest.Holdings;
import app.money.loan.LoanBook;
import app.money.rules.MonthPeriod;
import app.money.undiyal.UndiyalService;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** "Can I afford this?" from docs/04-money-rules.md. A calculation with its parts, not advice. */
@Service
class AffordService {
    /** until is the day before the next salary, or the end of his month when no salary is planned. */
    record View(long freePaise, long havePaise, long billsPaise, long emisPaise, long cardsPaise, long sipsPaise, long goalsPaise, long undiyalPaise, long dailyPaise, long dailyLimitPaise,
                LocalDate until, boolean salaryKnown) {}

    private final AccountService accounts;
    private final BillService bills;
    private final CardService cards;
    private final Holdings holdings;
    private final LoanBook loans;
    private final GoalService goals;
    private final UndiyalService undiyal;
    private final AppUsers users;
    private final IndiaTime time;
    private final SetAside setAside;

    AffordService(AccountService accounts, BillService bills, CardService cards, Holdings holdings, LoanBook loans, GoalService goals, UndiyalService undiyal, AppUsers users, IndiaTime time, SetAside setAside) {
        this.accounts = accounts;
        this.bills = bills;
        this.cards = cards;
        this.holdings = holdings;
        this.loans = loans;
        this.goals = goals;
        this.undiyal = undiyal;
        this.users = users;
        this.time = time;
        this.setAside = setAside;
    }

    @Transactional(readOnly = true)
    public View view() {
        LocalDate today = time.today();
        MonthPeriod month = MonthPeriod.containing(today, users.theUser().getMonthStartDay());
        LocalDate salary = bills.nextSalary();
        boolean known = salary != null && salary.isAfter(today);
        LocalDate until = known ? salary.minusDays(1) : month.to();
        long have = accounts.list().stream().filter(a -> a.active() && (a.type() == Account.Type.BANK || a.type() == Account.Type.CASH || a.type() == Account.Type.WALLET))
                .mapToLong(a -> a.balancePaise()).sum();
        var pot = undiyal.view();
        long limit = pot.today().limitPaise();
        // Today: only what is left of its limit. The money already spent has left the account.
        long daily = Math.max(0, limit - pot.today().spentPaise()) + limit * ChronoUnit.DAYS.between(today, until);
        long due = bills.dueUntil(until), emis = loans.dueUntil(until), owed = cards.dueUntil(until), sips = holdings.sipsUntil(until).stream().mapToLong(Holdings.SipDue::amount).sum(), planned = setAside.stillToPutAside().orElseGet(() -> goals.stillPlannedSince(month.from()));
        return new View(have - due - emis - owed - sips - planned - pot.totalPaise() - daily, have, due, emis, owed, sips, planned, pot.totalPaise(), daily, limit, until, known);
    }
}
