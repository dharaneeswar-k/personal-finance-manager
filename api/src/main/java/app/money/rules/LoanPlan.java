package app.money.rules;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * A loan with equal monthly payments, counted the way Indian banks do: each month's interest is on what is still left.
 * One table answers everything: what is left, what is paid, when it ends, and what any change does to it. See docs/04-money-rules.md.
 */
public final class LoanPlan {
    public static final int MOST_MONTHS = 480;
    public static final BigDecimal HIGHEST_RATE = BigDecimal.valueOf(100);
    private static final MathContext EXACT = MathContext.DECIMAL64;
    private static final BigDecimal A_MONTH = BigDecimal.valueOf(1200);

    private LoanPlan() {}

    /** The EMI is too small, so the loan would never end. */
    public static final class NeverEnds extends RuntimeException {
        NeverEnds() {
            super("The EMI does not cover the interest.");
        }
    }

    /** rate: percent a year. The first month starts one month before the first due day. */
    public record Terms(long amount, BigDecimal rate, int months, long emi, LocalDate firstDue) {}

    /** What stays the same after a change: the EMI, so it ends earlier or later, or the number of months, so the EMI changes. */
    public enum Keep { EMI, MONTHS }

    /** PART: he paid some of it early. RATE: the bank changed the rate. EMI: he pays another EMI from then on. LEFT: what the bank says is left. CLOSE: all of it is paid. */
    public enum Kind { PART, RATE, EMI, LEFT, CLOSE }

    /** On a due day the EMI goes first, then the change. */
    public record Change(Kind kind, LocalDate date, long amount, BigDecimal rate, Keep keep) {
        public static Change part(LocalDate date, long amount, Keep keep) {
            return new Change(Kind.PART, date, amount, null, keep);
        }

        public static Change rate(LocalDate date, BigDecimal rate, Keep keep) {
            return new Change(Kind.RATE, date, 0, rate, keep);
        }

        public static Change emi(LocalDate date, long emi) {
            return new Change(Kind.EMI, date, emi, null, Keep.EMI);
        }

        public static Change left(LocalDate date, long amount) {
            return new Change(Kind.LEFT, date, amount, null, Keep.EMI);
        }

        public static Change close(LocalDate date) {
            return new Change(Kind.CLOSE, date, 0, null, Keep.EMI);
        }
    }

    /** One month. pay is interest + principal. left: after it is paid. */
    public record Month(int number, LocalDate due, long pay, long interest, long principal, long left, BigDecimal rate) {}

    /** What is left on a day, and the interest that has grown on it since the last paid EMI. */
    public record Now(long left, long interest) {}

    /** The whole loan, month by month, until nothing is left. */
    public static List<Month> table(Terms t, List<Change> changes) {
        List<Change> todo = inOrder(changes);
        List<Month> out = new ArrayList<>();
        long left = t.amount(), emi = t.emi();
        BigDecimal rate = t.rate();
        int last = t.months(), next = 0;
        for (int n = 1; left > 0; n++) {
            if (n > MOST_MONTHS) throw new NeverEnds();
            LocalDate from = due(t, n - 1), due = due(t, n);
            BigDecimal grown = BigDecimal.ZERO; // amount x rate x days, so a change in the middle of a month counts from its own day
            for (; next < todo.size() && todo.get(next).date().isBefore(due); next++) {
                Change c = todo.get(next);
                LocalDate on = c.date().isBefore(from) ? from : c.date();
                grown = grown.add(grow(left, rate, ChronoUnit.DAYS.between(from, on)));
                from = on;
                switch (c.kind()) {
                    case PART -> left = Math.max(0, left - c.amount());
                    case LEFT -> left = c.amount();
                    case CLOSE -> left = 0;
                    case RATE -> rate = c.rate();
                    case EMI -> emi = c.amount();
                }
                if (left == 0) return out;
                if (c.keep() == Keep.MONTHS) emi = emi(left, rate, Math.max(1, last - n + 1));
                else last = n - 1 + monthsFor(left, rate, emi);
            }
            grown = grown.add(grow(left, rate, ChronoUnit.DAYS.between(from, due)));
            long interest = interest(grown, ChronoUnit.DAYS.between(due(t, n - 1), due)), all = left + interest;
            // Banks round the EMI, so a little can be left at the end. It goes into the last EMI, not into a new one.
            boolean end = all <= emi || n >= last && all - emi <= emi / 2;
            if (!end && emi <= interest) throw new NeverEnds();
            long pay = end ? all : emi;
            left = all - pay;
            out.add(new Month(n, due, pay, interest, pay - interest, left, rate));
        }
        return out;
    }

    /** paid: how many EMIs he has paid. A late EMI is still in what is left, with its interest up to that day. Fees for being late are not in it. */
    public static Now on(Terms t, List<Change> changes, int paid, LocalDate day) {
        List<Month> table = table(t, changes);
        long left = paid == 0 ? t.amount() : table.get(paid - 1).left();
        BigDecimal rate = paid == 0 ? t.rate() : table.get(paid - 1).rate(), interest = BigDecimal.ZERO;
        LocalDate from = due(t, paid);
        List<Change> todo = inOrder(changes).stream().filter(c -> !c.date().isAfter(day) && (paid == 0 || !c.date().isBefore(from))).toList();
        int next = 0, n = paid + 1;
        for (LocalDate at = from; ; at = at.plusDays(1)) {
            for (; next < todo.size() && !todo.get(next).date().isAfter(at); next++) {
                Change c = todo.get(next);
                switch (c.kind()) {
                    case PART -> left = Math.max(0, left - c.amount());
                    case LEFT -> left = c.amount();
                    case CLOSE -> left = 0;
                    case RATE -> rate = c.rate();
                    case EMI -> { }
                }
            }
            if (!at.isBefore(day)) return new Now(left, interest.setScale(0, RoundingMode.HALF_UP).longValueExact());
            if (!at.isBefore(due(t, n))) n++;
            interest = interest.add(grow(left, rate, 1).divide(A_MONTH.multiply(BigDecimal.valueOf(ChronoUnit.DAYS.between(due(t, n - 1), due(t, n)))), EXACT));
        }
    }

    /** The day of EMI number n. Number 0 is one month before the first. The 31st is the last day in a short month. */
    public static LocalDate due(Terms t, int n) {
        return Repeat.onDay(YearMonth.from(t.firstDue()).plusMonths(n - 1L), t.firstDue().getDayOfMonth());
    }

    /** In whole rupees, as most banks do: amount x r x (1 + r)^months / ((1 + r)^months - 1), with r = the rate of one month. */
    public static long emi(long amount, BigDecimal rate, int months) {
        BigDecimal r = rate.divide(A_MONTH, EXACT);
        BigDecimal exact;
        if (r.signum() == 0) {
            exact = BigDecimal.valueOf(amount).divide(BigDecimal.valueOf(months), EXACT);
        } else {
            BigDecimal grow = BigDecimal.ONE.add(r).pow(months, EXACT);
            exact = BigDecimal.valueOf(amount).multiply(r).multiply(grow).divide(grow.subtract(BigDecimal.ONE), EXACT);
        }
        return Math.max(100, exact.movePointLeft(2).setScale(0, RoundingMode.HALF_UP).longValueExact() * 100);
    }

    /** The loan that an EMI pays off in some months, down to whole rupees. */
    public static long amountFor(long emi, BigDecimal rate, int months) {
        return worthToday(Collections.nCopies(months, emi), rate).movePointLeft(2).setScale(0, RoundingMode.DOWN).longValueExact() * 100;
    }

    /** How many EMIs until nothing is left. The last one can be smaller. */
    public static int monthsFor(long left, BigDecimal rate, long emi) {
        for (int n = 1; n <= MOST_MONTHS; n++) {
            long interest = interest(grow(left, rate, 1), 1);
            if (left + interest <= emi) return n;
            if (emi <= interest) break;
            left += interest - emi;
        }
        throw new NeverEnds();
    }

    /** The yearly rate, in percent, at which these monthly payments are worth this amount today. 0 when he pays back no more than he got. */
    public static BigDecimal rateFor(long today, List<Long> payments) {
        long all = payments.stream().mapToLong(Long::longValue).sum();
        // An EMI in whole rupees can be up to one rupee a month too much. That is not interest.
        if (all - today <= payments.size() * 100L) return BigDecimal.ZERO;
        BigDecimal low = BigDecimal.ZERO, high = HIGHEST_RATE, amount = BigDecimal.valueOf(today);
        for (int i = 0; i < 40; i++) {
            BigDecimal middle = low.add(high).divide(BigDecimal.TWO, EXACT);
            if (worthToday(payments, middle).compareTo(amount) > 0) low = middle;
            else high = middle;
        }
        return low.add(high).divide(BigDecimal.TWO, EXACT).setScale(3, RoundingMode.HALF_UP);
    }

    /** Banks round the EMI, so 14% can come out as 13.99%. The shortest rate with exactly this EMI is the one the bank means. */
    public static BigDecimal rateFor(long amount, long emi, int months) {
        BigDecimal found = rateFor(amount, Collections.nCopies(months, emi));
        for (int digits = 0; digits < 3; digits++) {
            BigDecimal near = found.setScale(digits, RoundingMode.HALF_UP);
            if (near.signum() > 0 && emi(amount, near, months) == emi) return near.setScale(3, RoundingMode.UNNECESSARY);
        }
        return found;
    }

    /** A flat rate is counted on the full amount for the whole time, also on the part he already paid back. */
    public static long flatEmi(long amount, BigDecimal flatRate, int months) {
        BigDecimal interest = BigDecimal.valueOf(amount).multiply(flatRate).multiply(BigDecimal.valueOf(months)).divide(A_MONTH, EXACT);
        return interest.add(BigDecimal.valueOf(amount)).divide(BigDecimal.valueOf(months), EXACT).movePointLeft(2).setScale(0, RoundingMode.HALF_UP).longValueExact() * 100;
    }

    public static long interest(List<Month> table) {
        return table.stream().mapToLong(Month::interest).sum();
    }

    /** Payments at the end of each month, at their value today. */
    static BigDecimal worthToday(List<Long> payments, BigDecimal rate) {
        BigDecimal month = BigDecimal.ONE.add(rate.divide(A_MONTH, EXACT)), worth = BigDecimal.ZERO;
        for (int i = payments.size() - 1; i >= 0; i--) worth = worth.add(BigDecimal.valueOf(payments.get(i))).divide(month, EXACT);
        return worth;
    }

    private static BigDecimal grow(long amount, BigDecimal rate, long days) {
        return BigDecimal.valueOf(amount).multiply(rate).multiply(BigDecimal.valueOf(days));
    }

    private static long interest(BigDecimal grown, long daysInMonth) {
        return grown.divide(A_MONTH.multiply(BigDecimal.valueOf(daysInMonth)), 0, RoundingMode.HALF_UP).longValueExact();
    }

    private static List<Change> inOrder(List<Change> changes) {
        return changes.stream().sorted(Comparator.comparing(Change::date)).toList();
    }
}
