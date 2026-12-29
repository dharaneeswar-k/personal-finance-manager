package app.money.coach;

import app.money.coach.Reasons.Change;
import app.money.rules.coach.Paid;
import app.money.undiyal.UndiyalService;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/** One week from Monday to Sunday, next to the week before. */
@Component
class Weeks {
    record Day(LocalDate date, long spentPaise, Boolean inLimit) {}
    record Biggest(long id, String name, String icon, long amountPaise, LocalDate date) {}
    /** billsPaise: bills and EMIs of that week, not in spentPaise. beforePaise: the week before, null when he had no entries then. savedPaise: what came in less all that went out. */
    record View(LocalDate from, LocalDate to, boolean over, long spentPaise, Long beforePaise, long billsPaise, long inPaise, List<Day> days, int inLimit, int withLimit, List<Biggest> biggest, List<Change> changes) {}

    private final UndiyalService undiyal;
    private final Facts facts;
    private final Reasons reasons;

    Weeks(UndiyalService undiyal, Facts facts, Reasons reasons) {
        this.undiyal = undiyal;
        this.facts = facts;
        this.reasons = reasons;
    }

    static LocalDate monday(LocalDate day) {
        return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    /** ago: 0 is this week, 1 the last one. A week that is not over is next to the same days of the week before. */
    View view(Story s, int ago) {
        LocalDate from = monday(s.today()).minusWeeks(ago), end = from.plusDays(6), to = end.isAfter(s.today()) ? s.today() : end;
        var limits = undiyal.view().days().stream().collect(java.util.stream.Collectors.toMap(UndiyalService.DayView::date, d -> d));
        List<Paid> all = s.all(from, to), his = all.stream().filter(p -> !p.bill()).toList();
        List<Day> days = from.datesUntil(to.plusDays(1)).map(d -> {
            var l = limits.get(d);
            return new Day(d, Story.sum(his.stream().filter(p -> p.date().equals(d)).toList()), l == null || l.limitPaise() == 0 ? null : l.spentPaise() <= l.limitPaise());
        }).toList();
        int n = days.size();
        boolean before = !s.first().isAfter(from.minusDays(7));
        var compared = before ? reasons.between(s, from, to, 7, n) : null;
        return new View(from, end, end.isBefore(s.today()), Story.sum(his), compared == null ? null : compared.beforePaise(), Story.sum(all) - Story.sum(his), facts.between(from, to).in(), days,
                (int) days.stream().filter(d -> Boolean.TRUE.equals(d.inLimit())).count(), (int) days.stream().filter(d -> d.inLimit() != null).count(),
                his.stream().sorted(Comparator.comparing(Paid::amount).reversed()).limit(3).map(p -> new Biggest(p.id(), p.shop() == null ? s.category(p.category()) : p.shop(), s.icon(p.category()), p.amount(), p.date())).toList(),
                compared == null ? List.of() : compared.changes().stream().limit(3).toList());
    }
}
