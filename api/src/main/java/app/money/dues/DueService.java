package app.money.dues;

import app.money.account.Account;
import app.money.account.AccountService;
import app.money.card.CardService;
import app.money.card.CardService.BillView;
import app.money.common.IndiaTime;
import app.money.invest.Holdings;
import app.money.loan.LoanBook;
import app.money.plan.BillService;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Everything that needs his money soon, in one list: bills, EMIs, credit cards and SIPs. */
@Service
public class DueService {
    private static final int DAYS = 30;

    public enum Kind { BILL, EMI, CARD, SIP }

    /** id is the bill, the loan, the card or the fund. soFar: a card bill that is not made yet, so it can still grow. */
    public record Due(Kind kind, long id, String name, String icon, long amountPaise, LocalDate date, long inDays, boolean soFar) {}

    /** havePaise: what is in his banks, wallets and cash to pay with. shortPaise: the most that is missing on any day, with his regular income counted from the day it comes. */
    public record Dues(long totalPaise, long havePaise, long shortPaise, List<Due> items) {}

    private final BillService bills;
    private final CardService cards;
    private final Holdings holdings;
    private final LoanBook loans;
    private final AccountService accounts;
    private final IndiaTime time;

    DueService(BillService bills, CardService cards, Holdings holdings, LoanBook loans, AccountService accounts, IndiaTime time) {
        this.bills = bills;
        this.cards = cards;
        this.holdings = holdings;
        this.loans = loans;
        this.accounts = accounts;
        this.time = time;
    }

    @Transactional(readOnly = true)
    public Dues view() {
        List<Due> items = next30Days();
        long have = accounts.list().stream().filter(a -> a.active() && a.type() != Account.Type.CARD && a.type() != Account.Type.INVESTMENT)
                .mapToLong(a -> a.balancePaise()).sum();
        return new Dues(items.stream().mapToLong(Due::amountPaise).sum(), have, missing(have, items), items);
    }

    private long missing(long have, List<Due> items) {
        List<BillService.ToPay> income = bills.toComeUntil(time.today().plusDays(DAYS));
        long most = 0, paid = 0;
        for (Due d : items) {
            paid += d.amountPaise();
            long came = income.stream().filter(i -> !i.due().isAfter(d.date())).mapToLong(BillService.ToPay::amountPaise).sum();
            most = Math.max(most, paid - have - came);
        }
        return most;
    }

    @Transactional(readOnly = true)
    public List<Due> next30Days() {
        return until(time.today().plusDays(DAYS));
    }

    /** Late ones first, then by date. */
    @Transactional(readOnly = true)
    public List<Due> until(LocalDate until) {
        LocalDate today = time.today();
        List<Due> out = new ArrayList<>();
        for (var b : bills.toPayUntil(until)) out.add(new Due(Kind.BILL, b.id(), b.name(), b.icon(), b.amountPaise(), b.due(), ChronoUnit.DAYS.between(today, b.due()), false));
        for (var e : loans.toPayUntil(until)) out.add(new Due(Kind.EMI, e.loanId(), e.name(), e.icon(), e.amount(), e.date(), ChronoUnit.DAYS.between(today, e.date()), false));
        for (var c : cards.list()) {
            if (c.details() == null) continue;
            add(out, c, c.details().bill(), false, until);
            add(out, c, c.details().next(), true, until);
        }
        for (var s : holdings.sipsUntil(until)) out.add(new Due(Kind.SIP, s.id(), s.name(), "sip", s.amount(), s.date(), ChronoUnit.DAYS.between(today, s.date()), false));
        out.sort(Comparator.comparing(Due::date));
        return out;
    }

    private static void add(List<Due> out, CardService.CardView c, BillView b, boolean soFar, LocalDate until) {
        if (b.openPaise() > 0 && !b.dueDate().isAfter(until)) out.add(new Due(Kind.CARD, c.id(), c.name(), "credit-card", b.openPaise(), b.dueDate(), b.inDays(), soFar));
    }
}
