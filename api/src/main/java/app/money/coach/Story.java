package app.money.coach;

import app.money.category.Category;
import app.money.rules.coach.Paid;
import app.money.rules.coach.Replay;
import app.money.rules.coach.Replay.Fit;
import app.money.rules.coach.Replay.Past;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;

/**
 * Everything the coach knows on one day, read once for each question.
 * paid: what he paid, the oldest first, in parts when he split a payment. once: big buys that will not come again.
 * past: what he spends apart from bills and big buys, for each day of the last whole weeks. salaries: the days a salary came, the last one first.
 */
record Story(LocalDate today, LocalDate first, List<Paid> paid, List<Paid> once, Past past, Fit fit, List<LocalDate> salaries, LocalDate nextSalary, Map<Long, Category> categories) {
    int weeks() {
        return past.weeks();
    }

    /** Enough weeks to look ahead with his own days. */
    boolean ready() {
        return weeks() >= Replay.LEAST_WEEKS;
    }

    LocalDate lastSalary() {
        return salaries.isEmpty() ? null : salaries.getFirst();
    }

    /** Without bills and EMIs. */
    List<Paid> spent(LocalDate from, LocalDate to) {
        return all(from, to).stream().filter(p -> !p.bill()).toList();
    }

    List<Paid> all(LocalDate from, LocalDate to) {
        return paid.stream().filter(p -> !p.date().isBefore(from) && !p.date().isAfter(to)).toList();
    }

    long spentToday() {
        return sum(spent(today, today));
    }

    static long sum(List<Paid> paid) {
        return paid.stream().mapToLong(Paid::amount).sum();
    }

    String category(Long id) {
        return id == null || !categories.containsKey(id) ? "No category" : categories.get(id).getName();
    }

    String icon(Long id) {
        return id == null || !categories.containsKey(id) ? "other" : categories.get(id).getIcon();
    }

    /** What he spent in each whole week till yesterday, the last one first. */
    long[] weeks(java.util.function.Predicate<Paid> which, int most) {
        int n = (int) Math.min(most, ChronoUnit.DAYS.between(first, today) / 7);
        long[] out = new long[n];
        for (Paid p : paid) {
            long ago = ChronoUnit.DAYS.between(p.date(), today) - 1;
            if (ago >= 0 && ago < n * 7L && which.test(p) && !once.contains(p)) out[(int) (ago / 7)] += p.amount();
        }
        return out;
    }

    /** How long after a salary each of the next days is, or null when his pay day is not known. */
    IntUnaryOperator sinceSalary() {
        if (past.sinceSalary() == null) return null;
        LocalDate last = lastSalary(), next = nextSalary;
        return day -> {
            LocalDate d = today.plusDays(day);
            if (next != null && !d.isBefore(next)) return (int) (ChronoUnit.DAYS.between(next, d) % 30);
            return (int) (ChronoUnit.DAYS.between(last, d) % 30);
        };
    }

    /** The same on one day, so a number does not jump when he opens the page again. */
    long seed() {
        return today.toEpochDay();
    }
}
