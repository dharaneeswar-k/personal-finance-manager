package app.money.coach;

import app.money.rules.coach.Better;
import app.money.rules.coach.Paid;
import app.money.rules.coach.Repeats;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
class Looker {
    private final Stories stories;
    private final Outlook outlook;
    private final Facts facts;

    Looker(Stories stories, Outlook outlook, Facts facts) {
        this.stories = stories;
        this.outlook = outlook;
        this.facts = facts;
    }

    Look look() {
        Story s = stories.read();
        Outlook.Month month = outlook.month(s);
        return new Look(s, month, facts.reach(month.havePaise()), facts.months(3), repeats(s), cheaper(s));
    }

    private static List<Look.Regular> repeats(Story s) {
        var bills = s.paid().stream().filter(p -> p.bill() && p.shop() != null).map(p -> p.shop().toLowerCase(java.util.Locale.ENGLISH)).collect(Collectors.toSet());
        return Repeats.find(s.paid(), s.today()).stream().map(f -> new Look.Regular(f, bills.contains(f.shop().toLowerCase(java.util.Locale.ENGLISH)))).toList();
    }

    /** Only categories that he can change from day to day. The largest first. */
    private static List<Look.Cheaper> cheaper(Story s) {
        LocalDate from = s.today().minusWeeks(Better.WEEKS);
        return s.paid().stream().filter(p -> !p.bill() && p.daily() && p.category() != null).map(Paid::category).distinct().map(id -> {
            var weeks = Better.of(s.weeks(p -> id.equals(p.category()) && !p.bill(), Better.WEEKS)).orElse(null);
            return weeks == null ? null : new Look.Cheaper(id, s.category(id), s.icon(id), weeks, topShop(s.spent(from, s.today()).stream().filter(p -> id.equals(p.category())).toList()));
        }).filter(Objects::nonNull).sorted(Comparator.comparing((Look.Cheaper c) -> c.weeks().perMonth()).reversed()).toList();
    }

    /** The shop that takes at least half of it. */
    static String topShop(List<Paid> paid) {
        long all = Story.sum(paid);
        return paid.stream().filter(p -> p.shop() != null).collect(Collectors.groupingBy(Paid::shop, Collectors.summingLong(Paid::amount))).entrySet().stream()
                .filter(e -> e.getValue() * 2 >= all).max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
    }
}
