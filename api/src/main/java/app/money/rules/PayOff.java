package app.money.rules;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Some money extra each month for his loans: which loan should get it? Both known ways, counted month by month. */
public final class PayOff {
    private PayOff() {}

    public record Debt(long id, long left, BigDecimal rate, long emi) {}

    /** RATE: the highest interest first, which always costs least. SMALLEST: the smallest loan first, so one is gone soonest. */
    public enum Way { RATE, SMALLEST }

    /** Which month a loan ends in, counted from now. */
    public record End(long id, int month) {}
    /** ends: in the order in which they end. */
    public record Result(int months, long interest, List<End> ends) {}

    /** Nothing extra: every loan just runs with its own EMI. */
    public static Result asNow(List<Debt> debts) {
        return run(debts, null, 0);
    }

    /** extra goes to one loan at a time. When a loan ends, its EMI helps to pay the next one. */
    public static Result with(List<Debt> debts, Way way, long extra) {
        return run(debts, way, extra);
    }

    private static Result run(List<Debt> debts, Way way, long extra) {
        Map<Long, Long> left = new HashMap<>();
        debts.forEach(d -> left.put(d.id(), d.left()));
        List<End> ends = new ArrayList<>();
        long interest = 0, all = debts.stream().mapToLong(Debt::emi).sum() + extra;
        int month = 0;
        while (left.values().stream().anyMatch(l -> l > 0)) {
            if (++month > LoanPlan.MOST_MONTHS) throw new LoanPlan.NeverEnds();
            long spare = all;
            for (Debt d : debts) {
                long before = left.get(d.id());
                if (before == 0) continue;
                long grown = BigDecimal.valueOf(before).multiply(d.rate()).divide(BigDecimal.valueOf(1200), 0, RoundingMode.HALF_UP).longValueExact();
                long pay = Math.min(d.emi(), before + grown);
                interest += grown;
                spare -= pay;
                left.put(d.id(), before + grown - pay);
            }
            if (way != null) {
                for (Debt d : debts.stream().sorted(order(way, Map.copyOf(left))).toList()) {
                    long pay = Math.min(spare, left.get(d.id()));
                    spare -= pay;
                    left.merge(d.id(), -pay, Long::sum);
                }
            }
            for (Debt d : debts) if (left.get(d.id()) == 0 && ends.stream().noneMatch(e -> e.id() == d.id())) ends.add(new End(d.id(), month));
        }
        return new Result(month, interest, ends);
    }

    private static Comparator<Debt> order(Way way, Map<Long, Long> left) {
        Comparator<Debt> smallest = Comparator.comparingLong(d -> left.get(d.id()));
        return way == Way.SMALLEST ? smallest.thenComparing(Debt::id) : Comparator.comparing(Debt::rate).reversed().thenComparing(smallest).thenComparing(Debt::id);
    }
}
