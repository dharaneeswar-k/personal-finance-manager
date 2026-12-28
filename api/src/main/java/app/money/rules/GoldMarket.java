package app.money.rules;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.NavigableMap;
import java.util.NavigableSet;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * How far gold moved, read from the daily prices of gold funds. A unit of each fund holds its own small amount of gold, so only the changes are used,
 * and of those the middle one: a single fund with a split or a wrong price changes nothing.
 */
public final class GoldMarket {
    /** Fewer funds than this prove nothing. */
    private static final int MIN_FUNDS = 3;
    /** Longer than any holiday. A fund without a price for this long is closed, or was not known yet. */
    private static final int STALE_DAYS = 10;
    private final Collection<NavigableMap<LocalDate, BigDecimal>> funds;
    private final NavigableSet<LocalDate> days = new TreeSet<>();

    public GoldMarket(Collection<NavigableMap<LocalDate, BigDecimal>> funds) {
        this.funds = funds;
        var counts = new TreeMap<LocalDate, Integer>();
        funds.forEach(f -> f.keySet().forEach(d -> counts.merge(d, 1, Integer::sum)));
        counts.forEach((day, count) -> {
            long alive = funds.stream().filter(f -> on(f, day) != null).count();
            if (count >= MIN_FUNDS && count * 2L >= alive) days.add(day);
        });
    }

    /** times: 1.02 is 2% up. funds: how many it was read from. */
    public record Change(BigDecimal times, int funds) {
        public BigDecimal percent() {
            return times.subtract(BigDecimal.ONE).movePointRight(2).setScale(2, RoundingMode.HALF_UP);
        }
    }

    /** moved: the funds are followed since the typed price. */
    public record Priced(BigDecimal price, LocalDate date, boolean moved) {}

    /** Market days: at least half of the funds gave a new price. The file is sometimes fetched before all of them did. */
    public NavigableSet<LocalDate> days() {
        return days;
    }

    /** From the last price on or before one day to the last one on or before another. Null when too few funds have both. */
    public Change change(LocalDate from, LocalDate to) {
        List<BigDecimal> all = funds.stream().map(f -> {
            BigDecimal a = on(f, from), b = on(f, to);
            return a == null || b == null ? null : b.divide(a, 10, RoundingMode.HALF_UP);
        }).filter(Objects::nonNull).sorted().toList();
        int n = all.size();
        if (n < MIN_FUNDS) return null;
        return new Change(n % 2 == 1 ? all.get(n / 2) : all.get(n / 2 - 1).add(all.get(n / 2)).divide(BigDecimal.TWO, 10, RoundingMode.HALF_UP), n);
    }

    /** The price on a day: the one he typed, moved as much as the funds since then. A price from before the funds were followed stays as it is. */
    public Priced price(BigDecimal typed, LocalDate typedOn, LocalDate day) {
        LocalDate last = days.floor(day);
        Change change = last == null || !last.isAfter(typedOn) ? null : change(typedOn, last);
        return change == null ? new Priced(typed, typedOn, false) : new Priced(typed.multiply(change.times()).setScale(2, RoundingMode.HALF_UP), last, true);
    }

    private static BigDecimal on(NavigableMap<LocalDate, BigDecimal> fund, LocalDate day) {
        var last = fund.floorEntry(day);
        return last == null || last.getKey().isBefore(day.minusDays(STALE_DAYS)) ? null : last.getValue();
    }
}
