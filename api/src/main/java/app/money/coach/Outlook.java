package app.money.coach;

import app.money.account.Account;
import app.money.account.AccountService;
import app.money.auth.AppUsers;
import app.money.dues.DueService;
import app.money.plan.BillService;
import app.money.plan.GoalService;
import app.money.plan.UsualSpending;
import app.money.rules.MonthPeriod;
import app.money.rules.coach.Replay;
import app.money.rules.coach.Replay.Band;
import app.money.rules.coach.Replay.Flow;
import app.money.undiyal.UndiyalService;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.springframework.stereotype.Component;

/** His money until the next salary: what is sure, what he usually spends, and how safe each bill is. */
@Component
class Outlook {
    private static final int SHORT = 5;

    /** DAYS: his own days, played again. LIMIT: too few weeks yet, so his daily limit on every day. NOTHING: not even that. */
    enum From { DAYS, LIMIT, NOTHING }

    record Point(LocalDate date, long lowPaise, long middlePaise, long highPaise) {}
    /** chance: in how many of 100 runs there is enough. Null without his own days. */
    record Sure(String kind, long id, String name, String icon, long amountPaise, LocalDate date, Integer chance) {}

    /**
     * endPaise: on the last day. safe: in how many of 100 runs he never has less than nothing. emptyOn: the usual day it is gone, in the other runs.
     * aDayPaise: this much on every day keeps him above zero. limitEndPaise: what is left if he keeps to his daily limit.
     * right of checks: how often the real spending was inside the range, when it guesses his past weeks.
     */
    record Month(From from, LocalDate until, int days, boolean toSalary, long havePaise, long undiyalPaise, List<Sure> comes, List<Sure> goes, Point spends, Point ends, Integer safe, LocalDate emptyOn,
                 long aDayPaise, long limitPaise, Long limitEndPaise, long usualADayPaise, List<Point> line, int weeks, int weeksNeeded, int right, int checks, int offPercent) {}

    private final AccountService accounts;
    private final DueService dues;
    private final BillService bills;
    private final GoalService goals;
    private final UndiyalService undiyal;
    private final UsualSpending usual;
    private final AppUsers users;

    Outlook(AccountService accounts, DueService dues, BillService bills, GoalService goals, UndiyalService undiyal, UsualSpending usual, AppUsers users) {
        this.accounts = accounts;
        this.dues = dues;
        this.bills = bills;
        this.goals = goals;
        this.undiyal = undiyal;
        this.usual = usual;
        this.users = users;
    }

    long have() {
        return accounts.list().stream().filter(a -> a.active() && a.type() != Account.Type.CARD && a.type() != Account.Type.INVESTMENT).mapToLong(AccountService.AccountView::balancePaise).sum();
    }

    /** Money that comes, after today. */
    List<Sure> comes(LocalDate until) {
        return bills.toComeUntil(until).stream().map(b -> new Sure("INCOME", b.id(), b.name(), b.icon(), b.amountPaise(), b.due(), null)).toList();
    }

    /** What has to be paid, and the big costs he planned. Late ones first. */
    List<Sure> goes(LocalDate until) {
        List<Sure> out = new ArrayList<Sure>(dues.until(until).stream().map(d -> new Sure(d.kind().name(), d.id(), d.name(), d.icon(), d.amountPaise(), d.date(), null)).toList());
        goals.year().costs().stream().filter(c -> !c.done() && !c.dueOn().isAfter(until)).forEach(c -> out.add(new Sure("COST", c.id(), c.name(), "trip", c.amountPaise(), c.dueOn(), null)));
        out.sort(java.util.Comparator.comparing(Sure::date));
        return out;
    }

    static List<Flow> flows(LocalDate today, List<Sure> comes, List<Sure> goes) {
        List<Flow> out = new ArrayList<>();
        goes.forEach(g -> out.add(new Flow(day(today, g.date()), -g.amountPaise())));
        comes.forEach(c -> out.add(new Flow(day(today, c.date()), c.amountPaise())));
        return out;
    }

    static int day(LocalDate today, LocalDate date) {
        return (int) Math.max(0, ChronoUnit.DAYS.between(today, date));
    }

    /** The last day before his next salary. When that is only some days away, the one after it. Without a salary, the end of his month. */
    private LocalDate until(Story s) {
        if (s.nextSalary() == null) {
            LocalDate end = MonthPeriod.containing(s.today(), users.theUser().getMonthStartDay()).to();
            return ChronoUnit.DAYS.between(s.today(), end) >= SHORT ? end : MonthPeriod.containing(end.plusDays(1), users.theUser().getMonthStartDay()).to();
        }
        if (ChronoUnit.DAYS.between(s.today(), s.nextSalary()) > SHORT) return s.nextSalary().minusDays(1);
        return bills.salary().orElseThrow().after().minusDays(1);
    }

    Month month(Story s) {
        LocalDate today = s.today(), until = until(s);
        int days = day(today, until) + 1;
        List<Sure> comes = comes(until), goes = goes(until);
        List<Flow> flows = flows(today, comes, goes);
        var pot = undiyal.view();
        long have = have(), limit = pot.today().limitPaise(), spentToday = s.spentToday(), sure = have + flows.stream().mapToLong(Flow::amount).sum();
        long aDay = Replay.safeADay(have, spentToday, flows, days);
        var usually = usual.of(today, 0);
        Long limitEnd = limit == 0 ? null : sure - Math.max(0, limit - pot.today().spentPaise()) - limit * (days - 1);
        long usualADay = usually == null ? 0 : usually.spending().in(1);
        if (!s.ready()) {
            List<Point> line = limit == 0 ? List.of() : IntStream.range(0, days).mapToObj(d -> {
                long now = have + flows.stream().filter(f -> f.day() <= d).mapToLong(Flow::amount).sum() - Math.max(0, limit - pot.today().spentPaise()) - limit * d;
                return new Point(today.plusDays(d), now, now, now);
            }).toList();
            LocalDate empty = line.stream().filter(p -> p.middlePaise() < 0).map(Point::date).findFirst().orElse(null);
            Point spends = limit == 0 ? null : point(until, Math.max(0, limit - pot.today().spentPaise()) + limit * (days - 1));
            return new Month(limit == 0 ? From.NOTHING : From.LIMIT, until, days, s.nextSalary() != null, have, pot.totalPaise(), comes, goes, spends, line.isEmpty() ? null : line.getLast(), null, empty,
                    aDay, limit, limitEnd, usualADay, line, s.weeks(), Replay.LEAST_WEEKS, 0, 0, 0);
        }
        var road = Replay.road(s.past(), s.fit(), have, spentToday, flows, days, s.sinceSalary(), s.seed());
        Band ends = road.days().getLast();
        // What he spends is all that is missing at the end. So the lines he sees always add up.
        Band spends = new Band(sure - ends.high(), sure - ends.middle(), sure - ends.low());
        List<Sure> safe = IntStream.range(0, goes.size()).mapToObj(i -> {
            Sure g = goes.get(i);
            return new Sure(g.kind(), g.id(), g.name(), g.icon(), g.amountPaise(), g.date(), road.covered()[i]);
        }).toList();
        List<Point> line = IntStream.range(0, days).mapToObj(d -> point(today.plusDays(d), road.days().get(d))).toList();
        return new Month(From.DAYS, until, days, s.nextSalary() != null, have, pot.totalPaise(), comes, safe, point(until, spends), line.getLast(), road.safe(), road.emptyDay() == null ? null : today.plusDays(road.emptyDay()),
                aDay, limit, limitEnd, usualADay, line, s.weeks(), Replay.LEAST_WEEKS, s.fit().right(), s.fit().checks().size(), s.fit().offPercent());
    }

    static Point point(LocalDate date, Band b) {
        return new Point(date, b.low(), b.middle(), b.high());
    }

    private static Point point(LocalDate date, long amount) {
        return new Point(date, amount, amount, amount);
    }
}
