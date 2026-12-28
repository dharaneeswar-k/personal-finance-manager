package app.money.report;

import app.money.common.IndiaTime;
import app.money.invest.InvestmentView;
import app.money.plan.BillService;
import app.money.plan.GoalService;
import app.money.report.NetWorth.Point;
import app.money.rules.Ahead;
import app.money.rules.Ahead.Flow;
import app.money.rules.Ahead.Spending;
import app.money.transaction.Ledger;
import app.money.undiyal.UndiyalService;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What he will have in one year if he goes on like this, with every part of the sum. See docs/04-money-rules.md. */
@Service
public class YearAhead {
    private static final int MOST_WEEKS = 12, LEAST_WEEKS = 4, LEAST_DAYS_WITH_SPENDING = 10;

    public record Part(List<String> names, long amountPaise) {}
    public record OneTime(String name, long amountPaise) {}

    /**
     * ready: false when the salary, or both the daily limit and enough entries, are missing. Then the rest is empty.
     * weeks: how many weeks of his entries the spending comes from. Null: it is his daily limit for every day.
     * oneTime: big buys that are not counted again. pricedPaise: stocks, funds and gold, which stay at today's price.
     * goalsPaise: what his goals of this year cost. They are not taken away, he may not buy them.
     */
    public record View(boolean ready, boolean needsSalary, boolean needsLimit, LocalDate from, LocalDate until, long nowPaise, Part income, Part bills, Part costs,
                       long spendingPaise, long dailyLimitPaise, Integer weeks, List<OneTime> oneTime, long interestPaise, long pricedPaise, long goalsPaise,
                       long savedPerMonthPaise, long thenPaise, List<Point> line) {}

    private record Usual(Spending spending, Integer weeks, List<OneTime> oneTime) {}

    private final NetWorth netWorth;
    private final BillService bills;
    private final GoalService goals;
    private final InvestmentView investments;
    private final UndiyalService undiyal;
    private final Ledger ledger;
    private final IndiaTime time;

    YearAhead(NetWorth netWorth, BillService bills, GoalService goals, InvestmentView investments, UndiyalService undiyal, Ledger ledger, IndiaTime time) {
        this.netWorth = netWorth;
        this.bills = bills;
        this.goals = goals;
        this.investments = investments;
        this.undiyal = undiyal;
        this.ledger = ledger;
        this.time = time;
    }

    @Transactional(readOnly = true)
    public View view() {
        LocalDate today = time.today(), until = today.plusMonths(Ahead.MONTHS);
        long now = netWorth.view().totalPaise(), limit = undiyal.view().today().limitPaise();
        var income = bills.toComeUntil(until);
        Usual usual = usual(today, limit);
        if (income.isEmpty() || usual == null) {
            return new View(false, income.isEmpty(), usual == null, today, until, now, null, null, null, 0, limit, null, List.of(), 0, 0, 0, 0, now, List.of());
        }
        var toPay = bills.toPayUntil(until);
        var costs = goals.year().costs().stream().filter(c -> !c.done() && !c.dueOn().isAfter(until)).toList();
        List<Flow> flows = new ArrayList<>();
        income.forEach(i -> flows.add(new Flow(i.due(), i.amountPaise())));
        toPay.forEach(b -> flows.add(new Flow(b.due(), -b.amountPaise())));
        costs.forEach(c -> flows.add(new Flow(c.dueOn(), -c.amountPaise())));

        var steps = Ahead.steps(today, now, flows, usual.spending(), investments::interestUntil);
        long then = steps.getLast().amount(), interest = investments.interestUntil(until);
        return new View(true, false, false, today, until, now,
                new Part(income.stream().map(BillService.ToPay::name).distinct().toList(), income.stream().mapToLong(BillService.ToPay::amountPaise).sum()),
                new Part(toPay.stream().map(BillService.ToPay::name).distinct().toList(), toPay.stream().mapToLong(BillService.ToPay::amountPaise).sum()),
                new Part(costs.stream().map(GoalService.CostView::name).toList(), costs.stream().mapToLong(GoalService.CostView::amountPaise).sum()),
                usual.spending().in(ChronoUnit.DAYS.between(today, until)), limit, usual.weeks(), usual.oneTime(), interest, investments.priced(),
                goals.goals().stream().filter(g -> !g.emergency() && !g.targetDate().isBefore(today) && !g.targetDate().isAfter(until)).mapToLong(GoalService.GoalView::targetPaise).sum(),
                (then - now - interest) / Ahead.MONTHS, then, steps.stream().map(s -> new Point(s.date(), s.amount())).toList());
    }

    /** Whole weeks of real spending when there are enough. Before that his daily limit, or null without one. */
    private Usual usual(LocalDate today, long limit) {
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
