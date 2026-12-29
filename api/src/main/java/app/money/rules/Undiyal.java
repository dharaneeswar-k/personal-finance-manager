package app.money.rules;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.function.Predicate;

/** The pot. Always worked out from the start day, so a late or changed entry corrects every day after it. */
public final class Undiyal {

    private Undiyal() {}

    /** change is what the day really did to the pot; over is overspending the pot could not cover. */
    public record Day(LocalDate day, long limit, long spent, long change, long over, long movedOut, long total) {}

    /**
     * @param limits daily limit by the date it starts
     * @param spent  spending that counts in the daily limit, by day
     * @param moved  money he really moved to savings, by day
     * @param shared days whose unused money stays for the next days. They leave the pot alone, both ways
     */
    public static List<Day> days(LocalDate start, LocalDate last, NavigableMap<LocalDate, Long> limits,
                                 Map<LocalDate, Long> spent, Map<LocalDate, Long> moved, boolean overspendTakes, Predicate<LocalDate> shared) {
        List<Day> out = new ArrayList<>();
        long total = 0;
        for (LocalDate day = start; !day.isAfter(last); day = day.plusDays(1)) {
            long limit = limitOn(limits, day);
            long daySpent = spent.getOrDefault(day, 0L);
            long movedOut = moved.getOrDefault(day, 0L);
            long unspent = limit - daySpent;
            boolean stays = shared.test(day);
            if (!overspendTakes && !stays) unspent = Math.max(0, unspent);
            long change = stays ? 0 : Math.max(-total, unspent);
            long over = stays ? Math.max(0, -unspent) : change - unspent;
            total = Math.max(0, total + change - movedOut);
            out.add(new Day(day, limit, daySpent, change, over, movedOut, total));
        }
        return out;
    }

    public static long limitOn(NavigableMap<LocalDate, Long> limits, LocalDate day) {
        var entry = limits.floorEntry(day);
        return entry == null ? 0 : entry.getValue();
    }
}
