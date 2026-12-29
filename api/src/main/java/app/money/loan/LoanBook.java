package app.money.loan;

import app.money.rules.LoanPlan.Month;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What the other parts of the app need to know about his loans: what is due, what he owes, and what it costs. */
@Service
public class LoanBook {
    private final Loans loans;

    LoanBook(Loans loans) {
        this.loans = loans;
    }

    /** One EMI that he still has to pay. number: which one, so the same loan can be there twice. */
    public record EmiDue(long loanId, String name, String icon, int number, long amount, LocalDate date) {}

    /** The EMIs up to a day, late ones too. An EMI on a credit card is in it on its own day: from then on it takes from the card. */
    @Transactional(readOnly = true)
    public List<EmiDue> toPayUntil(LocalDate until) {
        List<EmiDue> out = new ArrayList<>();
        for (LoanState l : loans.all()) {
            for (Month m : l.open()) if (!m.due().isAfter(until)) out.add(new EmiDue(l.id(), l.about().name(), l.about().kind().icon, m.number(), m.pay(), m.due()));
        }
        out.sort(Comparator.comparing(EmiDue::date).thenComparing(EmiDue::loanId));
        return out;
    }

    @Transactional(readOnly = true)
    public long dueUntil(LocalDate until) {
        return toPayUntil(until).stream().mapToLong(EmiDue::amount).sum();
    }

    /** All that is left of his loans today, without the interest that is still to come. */
    @Transactional(readOnly = true)
    public long owed(LocalDate today) {
        return loans.all().stream().mapToLong(l -> l.on(today).left()).sum();
    }

    /** All EMIs of one month together. */
    @Transactional(readOnly = true)
    public long perMonth() {
        return loans.all().stream().filter(l -> !l.over()).mapToLong(l -> l.open().getFirst().pay()).sum();
    }

    /** What the interest of one loan still costs, by due day. */
    public record InterestDue(String name, LocalDate date, long amount) {}

    @Transactional(readOnly = true)
    public List<InterestDue> interestUntil(LocalDate until) {
        return loans.all().stream().flatMap(l -> l.open().stream().filter(m -> !m.due().isAfter(until) && m.interest() > 0)
                .map(m -> new InterestDue(l.about().name(), m.due(), m.interest()))).toList();
    }

    /** How his loans changed what he is worth, by day. */
    @Transactional(readOnly = true)
    public NavigableMap<LocalDate, Long> onNetWorth() {
        NavigableMap<LocalDate, Long> out = new TreeMap<>();
        loans.all().forEach(l -> l.onNetWorth().forEach((day, amount) -> out.merge(day, amount, Long::sum)));
        return out;
    }
}
