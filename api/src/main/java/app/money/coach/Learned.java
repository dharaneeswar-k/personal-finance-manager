package app.money.coach;

import static app.money.coach.Talk.about;

import app.money.coach.Talk.Go;
import app.money.coach.Talk.Line;
import app.money.rules.coach.Habits;
import app.money.rules.coach.Paid;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** What the coach found in his entries. Only what is more than luck, and always with the numbers. */
@Component
class Learned {
    private static final int WEEKS = 12, FAVOURITE = 5;

    record Habit(String id, String icon, String title, String text, List<Line> sum, Go next) {}
    /** What it cannot say yet, and how many weeks of entries that needs. */
    record Later(String text, int weeks) {}
    record Repeat(String shop, String icon, String every, long amountPaise, Long beforePaise, java.time.LocalDate next, boolean known) {}
    /** weeks: how many weeks of entries this comes from. */
    record View(int weeks, List<Habit> habits, List<Repeat> repeats, long repeatsPerMonthPaise, List<Later> later) {}

    View view(Look look) {
        Story s = look.story();
        int weeks = Math.min(WEEKS, s.weeks()), days = weeks * 7;
        long[] spent = java.util.Arrays.copyOf(s.past().spent(), days);
        int[] since = s.past().sinceSalary() == null ? null : java.util.Arrays.copyOf(s.past().sinceSalary(), days);
        List<Paid> paid = s.spent(s.today().minusDays(days), s.today().minusDays(1)).stream().filter(p -> !s.once().contains(p)).toList();
        List<Habit> habits = new ArrayList<>();
        Habits.weekday(s.today(), spent).ifPresent(w -> {
            String day = w.day().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
            habits.add(new Habit("WEEKDAY", "calendar", "You spend the most on " + day + "s", about(w.amount()) + " on a " + day + ", " + about(w.others()) + " on other days.",
                    List.of(Line.near("A " + day, w.amount()), Line.near("Other days", w.others()), Line.of("Weeks counted", Integer.toString(weeks))), null));
        });
        Habits.afterSalary(spent, since).ifPresent(a -> habits.add(new Habit("AFTER_SALARY", "income", "You spend more after your salary", about(a.amount()) + " a day in the first week, " + about(a.others()) + " a day later.",
                List.of(Line.near("First 7 days", a.amount()), Line.near("Other days", a.others()), Line.of("Weeks counted", Integer.toString(weeks))), new Go("Split it on pay day", "/payday"))));
        if (weeks >= 2) Habits.small(paid, days).ifPresent(m -> habits.add(new Habit("SMALL", "cash", "Small payments add up", m.count() + " payments of ₹100 or less: about " + about(m.perMonth()) + " a month.",
                List.of(Line.of(m.count() + " payments", m.total()), Line.near("In 30 days", m.perMonth())), null)));
        if (weeks >= 2) Habits.night(paid).ifPresent(n -> habits.add(new Habit("NIGHT", "night", "You spend at night", n.percent() + "% of your daily spending is after 10 at night.",
                List.of(Line.of(n.count() + " payments after 10", n.total())), null)));
        favourite(paid, days).ifPresent(habits::add);
        if (weeks >= 2) {
            var q = Habits.quiet(s.weeks() == 0 ? new long[0] : quiet(s, days));
            if (q.days() > 0) habits.add(new Habit("QUIET", "calendar", "Days without spending", "%d of the last %d days. Longest in a row: %d.".formatted(q.days(), q.of(), q.longest()), List.of(Line.of("Days without spending", Integer.toString(q.days())), Line.of("Longest in a row", Integer.toString(q.longest()))), null));
        }
        List<Repeat> repeats = look.repeats().stream().map(r -> new Repeat(r.found().shop(), s.icon(r.found().category()), r.found().every().name(), r.found().amount(), r.found().before(), r.found().next(), r.known())).toList();
        long month = look.repeats().stream().mapToLong(r -> perMonth(r.found())).sum();
        return new View(weeks, habits, repeats, month, later(weeks, since != null));
    }

    static long perMonth(app.money.rules.coach.Repeats.Found f) {
        return switch (f.every()) {
            case WEEK -> f.amount() * 52 / 12;
            case MONTH -> f.amount();
            case YEAR -> f.amount() / 12;
        };
    }

    private static long[] quiet(Story s, int days) {
        long[] out = new long[days];
        for (Paid p : s.spent(s.today().minusDays(days), s.today().minusDays(1))) if (p.daily()) out[(int) java.time.temporal.ChronoUnit.DAYS.between(p.date(), s.today()) - 1] += p.amount();
        return out;
    }

    private static java.util.Optional<Habit> favourite(List<Paid> paid, int days) {
        Map<String, List<Paid>> shops = paid.stream().filter(p -> p.shop() != null && p.daily()).collect(Collectors.groupingBy(Paid::shop));
        return shops.entrySet().stream().filter(e -> e.getValue().size() >= FAVOURITE).max(Comparator.comparing(e -> Story.sum(e.getValue()))).map(e -> {
            long total = Story.sum(e.getValue());
            int n = e.getValue().size();
            return new Habit("FAVOURITE", "shopping", "Your favourite is " + e.getKey(), n + " times, " + about(total / n) + " each: about " + about(total * 30 / Math.max(1, days)) + " a month.",
                    List.of(Line.of(n + " payments", total), Line.near("In 30 days", total * 30 / Math.max(1, days))), new Go("See them", "/history?q=" + java.net.URLEncoder.encode(e.getKey(), java.nio.charset.StandardCharsets.UTF_8)));
        });
    }

    private static List<Later> later(int weeks, boolean salary) {
        List<Later> out = new ArrayList<>();
        if (weeks < 2) out.add(new Later("Small payments, and spending at night", 2));
        if (weeks < 4) {
            out.add(new Later("Which day of the week you spend the most", 4));
            out.add(new Later("What will be left before your salary, from your own days", 4));
            out.add(new Later("Where you can save, from your own cheaper weeks", 4));
        }
        if (weeks < 6) out.add(new Later("How often I was right before", 6));
        if (weeks < 8 || !salary) out.add(new Later("If you spend more after your salary", 8));
        return out;
    }
}
