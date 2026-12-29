package app.money.plan;

import app.money.rules.Ahead;
import app.money.rules.Ahead.Spending;
import app.money.transaction.Ledger;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What he usually spends apart from bills and EMIs. From his own entries when there are enough, else his daily limit. */
@Service
public class UsualSpending {
    private static final int MOST_WEEKS = 12, LEAST_WEEKS = 4, LEAST_DAYS_WITH_SPENDING = 10;

    public record OneTime(String name, long amountPaise) {}
    /** weeks: how many weeks of entries it comes from. Null: his daily limit. oneTime: big buys that are not counted again. */
    public record Usual(Spending spending, Integer weeks, List<OneTime> oneTime) {}

    private final BillService bills;
    private final Ledger ledger;

    UsualSpending(BillService bills, Ledger ledger) {
        this.bills = bills;
        this.ledger = ledger;
    }

    /** Whole weeks of real spending when there are enough. Before that his daily limit, or null without one. */
    @Transactional(readOnly = true)
    public Usual of(LocalDate today, long limit) {
        LocalDate first = ledger.firstDay().orElse(today);
        int weeks = (int) Math.min(MOST_WEEKS, ChronoUnit.WEEKS.between(first, today));
        if (weeks >= LEAST_WEEKS) {
            int days = weeks * 7;
            var paid = bills.otherPayments(today.minusDays(days), today.minusDays(1));
            if (paid.stream().filter(p -> p.amountPaise() > 0).map(BillService.OtherPayment::date).distinct().count() >= LEAST_DAYS_WITH_SPENDING) {
                int once = Ahead.oneTime(paid.stream().map(BillService.OtherPayment::amountPaise).toList(), days);
                long total = paid.stream().skip(once).mapToLong(BillService.OtherPayment::amountPaise).sum();
                return new Usual(new Spending(total, days), weeks, paid.stream().limit(once).map(p -> new OneTime(p.name(), p.amountPaise())).toList());
            }
        }
        return limit == 0 ? null : new Usual(new Spending(limit, 1), null, List.of());
    }
}
