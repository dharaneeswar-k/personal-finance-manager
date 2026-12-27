package app.money.common;

/** Shared limits and words for amounts. Amounts are always whole paise. */
public final class Money {
    public static final long MAX = 100_000_000_000L; // 100 crore rupees
    public static final String TOO_SMALL = "Type an amount above ₹0.";
    public static final String TOO_LARGE = "This amount is too large.";

    private Money() {}

    /** ₹1,00,000 with Indian commas, and paise only when they are not zero. */
    public static String rupees(long paise) {
        long abs = Math.abs(paise), whole = abs / 100, rest = abs % 100;
        String digits = Long.toString(whole);
        if (digits.length() > 3) {
            String head = digits.substring(0, digits.length() - 3);
            digits = head.replaceAll("(?<=\\d)(?=(\\d\\d)+$)", ",") + "," + digits.substring(digits.length() - 3);
        }
        return (paise < 0 ? "−" : "") + "₹" + digits + (rest == 0 ? "" : ".%02d".formatted(rest));
    }
}
