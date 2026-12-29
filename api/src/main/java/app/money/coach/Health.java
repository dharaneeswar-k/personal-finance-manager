package app.money.coach;

import static app.money.coach.Talk.about;
import static app.money.coach.Talk.rupees;

import app.money.card.CardService;
import app.money.coach.Talk.Go;
import app.money.coach.Talk.Line;
import app.money.plan.GoalService;
import app.money.report.NetWorth;
import app.money.undiyal.UndiyalService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Some simple checks. Every one shows its sum, and nothing is mixed into one secret score. */
@Component
class Health {
    private static final int MONTHS = 3, SAVE = 20, EMI = 40, CARD = 30, IN_LIMIT = 80, DAYS = 30, FEW_DAYS = 7;

    /** UNKNOWN: something is missing, and next says where he can add it. */
    enum State { GOOD, LOOK, UNKNOWN }

    record Check(String id, String name, State state, String value, String goal, List<Line> sum, Go next) {}
    /** known: the checks that could be counted. */
    record View(int good, int known, List<Check> checks) {}

    private final CardService cards;
    private final UndiyalService undiyal;
    private final GoalService goals;
    private final NetWorth worth;
    private final Facts facts;

    Health(CardService cards, UndiyalService undiyal, GoalService goals, NetWorth worth, Facts facts) {
        this.cards = cards;
        this.undiyal = undiyal;
        this.goals = goals;
        this.worth = worth;
        this.facts = facts;
    }

    View view(Look look) {
        List<Check> all = new ArrayList<>(List.of(badDays(look.reach()), saved(look.months()), emis(look), limit(look.story().today())));
        card(all);
        goals(all, look);
        all.add(growing(look.story()));
        int good = (int) all.stream().filter(c -> c.state() == State.GOOD).count(), known = (int) all.stream().filter(c -> c.state() != State.UNKNOWN).count();
        return new View(good, known, all);
    }

    private static Check badDays(Facts.Reach r) {
        String name = "Money for bad days", goal = MONTHS + " months or more";
        if (r.tenths() == null) return new Check("BAD_DAYS", name, State.UNKNOWN, "Not known yet", goal, List.of(Line.of("Missing", "Your daily limit, or 4 weeks of entries")), new Go("Set a daily limit", "/undiyal"));
        List<Line> sum = new ArrayList<>(List.of(Line.of("In your accounts", r.accounts())));
        if (r.deposits() > 0) sum.add(Line.of("Fixed deposits", r.deposits()));
        if (r.cards() > 0) sum.add(Line.of("Owed on cards", -r.cards()));
        if (r.bills() > 0) sum.add(Line.of("Bills in a month", r.bills()));
        if (r.emis() > 0) sum.add(Line.of("EMIs in a month", r.emis()));
        sum.add(Line.near("Usual spending in a month", r.spending()));
        sum.add(Line.of("It lasts", "%s ÷ %s = %s months".formatted(about(Math.max(0, r.total())), about(r.needs()), Talk.tenths(r.tenths()))));
        boolean good = r.tenths() >= MONTHS * 10L;
        return new Check("BAD_DAYS", name, good ? State.GOOD : State.LOOK, Talk.tenths(r.tenths()) + " months", goal, sum,
                good ? new Go("What if my salary stops?", "/coach/what-if?salary=0") : new Go("Start an emergency fund", "/plan/goals/new?emergency=" + r.needs() * MONTHS));
    }

    private static Check saved(List<Facts.Month> months) {
        String name = "What you save", goal = SAVE + "% of your money or more";
        if (months.isEmpty()) return new Check("SAVED", name, State.UNKNOWN, "Not known yet", goal, List.of(Line.of("Missing", "One whole month of entries, with your salary")), new Go("Add your salary", "/plan/bills/new?salary"));
        long in = months.stream().mapToLong(Facts.Month::in).sum(), left = months.stream().mapToLong(Facts.Month::saved).sum(), percent = Math.floorDiv(left * 100, in);
        String of = months.size() == 1 ? "last month" : "in " + months.size() + " months";
        return new Check("SAVED", name, percent >= SAVE ? State.GOOD : State.LOOK, percent + "%", goal,
                List.of(Line.of("Came in, " + of, in), Line.of("Spent", in - left), Line.of("Left over", left), Line.of("Part of it", "%s ÷ %s = %d%%".formatted(about(left), about(in), percent))),
                new Go("Where can I save?", "/coach/save"));
    }

    private Check emis(Look look) {
        Long in = facts.income(look.months());
        long emis = look.reach().emis();
        String name = "Your EMIs", goal = "less than " + EMI + "% of your salary";
        if (emis == 0) return new Check("EMI", name, State.GOOD, "None", goal, List.of(Line.of("EMIs in a month", 0)), new Go("Can I take an EMI?", "/plan/loans/check"));
        if (in == null) return new Check("EMI", name, State.UNKNOWN, "Not known yet", goal, List.of(Line.of("EMIs in a month", emis), Line.of("Missing", "Your salary")), new Go("Add your salary", "/plan/bills/new?salary"));
        long percent = Math.ceilDiv(emis * 100, in);
        return new Check("EMI", name, percent <= EMI ? State.GOOD : State.LOOK, percent + "%", goal, List.of(Line.of("EMIs in a month", emis), Line.of("Comes in a month", in)), new Go("Which loan first?", "/plan/loans/order"));
    }

    private void card(List<Check> all) {
        var his = cards.list().stream().filter(c -> c.details() != null).toList();
        if (his.isEmpty()) return;
        long limit = his.stream().mapToLong(c -> c.details().limitPaise()).sum(), used = his.stream().mapToLong(c -> Math.max(0, c.owedPaise())).sum();
        if (limit <= 0) return;
        long percent = Math.ceilDiv(used * 100, limit);
        all.add(new Check("CARD", "Card limit used", percent <= CARD ? State.GOOD : State.LOOK, percent + "%", "less than " + CARD + "%", List.of(Line.of("Used", used), Line.of("Limit", limit)), new Go("See your cards", "/plan/cards")));
    }

    private Check limit(LocalDate today) {
        String name = "Days in your limit", goal = "8 of 10 days or more";
        var view = undiyal.view();
        var days = view.days().stream().filter(d -> !d.date().isBefore(today.minusDays(DAYS)) && d.limitPaise() > 0).toList();
        if (days.size() < FEW_DAYS) {
            boolean set = view.today().limitPaise() > 0;
            return new Check("LIMIT", name, State.UNKNOWN, "Not known yet", goal, List.of(Line.of("Missing", set ? Talk.days(FEW_DAYS - days.size()) + " more with your limit" : "Your daily limit")), new Go(set ? "See the days" : "Set a daily limit", "/undiyal"));
        }
        long in = days.stream().filter(d -> d.spentPaise() <= d.limitPaise()).count(), over = days.stream().mapToLong(d -> Math.max(0, d.spentPaise() - d.limitPaise())).sum();
        return new Check("LIMIT", name, in * 100 >= (long) days.size() * IN_LIMIT ? State.GOOD : State.LOOK, in + " of " + days.size(), goal,
                List.of(Line.of("Days in the limit", Long.toString(in)), Line.of("Days over it", Long.toString(days.size() - in)), Line.of("Over it, all together", over)), new Go("See the days", "/undiyal"));
    }

    private void goals(List<Check> all, Look look) {
        var open = goals.goals().stream().filter(g -> g.savedPaise() < g.targetPaise()).toList();
        if (open.isEmpty()) return;
        long need = open.stream().mapToLong(GoalService.GoalView::perMonthPaise).sum();
        Long can = Facts.saved(look.months());
        String name = "Your goals", goal = "enough left over for them";
        if (can == null) all.add(new Check("GOALS", name, State.UNKNOWN, "Not known yet", goal, List.of(Line.near("They need in a month", need), Line.of("Missing", "One whole month of entries, with your salary")), new Go("See your goals", "/plan/goals")));
        else all.add(new Check("GOALS", name, can >= need ? State.GOOD : State.LOOK, can >= need ? "On time" : rupees(need - Math.max(0, can)) + " short", goal,
                List.of(Line.near("They need in a month", need), Line.near("You have left over in a month", can)), new Go("See your goals", "/coach/goals")));
    }

    private Check growing(Story s) {
        String name = "What you are worth", goal = "more than before";
        var line = worth.view().line();
        LocalDate from = s.today().minusDays(DAYS);
        var then = line.stream().filter(p -> !p.date().isAfter(from)).reduce((a, b) -> b).orElse(null);
        if (then == null) return new Check("WORTH", name, State.UNKNOWN, "Not known yet", goal, List.of(Line.of("Missing", DAYS + " days of entries")), new Go("See your net worth", "/worth"));
        long now = line.getLast().amountPaise(), change = now - then.amountPaise();
        return new Check("WORTH", name, change > 0 ? State.GOOD : State.LOOK, (change > 0 ? "+" : "") + about(change), goal,
                List.of(Line.of("On " + Talk.day(then.date(), s.today()), then.amountPaise()), Line.of("Today", now)), new Go("See your net worth", "/worth"));
    }
}
