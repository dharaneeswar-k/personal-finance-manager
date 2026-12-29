package app.money.payday;

import app.money.dues.DueService;
import app.money.payday.Line.Kind;
import app.money.payday.SplitRules.Rule;
import app.money.plan.GoalService;
import app.money.plan.UsualSpending;
import app.money.rules.SalarySplit;
import app.money.undiyal.UndiyalService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Splits a salary: first what must be paid before the next one, then his own parts, and the rest is for daily spending. */
@Component
class SplitPlanner {
    private final DueService dues;
    private final GoalService goals;
    private final SplitRules rules;
    private final UsualSpending usual;
    private final UndiyalService undiyal;

    SplitPlanner(DueService dues, GoalService goals, SplitRules rules, UsualSpending usual, UndiyalService undiyal) {
        this.dues = dues;
        this.goals = goals;
        this.rules = rules;
        this.usual = usual;
        this.undiyal = undiyal;
    }

    /**
     * A part he decides. rule is null when the app works the amount out: that is autoPaise. neededPaise: what the goal or cost still needs.
     * savedPaise and targetPaise: how far it is, without this salary. fitPaise: an amount that leaves his usual daily money.
     */
    record Part(Kind kind, Long ref, String name, String icon, long amountPaise, Rule rule, Long autoPaise, Long neededPaise, Long savedPaise, Long targetPaise, LocalDate by, long fitPaise) {}

    /** gonePaise: already paid from this salary. usualADayPaise: what he usually spends in a day, null when nobody knows yet. */
    record Plan(long salaryPaise, long gonePaise, LocalDate from, LocalDate until, List<Line> must, long mustPaise, List<Line> sips, long sipsPaise, List<Part> parts, long partsPaise,
                int days, long poolPaise, long aDayPaise, long extraPaise, long tooMuchPaise, Long usualADayPaise) {
        List<Line> lines() {
            List<Line> out = new ArrayList<>(must);
            out.addAll(sips);
            parts.stream().filter(p -> p.amountPaise() > 0).map(p -> new Line(p.kind(), p.ref() == null ? p.rule().id() : p.ref(), p.name(), p.icon(), null, p.amountPaise())).forEach(out::add);
            return out;
        }
    }

    /** from: the first day this money is for. What is due before it is paid from older money. */
    Plan plan(LocalDate today, long salary, long gone, LocalDate from, LocalDate until) {
        List<Line> must = new ArrayList<>(), sips = new ArrayList<>();
        for (var d : dues.until(until)) {
            if (from.isAfter(today) && d.date().isBefore(from)) continue;
            Line l = new Line(Kind.valueOf(d.kind().name()), d.id(), d.name(), d.icon(), d.date(), d.amountPaise());
            (l.kind().mustPay() ? must : sips).add(l);
        }
        long mustPaise = sum(must), sipsPaise = sum(sips), room = salary - gone - mustPaise - sipsPaise;
        int days = SalarySplit.days(from, until);
        var spending = usual.of(today, undiyal.view().today().limitPaise());
        Long usualADay = spending == null ? null : spending.spending().in(1);
        List<Part> parts = parts(salary);
        List<Long> fit = SalarySplit.fit(parts.stream().map(Part::amountPaise).toList(), room - (usualADay == null ? Math.max(0, room) / 2 : Math.min(usualADay * days, Math.max(0, room))));
        List<Part> out = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) out.add(withFit(parts.get(i), fit.get(i)));
        long partsPaise = parts.stream().mapToLong(Part::amountPaise).sum();
        var daily = SalarySplit.daily(salary, gone + mustPaise + sipsPaise + partsPaise, from, until);
        return new Plan(salary, gone, from, until, must, mustPaise, sips, sipsPaise, out, partsPaise, days, daily.pool(), daily.aDay(), daily.extra(), daily.tooMuch(), usualADay);
    }

    /** Emergency money first, then goals, big costs, and what he added himself. */
    private List<Part> parts(long salary) {
        List<Rule> all = rules.all();
        List<Part> out = new ArrayList<>();
        for (var g : goals.goals()) {
            long needed = g.targetPaise() - g.savedPaise();
            if (needed <= 0) continue;
            Rule rule = find(all, Kind.GOAL, g.id());
            out.add(new Part(Kind.GOAL, g.id(), g.name(), g.emergency() ? "fixed-deposit" : "gift", Math.min(needed, rule == null ? g.perMonthPaise() : rule.of(salary)), rule, Math.min(needed, g.perMonthPaise()), needed, g.savedPaise(), g.targetPaise(), g.targetDate(), 0));
        }
        for (var c : goals.year().costs()) {
            long needed = c.amountPaise() - c.setAsidePaise();
            if (c.done() || needed <= 0) continue;
            Rule rule = find(all, Kind.COST, c.id());
            out.add(new Part(Kind.COST, c.id(), c.name(), "trip", Math.min(needed, rule == null ? c.perMonthPaise() : rule.of(salary)), rule, Math.min(needed, c.perMonthPaise()), needed, c.setAsidePaise(), c.amountPaise(), c.dueOn(), 0));
        }
        for (Rule r : all) if (r.ref() == null) out.add(new Part(r.kind(), null, r.name(), r.kind() == Kind.INVEST ? "stocks" : "bank", r.of(salary), r, null, null, null, null, null, 0));
        return out;
    }

    private static Rule find(List<Rule> all, Kind kind, long ref) {
        return all.stream().filter(r -> r.kind() == kind && r.ref() != null && r.ref() == ref).findFirst().orElse(null);
    }

    private static Part withFit(Part p, long fit) {
        return new Part(p.kind(), p.ref(), p.name(), p.icon(), p.amountPaise(), p.rule(), p.autoPaise(), p.neededPaise(), p.savedPaise(), p.targetPaise(), p.by(), fit);
    }

    static long sum(List<Line> lines) {
        return lines.stream().mapToLong(Line::amount).sum();
    }

    /** What is really due up to a day, to see what of a plan is paid by now, and what is new. */
    List<Line> stillDue(LocalDate until) {
        return dues.until(until).stream().map(d -> new Line(Kind.valueOf(d.kind().name()), d.id(), d.name(), d.icon(), d.date(), d.amountPaise())).toList();
    }
}
