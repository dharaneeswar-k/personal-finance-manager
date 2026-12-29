package app.money.rules.coach;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/** Payments that come back by themselves, such as an app he pays every month, and prices that went up. */
public final class Repeats {
    private Repeats() {}

    public enum Every {
        WEEK(6, 8, 4, 7), MONTH(26, 35, 3, 30), YEAR(350, 380, 2, 365);
        private final int from, to, least;
        public final int days;

        Every(int from, int to, int least, int days) {
            this.from = from;
            this.to = to;
            this.least = least;
            this.days = days;
        }
    }

    /** before: the price until it changed, or null. next: when the next one should come. */
    public record Found(String shop, Long category, Every every, long amount, Long before, int times, LocalDate last, LocalDate next) {}
    /** The same shop took the same amount twice within minutes. */
    public record Twice(Paid first, Paid second) {}

    public static List<Found> find(List<Paid> paid, LocalDate today) {
        List<Found> out = new ArrayList<>();
        byShop(paid.stream().filter(p -> !p.bill() && p.amount() > 0).toList()).forEach((shop, list) -> {
            for (Every every : Every.values()) {
                if (list.size() < every.least || !steady(list, every)) continue;
                Paid last = list.getLast();
                // Gone since more than one and a half times: he stopped it.
                if (ChronoUnit.DAYS.between(last.date(), today) * 2 > every.days * 3L) continue;
                Long before = null;
                for (Paid p : list) if (p.amount() != last.amount()) before = p.amount();
                out.add(new Found(last.shop(), last.category(), every, last.amount(), before, list.size(), last.date(),
                        every == Every.WEEK ? last.date().plusWeeks(1) : every == Every.MONTH ? last.date().plusMonths(1) : last.date().plusYears(1)));
                break;
            }
        });
        out.sort(Comparator.comparing((Found f) -> f.amount() * 365 / f.every().days).reversed());
        return out;
    }

    /** All gaps have the right length, and the amount stays the same or changes in a few steps. A shop where he only eats often is not one. */
    private static boolean steady(List<Paid> list, Every every) {
        int changes = 0;
        for (int i = 1; i < list.size(); i++) {
            long gap = ChronoUnit.DAYS.between(list.get(i - 1).date(), list.get(i).date()), a = list.get(i - 1).amount(), b = list.get(i).amount();
            if (gap < every.from || gap > every.to || Math.abs(a - b) * 2 > a) return false;
            if (a != b) changes++;
        }
        return changes <= 1 || changes * 4 <= list.size();
    }

    public static List<Twice> twice(List<Paid> paid) {
        List<Twice> out = new ArrayList<>();
        byShop(paid.stream().filter(p -> p.amount() >= 50_00).toList()).values().forEach(list -> {
            for (int i = 1; i < list.size(); i++) {
                Paid a = list.get(i - 1), b = list.get(i);
                if (a.amount() == b.amount() && a.date().equals(b.date()) && Math.abs(ChronoUnit.MINUTES.between(a.at(), b.at())) <= 10) out.add(new Twice(a, b));
            }
        });
        return out;
    }

    private static Map<String, List<Paid>> byShop(List<Paid> paid) {
        return paid.stream().filter(p -> p.shop() != null && !p.shop().isBlank()).sorted(Comparator.comparing(Paid::date).thenComparing(Paid::at))
                .collect(Collectors.groupingBy(p -> p.shop().strip().toLowerCase(Locale.ENGLISH), java.util.TreeMap::new, Collectors.toList()));
    }
}
