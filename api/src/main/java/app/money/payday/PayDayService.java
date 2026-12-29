package app.money.payday;

import app.money.account.Account;
import app.money.account.AccountService;
import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.common.Money;
import app.money.notice.NoticeSource;
import app.money.payday.Line.Key;
import app.money.payday.Line.Kind;
import app.money.payday.PayMonths.Came;
import app.money.payday.PayMonths.Month;
import app.money.payday.PayMonths.Part;
import app.money.payday.SplitPlanner.Plan;
import app.money.payday.SplitRules.Rule;
import app.money.plan.BillService;
import app.money.plan.BillService.Salary;
import app.money.plan.GoalService;
import app.money.plan.SetAside;
import app.money.rules.SalarySplit;
import app.money.transaction.Ledger;
import app.money.transaction.TransactionService;
import app.money.undiyal.UndiyalService;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Pay day: the salary comes, he splits it, and the days until the next one share what is left. No money moves by itself. */
@Service
public class PayDayService implements NoticeSource, SetAside {
    /** A salary that came longer ago is no news. A regular salary this far from its day is still that one. */
    private static final int STILL_NEWS = 10, SAME_SALARY = 15, LAST_DAYS = 5;
    private final BillService bills;
    private final GoalService goals;
    private final SplitPlanner planner;
    private final SplitRules rules;
    private final PayMonths months;
    private final UndiyalService undiyal;
    private final AccountService accounts;
    private final Ledger ledger;
    private final TransactionService transactions;
    private final IndiaTime time;

    PayDayService(BillService bills, GoalService goals, SplitPlanner planner, SplitRules rules, PayMonths months, UndiyalService undiyal, AccountService accounts, Ledger ledger, TransactionService transactions, IndiaTime time) {
        this.bills = bills;
        this.goals = goals;
        this.planner = planner;
        this.rules = rules;
        this.months = months;
        this.undiyal = undiyal;
        this.accounts = accounts;
        this.ledger = ledger;
        this.transactions = transactions;
        this.time = time;
    }

    /** CAME: a salary is here and not split yet. WAITING: the plan for the next one. */
    public enum State { NO_SALARY, WAITING, CAME, RUNNING }

    /** Where the money of a plan comes from: the salary the bank told about, one he types in, or what he has now. */
    public enum Source { ENTRY, TYPED, BALANCE }

    record SalaryView(long billId, String name, long amountPaise, LocalDate date, long inDays) {}
    record CameView(long txnId, long amountPaise, LocalDate date, String account) {}
    /** done: paid, or ticked off. */
    public record PartView(long id, Kind kind, Long ref, String name, String icon, LocalDate due, long amountPaise, boolean done) {}
    /**
     * poolPaise: for daily spending, all days. leftPaise: what is left of it for today and the days after, before today's spending. safePaise: that, shared by the days left.
     * fresh: what is due before the next salary and was not known on pay day.
     */
    public record MonthView(long id, LocalDate from, LocalDate until, int day, int days, int daysLeft, long salaryPaise, long gonePaise, List<PartView> parts, long poolPaise, long spentPaise, long intoPotPaise,
                     long leftPaise, long safePaise, long limitPaise, long spentTodayPaise, boolean nextDays, boolean lastDays, List<PartView> fresh) {}
    /** savedPaise: what he put aside and invested. unusedPaise: daily money that nobody spent and that is not in the pot. */
    public record Review(long id, LocalDate from, LocalDate until, long salaryPaise, long poolPaise, long spentPaise, long intoPotPaise, long unusedPaise, long savedPaise, long notDonePaise) {}
    record View(State state, SalaryView salary, CameView came, Plan plan, MonthView month, Review last, boolean nextDays, long balancePaise) {}

    @Transactional(readOnly = true)
    public View view() {
        LocalDate today = time.today();
        Optional<Salary> salary = bills.salary();
        Optional<Month> latest = months.latest();
        Optional<Came> came = came(today, salary, latest);
        boolean runs = latest.filter(m -> m.runsOn(today)).isPresent();
        State state = came.isPresent() ? State.CAME : runs ? State.RUNNING : salary.isPresent() ? State.WAITING : State.NO_SALARY;
        Plan plan = switch (state) {
            case CAME -> planFor(came.get(), salary, today);
            case WAITING -> next(salary.get(), today);
            default -> null;
        };
        return new View(state, salary.map(s -> new SalaryView(s.billId(), s.name(), s.amountPaise(), s.next(), ChronoUnit.DAYS.between(today, s.next()))).orElse(null),
                came.map(c -> new CameView(c.txnId(), c.amount(), c.date(), c.account())).orElse(null), plan,
                runs ? month(latest.get(), today) : null, months.all().stream().filter(m -> !m.runsOn(today)).findFirst().map(this::review).orElse(null),
                latest.map(Month::nextDays).orElse(false), freeNow());
    }

    /** Home asks him to split it. */
    @Transactional(readOnly = true)
    public Optional<Long> salaryToSplit() {
        return came(time.today(), bills.salary(), months.latest()).map(Came::amount);
    }

    /** The split he has now, for the salary he gets, or for this month when it runs. For the page where he changes it. */
    @Transactional(readOnly = true)
    public Plan split() {
        LocalDate today = time.today();
        Optional<Salary> salary = bills.salary();
        Optional<Month> latest = months.latest();
        Optional<Came> came = came(today, salary, latest);
        if (came.isPresent()) return planFor(came.get(), salary, today);
        return salary.map(s -> next(s, today)).orElseGet(() -> planner.plan(today, Math.max(0, freeNow()), 0, today, today.plusMonths(1).minusDays(1)));
    }

    /** The plan when he starts today with an amount he has now. */
    @Transactional(readOnly = true)
    public Plan fromBalance(long amount) {
        LocalDate today = time.today();
        return planner.plan(today, amount, 0, today, untilNext(bills.salary(), today));
    }

    @Transactional(readOnly = true)
    public List<Review> past() {
        LocalDate today = time.today();
        return months.all().stream().filter(m -> !m.runsOn(today)).map(this::review).toList();
    }

    /** The salary he is living from now, or null. */
    @Transactional(readOnly = true)
    public MonthView running() {
        LocalDate today = time.today();
        return months.latest().filter(m -> m.runsOn(today)).map(m -> month(m, today)).orElse(null);
    }

    @Transactional
    public void saveSplit(List<Rule> parts) {
        rules.replace(parts);
    }

    /** Saves the split of one salary, sets the daily amount, and marks the regular salary as arrived. */
    @Transactional
    public void start(Source source, Long txnId, long amount, boolean nextDays) {
        LocalDate today = time.today();
        Optional<Salary> salary = bills.salary();
        Optional<Month> before = months.latest().filter(m -> m.runsOn(today));
        Long entry = null, paidBill = null;
        Plan plan;
        switch (source) {
            case ENTRY -> {
                Came came = came(today, salary, months.latest()).filter(c -> txnId != null && c.txnId() == txnId).orElseThrow(() -> ApiException.bad("CHANGED", "This salary is already split, or it was changed. Look again."));
                plan = planFor(came, salary, today);
                entry = came.txnId();
                if (isThisOne(salary, came.date())) {
                    if (transactions.one(entry).categoryId() == null) transactions.change(entry, new TransactionService.Changes(null, null, null, salary.get().categoryId(), null, null));
                    bills.paid(salary.get().billId(), salary.get().next(), null, entry);
                    paidBill = salary.get().billId();
                }
            }
            case TYPED -> {
                Salary s = salary.orElseThrow(() -> ApiException.bad("NO_SALARY", "Add your salary first. Then I know when the next one comes."));
                bills.paid(s.billId(), s.next(), amount, null);
                paidBill = s.billId();
                entry = bills.lastEntry(s.billId());
                plan = planner.plan(today, amount, 0, today, until(s.after(), today));
            }
            default -> plan = planner.plan(today, amount, 0, today, untilNext(salary, today));
        }
        if (plan.tooMuchPaise() > 0) throw ApiException.bad("TOO_MUCH", "The parts are " + Money.rupees(plan.tooMuchPaise()) + " more than this money. Make a part smaller.");
        Long oldLimit = undiyal.limitSetToday();
        if (before.isPresent()) {
            if (before.get().starts().equals(today)) throw ApiException.bad("STARTED", "You started a plan today. Undo it first, then start again.");
            months.end(before.get().id(), today.minusDays(1));
        }
        months.add(new Month(0, today, plan.until(), null, time.now(), plan.salaryPaise(), plan.gonePaise(), plan.poolPaise(), nextDays, entry, paidBill, oldLimit), plan.lines());
        undiyal.plan(plan.until(), plan.poolPaise(), nextDays);
    }

    /** Everything that starting this month did is taken back. Only on the same day: later there are real days in it. */
    @Transactional
    public void undoStart() {
        LocalDate today = time.today();
        Month m = months.latest().filter(x -> x.starts().equals(today)).orElseThrow(() -> ApiException.bad("NOTHING", "There is nothing to undo."));
        months.parts(m.id()).stream().filter(p -> p.doneOn() != null).forEach(this::untick);
        months.remove(m.id());
        if (m.paidBill() != null) bills.undo(m.paidBill());
        undiyal.takeBackLimit(today, m.oldLimit());
        months.latest().filter(b -> b.endedOn() != null && b.endedOn().equals(today.minusDays(1))).ifPresent(b -> months.end(b.id(), null));
    }

    /** Stops the plan. His daily amount stays as it is today. */
    @Transactional
    public void stop() {
        LocalDate today = time.today();
        Month m = current(today);
        if (m.starts().equals(today)) {
            undoStart();
            return;
        }
        if (m.nextDays()) undiyal.setLimit(undiyal.view().today().limitPaise());
        months.end(m.id(), today.minusDays(1));
    }

    /** Ticks off a part. A goal gets its money, a big cost remembers it. */
    @Transactional
    public void done(long partId) {
        LocalDate today = time.today();
        Part p = months.part(current(today).id(), partId);
        if (!p.line().kind().isHis() || p.doneOn() != null) return;
        Long entry = p.line().kind() == Kind.GOAL ? goals.save(p.line().ref(), p.line().amount()) : null;
        if (p.line().kind() == Kind.COST) goals.setAside(p.line().ref(), p.line().amount());
        months.tick(partId, today, entry);
    }

    @Transactional
    public void notDone(long partId) {
        Part p = months.part(current(time.today()).id(), partId);
        if (p.doneOn() != null) untick(p);
    }

    private void untick(Part p) {
        if (p.goalEntry() != null) goals.removeEntry(p.line().ref(), p.goalEntry());
        if (p.line().kind() == Kind.COST) goals.setAside(p.line().ref(), -p.line().amount());
        months.tick(p.id(), null, null);
    }

    /**
     * Shares what is left again by the days that are left: with the split as he has it now, and with bills that came later.
     * What is ticked off stays. nextDays null: as before.
     */
    @Transactional
    public void planAgain(Boolean nextDays) {
        LocalDate today = time.today();
        Month m = current(today);
        List<Part> parts = months.parts(m.id());
        Plan now = planner.plan(today, m.salary(), 0, today, m.until());
        Map<Key, Line> wanted = now.lines().stream().filter(l -> l.kind().isHis()).collect(Collectors.toMap(Line::key, Function.identity(), (a, b) -> a));
        Set<Key> have = parts.stream().map(p -> p.line().key()).collect(Collectors.toSet());
        for (Part p : parts) {
            if (!p.line().kind().isHis() || p.doneOn() != null) continue;
            Line l = wanted.get(p.line().key());
            if (l == null) months.removePart(p.id());
            else months.setAmount(p.id(), l.amount());
        }
        wanted.values().stream().filter(l -> !have.contains(l.key())).forEach(l -> months.addPart(m.id(), l));
        fresh(parts, m.until()).forEach(l -> months.addPart(m.id(), l));
        long pool = m.salary() - m.gone() - months.parts(m.id()).stream().mapToLong(p -> p.line().amount()).sum(), left = pool - undiyal.used(m.starts(), today.minusDays(1)).total();
        if (pool < 0 || left < 0) throw ApiException.bad("TOO_MUCH", "The parts are " + Money.rupees(-Math.min(pool, left)) + " more than what is left. Make a part smaller.");
        boolean stays = nextDays == null ? m.nextDays() : nextDays;
        months.setPool(m.id(), pool, stays);
        undiyal.plan(m.until(), left, stays);
    }

    private Month current(LocalDate today) {
        return months.latest().filter(m -> m.runsOn(today)).orElseThrow(() -> ApiException.bad("NO_PLAN", "This plan has ended. Look at Pay day again."));
    }

    private MonthView month(Month m, LocalDate today) {
        List<Part> parts = months.parts(m.id());
        Set<Key> open = planner.stillDue(m.until()).stream().map(Line::key).collect(Collectors.toSet());
        var used = undiyal.used(m.starts(), today.minusDays(1));
        var now = undiyal.view().today();
        int daysLeft = SalarySplit.days(today, m.until());
        long left = Math.max(0, m.pool() - used.total());
        return new MonthView(m.id(), m.starts(), m.until(), SalarySplit.days(m.starts(), today), SalarySplit.days(m.starts(), m.until()), daysLeft, m.salary(), m.gone(),
                parts.stream().map(p -> view(p.id(), p.line(), p.line().kind().isHis() ? p.doneOn() != null : !open.contains(p.line().key()))).toList(),
                m.pool(), used.spent(), used.intoPot(), left, SalarySplit.daily(left, 0, today, m.until()).aDay(), now.limitPaise(), now.spentPaise(), m.nextDays(), daysLeft <= LAST_DAYS,
                fresh(parts, m.until()).stream().map(l -> view(0, l, false)).toList());
    }

    private static PartView view(long id, Line l, boolean done) {
        return new PartView(id, l.kind(), l.ref(), l.name(), l.icon(), l.due(), l.amount(), done);
    }

    /** Due before the next salary, but not in the plan. Card bills grow with his daily spending, which has its own money, so they are not new. */
    private List<Line> fresh(List<Part> parts, LocalDate until) {
        Set<Key> have = parts.stream().map(p -> p.line().key()).collect(Collectors.toSet());
        return planner.stillDue(until).stream().filter(l -> l.kind() != Kind.CARD && !have.contains(l.key())).toList();
    }

    private Review review(Month m) {
        List<Part> parts = months.parts(m.id());
        var used = undiyal.used(m.starts(), m.last());
        long saved = 0, notDone = 0;
        for (Part p : parts) {
            if (p.line().kind() == Kind.SIP || p.line().kind().isHis() && p.doneOn() != null) saved += p.line().amount();
            else if (p.line().kind().isHis()) notDone += p.line().amount();
        }
        boolean whole = m.endedOn() == null;
        return new Review(m.id(), m.starts(), m.last(), m.salary(), m.pool(), used.spent(), used.intoPot(), whole ? Math.max(0, m.pool() - used.total()) : 0, saved, notDone);
    }

    private Optional<Came> came(LocalDate today, Optional<Salary> salary, Optional<Month> latest) {
        LocalDate since = today.minusDays(STILL_NEWS);
        Instant after = latest.map(Month::startedAt).orElse(Instant.EPOCH);
        return months.came(since, after, latest.map(Month::txnId).orElse(null), salary.map(Salary::amountPaise).orElse(null), salary.map(Salary::next).orElse(null));
    }

    private Plan planFor(Came came, Optional<Salary> salary, LocalDate today) {
        LocalDate next = isThisOne(salary, came.date()) ? salary.get().after() : salary.map(Salary::next).filter(d -> d.isAfter(today)).orElse(came.date().plusMonths(1));
        return planner.plan(today, came.amount(), ledger.goneAfter(came.at(), today), today, until(next, today));
    }

    /** The plan for a salary that is still to come. A late one is planned from today. */
    private Plan next(Salary s, LocalDate today) {
        LocalDate from = s.next().isAfter(today) ? s.next() : today;
        return planner.plan(today, s.amountPaise(), 0, from, until(s.after(), from));
    }

    private static boolean isThisOne(Optional<Salary> salary, LocalDate came) {
        return salary.filter(s -> Math.abs(ChronoUnit.DAYS.between(s.next(), came)) <= Math.min(SAME_SALARY, ChronoUnit.DAYS.between(s.next(), s.after()) / 2)).isPresent();
    }

    private static LocalDate untilNext(Optional<Salary> salary, LocalDate today) {
        return until(salary.map(Salary::next).filter(d -> d.isAfter(today)).orElse(today.plusMonths(1)), today);
    }

    /** The day before the next salary, and never before the first day. */
    private static LocalDate until(LocalDate next, LocalDate from) {
        return next.isAfter(from) ? next.minusDays(1) : from;
    }

    /** In his banks, wallets and cash, without the pot and without what he counts as saved for a goal. */
    private long freeNow() {
        long have = accounts.list().stream().filter(a -> a.active() && a.type() != Account.Type.CARD && a.type() != Account.Type.INVESTMENT).mapToLong(AccountService.AccountView::balancePaise).sum();
        return have - undiyal.view().totalPaise() - goals.goals().stream().mapToLong(GoalService.GoalView::savedPaise).sum() - goals.year().costs().stream().filter(c -> !c.done()).mapToLong(GoalService.CostView::setAsidePaise).sum();
    }

    @Override
    @Transactional(readOnly = true)
    public OptionalLong stillToPutAside() {
        LocalDate today = time.today();
        return months.latest().filter(m -> m.runsOn(today)).map(m -> OptionalLong.of(months.parts(m.id()).stream().filter(p -> p.line().kind().isHis() && p.doneOn() == null).mapToLong(p -> p.line().amount()).sum()))
                .orElse(OptionalLong.empty());
    }

    @Override
    @Transactional(readOnly = true)
    public List<Draft> drafts(LocalDate today) {
        List<Draft> out = new ArrayList<>();
        Optional<Month> latest = months.latest();
        came(today, bills.salary(), latest).ifPresent(c -> out.add(new Draft("payday:came:" + c.txnId(), "Your salary came", Money.rupees(c.amount()) + ". Tap to split it.", "/payday")));
        if (latest.isEmpty()) return out;
        Month m = latest.get();
        if (!m.runsOn(today)) {
            if (m.endedOn() == null && !today.isAfter(m.until().plusDays(3))) out.add(new Draft("payday:end:" + m.id(), "Your month has ended", "See how it went, and what you saved.", "/payday/past"));
            return out;
        }
        MonthView v = month(m, today);
        List<PartView> open = v.parts().stream().filter(p -> p.kind().isHis() && !p.done()).toList();
        if (v.day() == 2 && !open.isEmpty()) {
            out.add(new Draft("payday:move:" + m.id(), "Put " + Money.rupees(open.stream().mapToLong(PartView::amountPaise).sum()) + " aside today",
                    open.stream().map(PartView::name).collect(Collectors.joining(", ")) + ". Before it gets spent.", "/payday"));
        }
        if (v.daysLeft() == LAST_DAYS && v.days() > LAST_DAYS) {
            out.add(new Draft("payday:last:" + m.id(), LAST_DAYS + " days to your next salary", Money.rupees(v.safePaise()) + " a day keeps you safe until then.", "/payday"));
        }
        return out;
    }
}
