package app.money.rules;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.NavigableMap;

/** Buys of one holding, oldest first. */
public final class Lots {
    private Lots() {}

    public record Lot(long id, BigDecimal quantity, long cost) {}

    /** left holds only the lots that changed; a quantity of zero means it is used up. */
    public record Sold(long cost, List<Lot> left) {}

    /** The oldest buys go first. The last part of a lot takes all its remaining cost, so no paise is lost. */
    public static Sold sell(List<Lot> lots, BigDecimal quantity) {
        long cost = 0;
        BigDecimal open = quantity;
        List<Lot> changed = new ArrayList<>();
        for (Lot lot : lots) {
            if (open.signum() == 0) break;
            BigDecimal take = open.min(lot.quantity());
            boolean all = take.compareTo(lot.quantity()) == 0;
            long part = all ? lot.cost() : take.multiply(BigDecimal.valueOf(lot.cost())).divide(lot.quantity(), 0, RoundingMode.HALF_UP).longValueExact();
            cost += part;
            open = open.subtract(take);
            changed.add(new Lot(lot.id(), lot.quantity().subtract(take), lot.cost() - part));
        }
        if (open.signum() > 0) throw new IllegalArgumentException("More than he owns");
        return new Sold(cost, changed);
    }

    /** A bonus or a split: every lot grows by the same factor and keeps its cost. Rounding goes to the last lot. */
    public static List<Lot> scale(List<Lot> lots, BigDecimal newTotal) {
        BigDecimal old = lots.stream().map(Lot::quantity).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal given = BigDecimal.ZERO;
        List<Lot> out = new ArrayList<>();
        for (int i = 0; i < lots.size(); i++) {
            Lot lot = lots.get(i);
            BigDecimal q = i == lots.size() - 1 ? newTotal.subtract(given)
                    : lot.quantity().multiply(newTotal).divide(old, 4, RoundingMode.HALF_UP);
            given = given.add(q);
            out.add(new Lot(lot.id(), q, lot.cost()));
        }
        return out;
    }

    /** quantity x price in rupees, as whole paise. */
    public static long value(BigDecimal quantity, BigDecimal price) {
        return quantity.multiply(price).movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    /** The last price known on a day. Before the first one, that first price. Null without any price. */
    public static BigDecimal priceOn(LocalDate day, NavigableMap<LocalDate, BigDecimal> prices) {
        if (prices == null || prices.isEmpty()) return null;
        var last = prices.floorEntry(day);
        return last == null ? prices.firstEntry().getValue() : last.getValue();
    }

    /** Whole percents that always add up to 100: round down, then the largest remainders get the spare points. */
    public static int[] percents(long[] values) {
        int[] out = new int[values.length];
        long total = 0;
        for (long v : values) total += v;
        if (total <= 0) return out;
        long[] rest = new long[values.length];
        int spare = 100;
        for (int i = 0; i < values.length; i++) {
            long scaled = Math.multiplyExact(values[i], 100L);
            out[i] = (int) (scaled / total);
            rest[i] = scaled % total;
            spare -= out[i];
        }
        while (spare-- > 0) {
            int best = 0;
            for (int i = 1; i < rest.length; i++) if (rest[i] > rest[best]) best = i;
            out[best]++;
            rest[best] = -1;
        }
        return out;
    }
}
