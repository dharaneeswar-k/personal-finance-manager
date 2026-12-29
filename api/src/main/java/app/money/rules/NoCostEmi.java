package app.money.rules;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What a "no-cost EMI" really costs. The shop takes off the interest as a discount, so the EMIs add up to the price.
 * Three things stay: GST on that interest, the processing fee with GST, and the discount he would get by paying at once.
 */
public final class NoCostEmi {
    /** GST on bank interest and fees, in percent. */
    public static final BigDecimal GST = BigDecimal.valueOf(18);

    private NoCostEmi() {}

    /** realRate: the yearly rate of a normal loan that would cost the same. */
    public record Cost(long emi, long interest, long gst, long fee, long feeGst, long lostDiscount, long total, BigDecimal realRate) {}

    public static Cost of(long price, int months, BigDecimal rate, long fee, long lostDiscount) {
        long emi = BigDecimal.valueOf(price).divide(BigDecimal.valueOf(months), 0, RoundingMode.HALF_UP).longValueExact();
        // The bank lends what is left of the price after the discount, and that discount is exactly the interest.
        long lent = LoanPlan.worthToday(Collections.nCopies(months, emi), rate).setScale(0, RoundingMode.HALF_UP).longValueExact();
        long left = lent, interest = 0, gst = 0;
        List<Long> payments = new ArrayList<>();
        for (int n = 1; n <= months; n++) {
            long grown = BigDecimal.valueOf(left).multiply(rate).divide(BigDecimal.valueOf(1200), 0, RoundingMode.HALF_UP).longValueExact();
            long tax = percent(grown, GST);
            left += grown - emi;
            interest += grown;
            gst += tax;
            payments.add(emi + tax);
        }
        long feeGst = percent(fee, GST);
        long total = gst + fee + feeGst + lostDiscount;
        // What he really gets today is the price he could have paid, less the fee.
        return new Cost(emi, interest, gst, fee, feeGst, lostDiscount, total, LoanPlan.rateFor(price - lostDiscount - fee - feeGst, payments));
    }

    public static long percent(long amount, BigDecimal percent) {
        return BigDecimal.valueOf(amount).multiply(percent).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).longValueExact();
    }
}
