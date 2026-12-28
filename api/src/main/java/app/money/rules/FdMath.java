package app.money.rules;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;

/** Fixed deposit sums: interest is added every 3 months. Only the growth factor uses a double; money stays exact. */
public final class FdMath {
    private FdMath() {}

    public static long maturity(long amount, BigDecimal rate, int months) {
        return grow(amount, rate, months / 3.0);
    }

    /** Never above what it pays at the end, and exactly that from the maturity date on. */
    public static long valueOn(LocalDate day, long amount, BigDecimal rate, LocalDate start, LocalDate end, long atMaturity) {
        if (!day.isBefore(end)) return atMaturity;
        long days = Math.max(0, ChronoUnit.DAYS.between(start, day));
        return Math.min(atMaturity, grow(amount, rate, 4.0 * days / 365));
    }

    /** Interest that the bank pays out to his account in some days, instead of adding it to the deposit. */
    public static long paidOut(long amount, BigDecimal rate, long days) {
        return BigDecimal.valueOf(amount).multiply(rate).multiply(BigDecimal.valueOf(days)).divide(BigDecimal.valueOf(36_500), 0, RoundingMode.HALF_UP).longValueExact();
    }

    /** Started on the 31st: the last day of the month when it has no 31st. */
    public static LocalDate maturityDate(LocalDate start, int months) {
        YearMonth month = YearMonth.from(start).plusMonths(months);
        return month.atDay(Math.min(start.getDayOfMonth(), month.lengthOfMonth()));
    }

    private static long grow(long amount, BigDecimal rate, double quarters) {
        double factor = Math.pow(1 + rate.doubleValue() / 400, quarters);
        return BigDecimal.valueOf(amount).multiply(BigDecimal.valueOf(factor)).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }
}
