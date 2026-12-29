package app.money.coach;

import app.money.auth.AppUsers;
import app.money.card.CardService;
import app.money.common.IndiaTime;
import app.money.invest.Holdings;
import app.money.loan.LoanBook;
import app.money.plan.BillService;
import app.money.plan.UsualSpending;
import app.money.rules.MoneyRules;
import app.money.rules.MonthPeriod;
import app.money.transaction.Ledger;
import app.money.undiyal.UndiyalService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Numbers that more than one part of the coach needs, so they are the same everywhere. */
@Component
class Facts {
    private static final int A_MONTH = 30;

    /** One of his months that is over. */
    record Month(LocalDate from, LocalDate to, long in, long out) {
        long saved() {
            return in - out;
        }
    }

    /**
     * How long his money lasts without a salary. deposits: fixed deposits that he can break. needs: bills, EMIs and usual spending of one month.
     * tenths: months with one number after the point, 24 is 2.4. Null when nobody knows what he needs.
     */
    record Reach(long accounts, long deposits, long cards, long bills, long emis, long spending, Long tenths) {
        long total() {
            return accounts + deposits - cards;
        }

        long needs() {
            return bills + emis + spending;
        }
    }

    private final Ledger ledger;
    private final AppUsers users;
    private final BillService bills;
    private final LoanBook loans;
    private final CardService cards;
    private final Holdings holdings;
    private final UsualSpending usual;
    private final UndiyalService undiyal;
    private final IndiaTime time;

    Facts(Ledger ledger, AppUsers users, BillService bills, LoanBook loans, CardService cards, Holdings holdings, UsualSpending usual, UndiyalService undiyal, IndiaTime time) {
        this.ledger = ledger;
        this.users = users;
        this.bills = bills;
        this.loans = loans;
        this.cards = cards;
        this.holdings = holdings;
        this.usual = usual;
        this.undiyal = undiyal;
        this.time = time;
    }

    MonthPeriod thisMonth() {
        return month(time.today());
    }

    MonthPeriod month(LocalDate day) {
        return MonthPeriod.containing(day, users.theUser().getMonthStartDay());
    }

    /** His last whole months, the newest first. A month counts when he had entries before it began and money came in. */
    List<Month> months(int most) {
        LocalDate first = ledger.firstDay().orElse(null);
        List<Month> out = new ArrayList<>();
        if (first == null) return out;
        MonthPeriod p = month(thisMonth().from().minusDays(1));
        while (out.size() < most && !p.from().isBefore(first)) {
            Month m = between(p.from(), p.to());
            if (m.in() > 0) out.add(m);
            p = month(p.from().minusDays(1));
        }
        return out;
    }

    Month between(LocalDate from, LocalDate to) {
        var moved = ledger.movements(from, to);
        return new Month(from, to, moved.stream().mapToLong(MoneyRules::income).sum(), Ledger.spending(moved).stream().mapToLong(MoneyRules.Spend::amount).sum());
    }

    Reach reach(long accounts) {
        LocalDate today = time.today();
        var his = cards.list();
        var held = his.stream().map(CardService.CardView::details).filter(Objects::nonNull).map(CardService.Details::fd).filter(Objects::nonNull).map(CardService.FdView::id).collect(Collectors.toSet());
        // A deposit that a card stands on cannot be broken while he has the card.
        long deposits = holdings.fds().stream().filter(f -> !held.contains(f.id())).mapToLong(f -> f.valueOn(today)).sum();
        long owed = his.stream().mapToLong(c -> Math.max(0, c.owedPaise())).sum();
        var u = usual.of(today, undiyal.view().today().limitPaise());
        long bill = bills.perMonth(false), emi = loans.perMonth(), spending = u == null ? 0 : u.spending().in(A_MONTH), needs = bill + emi + spending;
        long total = accounts + deposits - owed;
        return new Reach(accounts, deposits, owed, bill, emi, spending, u == null || needs == 0 ? null : Math.max(0, total) * 10 / needs);
    }

    /** What comes in one month: his regular money, else what came on average in his last months. Null when nobody knows. */
    Long income(List<Month> months) {
        long regular = bills.perMonth(true);
        if (regular > 0) return regular;
        return months.isEmpty() ? null : months.stream().mapToLong(Month::in).sum() / months.size();
    }

    /** What is left over in a month, on average. Null before his first whole month. */
    static Long saved(List<Month> months) {
        return months.isEmpty() ? null : Math.floorDiv(months.stream().mapToLong(Month::saved).sum(), (long) months.size());
    }
}
