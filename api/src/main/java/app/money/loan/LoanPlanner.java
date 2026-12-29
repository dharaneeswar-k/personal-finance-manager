package app.money.loan;

import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.rules.LoanPlan;
import app.money.rules.LoanPlan.Keep;
import app.money.rules.LoanPlan.Month;
import app.money.rules.LoanPlan.Terms;
import app.money.rules.NoCostEmi;
import app.money.rules.PayOff;
import app.money.rules.PayOff.Debt;
import app.money.rules.PayOff.Way;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** "What if" for loans. It only counts and saves nothing. It shows numbers and never says what to do. */
@Service
public class LoanPlanner {
    private final Loans loans;
    private final IndiaTime time;

    LoanPlanner(Loans loans, IndiaTime time) {
        this.loans = loans;
        this.time = time;
    }

    /** One of rate, flatRate and emi is enough. With rate and emi, the number of months follows from them. */
    record Ask(long amount, int months, BigDecimal rate, BigDecimal flatRate, Long emi, LocalDate firstDue) {}

    /** The same loan for another time. */
    record Other(int months, long emiPaise, long interestPaise) {}
    /** After each year: what he paid in it, how much of that was interest, and what is left. */
    record Year(int year, long paidPaise, long interestPaise, long leftPaise) {}
    record Sum(long emiPaise, BigDecimal rate, int months, long interestPaise, long totalPaise, long lastPaise, LocalDate endsOn, List<Year> years, List<Other> others) {}

    Sum sum(Ask a) {
        long emi = a.emi() != null ? a.emi() : a.flatRate() != null ? LoanPlan.flatEmi(a.amount(), a.flatRate(), a.months()) : LoanPlan.emi(a.amount(), a.rate(), a.months());
        // A flat rate fixes the interest to the rupee, so its real rate is kept exact. Behind an EMI he typed there is a rate of the bank, mostly a short number.
        BigDecimal rate = a.flatRate() != null ? LoanPlan.rateFor(a.amount(), Collections.nCopies(a.months(), emi)) : a.rate() != null ? a.rate() : LoanPlan.rateFor(a.amount(), emi, a.months());
        // Rounded to paise, a loan in whole rupees can need a last rupee: only much less than the loan is a mistake.
        if (rate.compareTo(LoanPlan.HIGHEST_RATE.multiply(BigDecimal.valueOf(0.6))) > 0) throw ApiException.bad("TOO_MUCH", "That is more than 60% a year. Check the amount, the EMI and the months.");
        if (emi * a.months() < a.amount() - a.months() * 100L && a.rate() == null) throw ApiException.bad("TOO_LITTLE", "These EMIs do not pay back the whole amount. Check the amount, the EMI and the months.");
        LocalDate first = a.firstDue() == null ? time.today().plusMonths(1) : a.firstDue();
        List<Month> table = table(new Terms(a.amount(), rate, a.months(), emi, first));
        List<Year> years = new ArrayList<>();
        for (int from = 0; from < table.size(); from += 12) {
            List<Month> in = table.subList(from, Math.min(from + 12, table.size()));
            years.add(new Year(from / 12 + 1, in.stream().mapToLong(Month::pay).sum(), LoanPlan.interest(in), in.getLast().left()));
        }
        long interest = LoanPlan.interest(table);
        return new Sum(emi, rate, table.size(), interest, a.amount() + interest, table.getLast().pay(), table.getLast().due(), years, others(a.amount(), rate, table.size(), first));
    }

    /** A bit shorter and a bit longer, at the same rate. */
    private static List<Other> others(long amount, BigDecimal rate, int months, LocalDate first) {
        int step = months <= 12 ? 3 : months <= 36 ? 6 : months <= 84 ? 12 : 60;
        return IntStream.of(months - step, months + step).filter(m -> m >= 3 && m <= LoanPlan.MOST_MONTHS).mapToObj(m -> {
            long emi = LoanPlan.emi(amount, rate, m);
            return new Other(m, emi, LoanPlan.interest(table(new Terms(amount, rate, m, emi, first))));
        }).toList();
    }

    private static List<Month> table(Terms t) {
        try {
            return LoanPlan.table(t, List.of());
        } catch (LoanPlan.NeverEnds e) {
            throw ApiException.bad("NEVER_ENDS", "This EMI does not even cover the interest, so the loan would never end.");
        }
    }

    NoCostEmi.Cost noCost(long price, int months, BigDecimal rate, long fee, long lost) {
        if (lost + fee + NoCostEmi.percent(fee, NoCostEmi.GST) >= price) throw ApiException.bad("INVALID", "The fee and the lost discount are more than the price. Check them.");
        return NoCostEmi.of(price, months, rate, fee, lost);
    }

    /** savedPaise: interest he does not pay, less the charge. left: what is left after each EMI from now on. */
    public record Course(long emiPaise, long savedPaise, int fewer, LocalDate endsOn, List<Long> left) {}
    /** now: how it goes on without it. smaller is null when he pays more every month: then the EMI is what he changes. */
    public record Early(long chargePaise, LocalDate from, long leftPaise, Course now, Course shorter, Course smaller) {}

    /** Pay some of it early: once, or a bit more every month. */
    @Transactional(readOnly = true)
    public Early early(long id, long amount, boolean everyMonth) {
        LocalDate today = time.today();
        LoanState l = loans.one(id);
        if (l.over()) throw ApiException.bad("OVER", "This loan is over.");
        long left = l.on(today).left(), emi = l.open().getFirst().pay();
        Course now = way(l, l.table(), 0);
        if (everyMonth) return new Early(0, today, left, now, way(l, l.tableWith(LoanPlan.Change.emi(l.changeFrom(today), emi + amount)), 0), null);
        if (amount >= left) throw ApiException.bad("ALL", "This pays the whole loan. Use \"Close it\" instead.");
        long charge = l.about().closeCharge() == null ? 0 : NoCostEmi.percent(amount, l.about().closeCharge());
        charge += NoCostEmi.percent(charge, NoCostEmi.GST);
        return new Early(charge, today, left, now, way(l, l.tableWith(LoanPlan.Change.part(today, amount, Keep.EMI)), charge), way(l, l.tableWith(LoanPlan.Change.part(today, amount, Keep.MONTHS)), charge));
    }

    private static Course way(LoanState l, List<Month> table, long charge) {
        List<Month> open = table.subList(Math.min(l.paid(), table.size()), table.size());
        // The first EMI can still be the old one, so the one after it shows the new amount.
        long emi = open.isEmpty() ? 0 : open.get(Math.min(open.size() > 2 ? 1 : 0, open.size() - 1)).pay();
        return new Course(emi, LoanPlan.interest(l.table()) - LoanPlan.interest(table) - charge, l.table().size() - table.size(), open.isEmpty() ? null : open.getLast().due(), open.stream().map(Month::left).toList());
    }

    public record Ends(long id, String name, String icon, LocalDate on) {}
    public record Plan(int months, LocalDate freeOn, long interestPaise, List<Ends> ends) {}
    /** now: every loan just runs. rate: the highest interest first. smallest: the smallest loan first. */
    public record Order(int loans, long extraPaise, Plan now, Plan rate, Plan smallest) {}

    /** Some money extra each month: which loan should get it first? */
    @Transactional(readOnly = true)
    public Order order(long extra) {
        LocalDate today = time.today();
        List<LoanState> open = loans.all().stream().filter(l -> !l.over()).toList();
        List<Debt> debts = open.stream().map(l -> new Debt(l.id(), l.on(today).left(), l.rateOn(today), l.open().getFirst().pay())).toList();
        if (debts.isEmpty()) return new Order(0, extra, null, null, null);
        Map<Long, LoanState> byId = open.stream().collect(Collectors.toMap(LoanState::id, Function.identity()));
        Function<PayOff.Result, Plan> plan = r -> new Plan(r.months(), today.plusMonths(r.months()), r.interest(), r.ends().stream()
                .map(e -> new Ends(e.id(), byId.get(e.id()).about().name(), byId.get(e.id()).about().kind().icon, today.plusMonths(e.month()))).toList());
        return new Order(debts.size(), extra, plan.apply(PayOff.asNow(debts)), plan.apply(PayOff.with(debts, Way.RATE, extra)), plan.apply(PayOff.with(debts, Way.SMALLEST, extra)));
    }
}
