package app.money.sms;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Small text jobs shared by the bank parsers. No Spring, no database. */
public final class SmsText {
    /** An amount such as 2596.00 or 1,00,000. */
    static final String AMOUNT = "(\\d[\\d,]{0,14}(?:\\.\\d{1,2})?)";

    private static final Pattern OTP = Pattern.compile("\\bOTP\\b|one[ -]?time[ -]?pass(?:word|code)|verification code", Pattern.CASE_INSENSITIVE);
    /** Banks end normal payment messages with this. It is a warning, not an OTP. */
    private static final Pattern OTP_WARNING = Pattern.compile(
            "\\b(?:never|do not|don't|dont) (?:share|disclose) (?:your |the )?(?:(?:OTP|PIN|CVV|UPI PIN|password)(?:\\s?(?:/|,|or|and|&)\\s?)?){1,6}", Pattern.CASE_INSENSITIVE);
    private static final Pattern NOT_FINISHED = Pattern.compile(
            "\\bwill be (?:debited|credited|deducted)\\b|\\bha(?:s|ve) requested\\b|\\bcollect request\\b|\\bpayment request\\b|\\bis due\\b|\\bdue (?:on|date|by)\\b|\\bdeclined\\b|\\bfailed\\b|\\bunsuccessful\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern ANY_AMOUNT = Pattern.compile("(?:\\bRs|\\bINR|₹)[.: ]{0,2}\\d", Pattern.CASE_INSENSITIVE);
    private static final Pattern CAME_BACK = Pattern.compile("\\b(?:reversed|refunded|credited)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern MOVED = Pattern.compile("\\b(?:debited|credited|withdrawn|spent|reversed|Dr|Cr)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern ACCOUNT = Pattern.compile("(?:\\ba/c|\\bacct?|\\baccount|\\bcard)\\b.{0,20}?\\d{3}", Pattern.CASE_INSENSITIVE);

    private static final Pattern CAPITALISED = Pattern.compile("(?<![\\p{L}\\p{N}\\[])\\p{Lu}[\\p{L}']*");
    private static final Set<String> BANK_WORDS = Set.of((
            "a ac acct account amount amt an and at atm available avl bal balance bank been block branch by c call card cash charge charges cheque cr credit credited "
            + "customer cvv date dated dear debit debited dr due ecs emi failed fd for from fund funds has have icici if immediately imps in india info inr interest is "
            + "jan feb mar apr may jun jul aug sep oct nov dec limit linked mandate mob mobile mr mrs ms nach neft never no not number of on online or otp paid payment pin pos "
            + "purchase rd received ref reference refund refunded report request reversal reversed rs rtgs rupay salary savings sb sent share slice small finance sms spent successful "
            + "successfully the this to total transaction transfer transferred txn u union upi utr via visa was with withdrawal withdrawn x xx xxx xxxx you your").split(" "));

    private SmsText() {}

    public static String tidy(String text) {
        return text.replaceAll("[\\s\\u00A0]+", " ").strip();
    }

    /** True for a message that carries an OTP. Such a message is never stored. */
    public static boolean hasOtp(String text) {
        return OTP.matcher(OTP_WARNING.matcher(text).replaceAll(" ")).find();
    }

    /** Requests, reminders and failed payments: no money moved. */
    static boolean notFinished(String text) {
        return NOT_FINISHED.matcher(text).find();
    }

    /**
     * For a message no parser could read: may money have moved? Then he should see it, so nothing is lost quietly.
     * Without a bank's name, or with an OTP warning in it, it must also name an account and say "debited" or "credited".
     */
    static boolean looksLikePayment(String text, boolean fromHisBank) {
        if (!ANY_AMOUNT.matcher(text).find()) return false;
        if (notFinished(text) && !CAME_BACK.matcher(text).find()) return false;
        return fromHisBank && !OTP.matcher(text).find() || MOVED.matcher(text).find() && ACCOUNT.matcher(text).find();
    }

    static long paise(String amount) {
        return new BigDecimal(amount.replace(",", "")).movePointRight(2).longValueExact();
    }

    static DateTimeFormatter dates(String pattern) {
        return new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern).toFormatter(Locale.ENGLISH);
    }

    static LocalDateTime dateOrNull(String text, DateTimeFormatter format) {
        try {
            return LocalDateTime.parse(text, format);
        } catch (DateTimeException e) {
            return null;
        }
    }

    /** Hides what is private in a message we could not read. The amount and date stay, so he can enter it by hand. */
    static String mask(String text) {
        return tidy(text)
                .replaceAll("\\S+@\\S+", "[id]")
                .replaceAll("(?i)https?://\\S+|www\\.\\S+", "[link]")
                .replaceAll("(?i)(\\bbal(?:ance)?\\b[^\\d]{0,15})\\d[\\d,]*(?:\\.\\d+)?", "$1[hidden]")
                .replaceAll("\\b((?i:MR|MRS|MS|M/S|DR|SMT|SHRI)\\.? )[A-Z][\\w.'-]*(?: [A-Z][A-Z.'-]*)*", "$1[name]")
                .replaceAll("(\\b(?i:to|from|by|fv\\.?|favou?r of|at) )(?!\\[)[A-Z][\\w.&'/-]*(?: +[A-Z][\\w.&'-]*)*", "$1[name]")
                .replaceAll("(?i)([x*]+)\\d+", "$1[no]")
                // Long numbers that are not an amount or part of a date
                .replaceAll("(?i)(?<!rs|inr|₹|rs[. :]|inr |₹ |rs\\. |[\\d,.:/-])\\d{4,}(?![\\d.,:/-]*\\d)", "[no]")
                .replaceAll("\\b(?=[A-Z]*\\d)[A-Z\\d]{10,}\\b", "[no]")
                // Last, any capitalised word that is not a usual bank word may be a name
                .transform(SmsText::hideNames);
    }

    private static String hideNames(String text) {
        return CAPITALISED.matcher(text)
                .replaceAll(m -> BANK_WORDS.contains(m.group().toLowerCase(Locale.ENGLISH)) ? m.group() : "[name]")
                .replaceAll("\\[name](?:[ .]*\\[name])+", "[name]");
    }
}
