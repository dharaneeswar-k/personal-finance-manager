package app.money.loan;

import app.money.loan.Loans.Change;
import app.money.loan.Loans.Edit;
import app.money.loan.Loans.Loan;
import app.money.loan.Loans.Payment;
import app.money.rules.LoanPlan;
import app.money.rules.LoanPlan.Kind;
import app.money.rules.LoanPlan.Month;
import app.money.rules.LoanPlan.Now;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Stream;

/** One loan with everything that happened to it, and its table. Every number about a loan comes from here. */
final class LoanState {
    private final Loan loan;
    private final List<Payment> payments;
    private final List<Change> changes;
    private final List<Month> table;

    LoanState(Loan loan, List<Payment> payments, List<Change> changes) {
        this.loan = loan;
        this.payments = payments;
        this.changes = changes;
        List<Month> all = LoanPlan.table(loan.about().terms(), plan(changes));
        // EMIs that were late when he closed it are in what he paid that day.
        this.table = closing().isPresent() ? all.subList(0, Math.min(paid(), all.size())) : all;
    }

    static List<LoanPlan.Change> plan(List<Change> changes) {
        return changes.stream().map(Change::what).toList();
    }

    long id() {
        return loan.id();
    }

    Loan loan() {
        return loan;
    }

    Edit about() {
        return loan.about();
    }

    List<Payment> payments() {
        return payments;
    }

    List<Change> changes() {
        return changes;
    }

    List<Month> table() {
        return table;
    }

    /** With one more change that he only thinks about. */
    List<Month> tableWith(LoanPlan.Change more) {
        return LoanPlan.table(about().terms(), Stream.concat(plan(changes).stream(), Stream.of(more)).toList());
    }

    int paid() {
        return loan.about().paidBefore() + payments.size();
    }

    Optional<Change> closing() {
        return changes.stream().filter(c -> c.what().kind() == Kind.CLOSE).findFirst();
    }

    boolean over() {
        return closing().isPresent() || paid() >= table.size();
    }

    /** The day it ended, or null. */
    LocalDate overOn() {
        if (closing().isPresent()) return closing().get().what().date();
        if (!over()) return null;
        return payments.isEmpty() ? table.getLast().due() : payments.getLast().paidOn();
    }

    /** The EMIs he still has to pay, the next one first. */
    List<Month> open() {
        return over() ? List.of() : table.subList(paid(), table.size());
    }

    Now on(LocalDate day) {
        return over() ? new Now(0, 0) : LoanPlan.on(about().terms(), plan(changes), paid(), day);
    }

    /** The rate on a day, also when an EMI from before a new rate is still open. */
    BigDecimal rateOn(LocalDate day) {
        return changes.stream().map(Change::what).filter(c -> c.kind() == Kind.RATE && !c.date().isAfter(day)).map(LoanPlan.Change::rate).reduce(about().rate(), (old, now) -> now);
    }

    /** What was left right before he closed it. */
    long leftBeforeClosing() {
        List<LoanPlan.Change> before = plan(changes).stream().filter(c -> c.kind() != Kind.CLOSE).toList();
        return closing().map(c -> LoanPlan.on(about().terms(), before, paid(), c.what().date()).left()).orElse(0L);
    }

    long interestPaid() {
        long closing = closing().map(c -> Math.max(0, c.what().amount() - c.charge() - leftBeforeClosing())).orElse(0L);
        return LoanPlan.interest(table.subList(0, Math.min(paid(), table.size()))) + closing;
    }

    /** The day from which a change can still move something: the last paid due day, or today. */
    LocalDate changeFrom(LocalDate today) {
        LocalDate paid = LoanPlan.due(about().terms(), paid());
        return paid.isAfter(today) ? paid : today;
    }

    /**
     * How paying it back made him richer, by day: a loan is money he owes, so each part of it that he pays back counts.
     * A new loan for a thing he bought makes him poorer on the day he added it. One that was already running counts as always there.
     */
    NavigableMap<LocalDate, Long> onNetWorth() {
        NavigableMap<LocalDate, Long> out = new TreeMap<>();
        if (about().paidBefore() == 0 && about().firstDue().isAfter(loan.addedOn())) out.merge(loan.addedOn(), loan.moneyIn() - about().amount(), Long::sum);
        for (Payment p : payments) if (p.number() <= table.size()) out.merge(p.paidOn(), table.get(p.number() - 1).principal(), Long::sum);
        for (Change c : changes) {
            if (c.what().kind() == Kind.PART) out.merge(c.what().date(), c.what().amount(), Long::sum);
            if (c.what().kind() == Kind.CLOSE) out.merge(c.what().date(), leftBeforeClosing(), Long::sum);
        }
        return out;
    }
}
