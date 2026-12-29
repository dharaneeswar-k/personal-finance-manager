package app.money.coach;

import app.money.rules.coach.Paid;
import app.money.rules.coach.Why;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Component;

/** Why he spent more or less than before: more often, or dearer each time. */
@Component
class Reasons {
    private static final int LEAST = 7, MOST = 30, SHOWN = 6, SHOPS = 3;

    record Shop(String name, long beforePaise, long nowPaise, int timesBefore, int timesNow) {}
    /** oftenPaise: because he paid more often. pricePaise: because one payment was larger. Together they are the whole change. */
    record Change(Long categoryId, String name, String icon, long beforePaise, long nowPaise, int timesBefore, int timesNow, long oftenPaise, long pricePaise, List<Shop> shops) {}
    /** days: 0 when there are not enough days yet to compare. Bills are left out: they are in Plan. */
    record View(int days, LocalDate from, LocalDate to, long beforePaise, long nowPaise, List<Change> changes) {}

    /** The last 30 days against the 30 before, or fewer when his entries are not that old. Today is not over, so it is left out. */
    View view(Story s) {
        int days = (int) Math.min(MOST, ChronoUnit.DAYS.between(s.first(), s.today()) / 2);
        if (days < LEAST) return new View(0, s.today(), s.today(), 0, 0, List.of());
        days = days >= MOST ? MOST : days / 7 * 7; // whole weeks, so both have the same weekdays
        LocalDate to = s.today().minusDays(1), from = to.minusDays(days - 1L);
        return between(s, from, to, days, days);
    }

    /** back: how many days earlier the other time began. */
    View between(Story s, LocalDate from, LocalDate to, int back, int days) {
        List<Paid> now = s.spent(from, to), before = s.spent(from.minusDays(back), from.minusDays(back).plusDays(days - 1L));
        List<Change> changes = Why.explain(before, now, p -> p.category() == null ? 0L : p.category()).stream().filter(c -> c.total() != 0).limit(SHOWN).map(c -> new Change(c.key(), s.category(c.key()), s.icon(c.key()),
                c.before(), c.now(), c.timesBefore(), c.timesNow(), c.often(), c.price(), shops(before, now, c.key(), c.total() > 0))).toList();
        return new View(days, from, to, Story.sum(before), Story.sum(now), changes);
    }

    private static List<Shop> shops(List<Paid> before, List<Paid> now, Long category, boolean more) {
        return Why.explain(in(before, category), in(now, category), Paid::shop).stream().filter(c -> more ? c.total() > 0 : c.total() < 0).limit(SHOPS)
                .map(c -> new Shop(c.key(), c.before(), c.now(), c.timesBefore(), c.timesNow())).toList();
    }

    private static List<Paid> in(List<Paid> paid, Long category) {
        return paid.stream().filter(p -> p.shop() != null && (p.category() == null ? 0L : p.category()) == category).toList();
    }
}
