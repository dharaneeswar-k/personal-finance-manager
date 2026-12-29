package app.money.report;

import app.money.account.Account;
import app.money.account.AccountService;
import app.money.auth.AppUsers;
import app.money.common.IndiaTime;
import app.money.invest.InvestmentView;
import app.money.loan.LoanBook;
import app.money.people.PeopleService;
import app.money.rules.MonthPeriod;
import app.money.transaction.Ledger;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.NavigableMap;
import java.util.function.ToLongFunction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What he owns minus what he owes. Card debt is a negative balance, so it is already taken away.
 * Earlier days are counted back from today, never saved: when he corrects a balance or an old entry, the whole line is right.
 */
@Service
public class NetWorth {
    private static final int EVERY_DAY = 62;

    public record Point(LocalDate date, long amountPaise) {}
    /** monthPaise: how much it changed in his month so far. monthGrowthPaise: the part of that which his investments made. */
    public record View(long totalPaise, long accountsPaise, long investmentsPaise, long owedToMePaise, long iOwePaise, long loansPaise,
                       long monthPaise, long monthGrowthPaise, List<Point> line) {}

    private final AccountService accounts;
    private final InvestmentView investments;
    private final PeopleService people;
    private final LoanBook loans;
    private final Ledger ledger;
    private final AppUsers users;
    private final IndiaTime time;

    NetWorth(AccountService accounts, InvestmentView investments, PeopleService people, LoanBook loans, Ledger ledger, AppUsers users, IndiaTime time) {
        this.accounts = accounts;
        this.investments = investments;
        this.people = people;
        this.loans = loans;
        this.ledger = ledger;
        this.users = users;
        this.time = time;
    }

    /** The line has a point for each day, or for each week when he has more than two months of entries. One year at most. */
    @Transactional(readOnly = true)
    public View view() {
        long inAccounts = accounts.list().stream().filter(a -> a.active() && a.type() != Account.Type.INVESTMENT).mapToLong(a -> a.balancePaise()).sum();
        long invested = investments.worth();
        var friends = people.all();
        LocalDate today = time.today();
        long borrowed = loans.owed(today);
        long total = inAccounts + invested + friends.owedToMePaise() - friends.iOwePaise() - borrowed;

        LocalDate yearAgo = today.minusYears(1);
        LocalDate beforeMonth = MonthPeriod.containing(today, users.theUser().getMonthStartDay()).from().minusDays(1);
        LocalDate start = ledger.firstDay().map(d -> d.minusDays(1)).filter(d -> d.isAfter(yearAgo)).orElse(ledger.firstDay().isPresent() ? yearAgo : today);
        var changes = ledger.earnedLessSpent(start.isBefore(beforeMonth) ? start : beforeMonth);
        ToLongFunction<LocalDate> grown = investments.grownBy();
        long grownNow = grown.applyAsLong(today);
        var paidBack = loans.onNetWorth();
        ToLongFunction<LocalDate> worthOn = day -> total - after(changes, day) - after(paidBack, day) - (grownNow - grown.applyAsLong(day));

        List<Point> line = new ArrayList<>();
        int step = ChronoUnit.DAYS.between(start, today) <= EVERY_DAY ? 1 : 7;
        for (LocalDate day = today; !day.isBefore(start); day = day.minusDays(step)) line.addFirst(new Point(day, worthOn.applyAsLong(day)));
        return new View(total, inAccounts, invested, friends.owedToMePaise(), friends.iOwePaise(), borrowed,
                total - worthOn.applyAsLong(beforeMonth), grownNow - grown.applyAsLong(beforeMonth), line);
    }

    private static long after(NavigableMap<LocalDate, Long> changes, LocalDate day) {
        return changes.tailMap(day, false).values().stream().mapToLong(Long::longValue).sum();
    }
}
