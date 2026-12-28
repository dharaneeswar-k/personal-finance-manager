package app.money.sms;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** slice sends emails, not SMS. They name the day but not the time. */
@Component
class SliceParser implements BankParser {
    /** The email's two columns can arrive with a space, a colon or a line between them. */
    private static final String GAP = "[ :|*]{1,5}";
    private static final String ACCOUNT = "your slice (?:bank )?account [xX]+(?<acct>\\d{3,6})";
    private static final String DATE = GAP + "Transaction date" + GAP + "(?<date>\\d{1,2}-[A-Za-z]{3}-\\d{2})" + GAP;
    private static final String REST = GAP + "(?<party>.{1,60}?)" + GAP + "RRN" + GAP + "(?<ref>\\d{6,20})\\b";
    /** ₹10 debited from your slice account xx1234 via UPI. Transaction date 28-Dec-26 To RAVI K RRN 123456789012 */
    private static final Pattern DEBIT = Pattern.compile("₹ ?(?<amt>" + SmsText.AMOUNT + ") debited from " + ACCOUNT + " via UPI\\." + DATE + "To" + REST);
    /** You have received ₹1 via UPI in your slice bank account xx1234. Avl. Bal. ₹120.50 Transaction date 28-Dec-26 From RAVI K RRN 123456789012 */
    private static final Pattern CREDIT = Pattern.compile("You have received ₹ ?(?<amt>" + SmsText.AMOUNT + ") via UPI in " + ACCOUNT
            + "\\.(?: Avl\\. Bal\\. ₹ ?(?<bal>" + SmsText.AMOUNT + "))?" + DATE + "From" + REST);
    private static final DateTimeFormatter AT = SmsText.dates("d-MMM-yy HH:mm");

    @Override
    public String bankCode() {
        return "SLICE";
    }

    @Override
    public int version() {
        return 1;
    }

    @Override
    public boolean hasTime() {
        return false;
    }

    @Override
    public boolean isFrom(String text) {
        return text.contains("your slice account") || text.contains("your slice bank account");
    }

    @Override
    public String missing(String text) {
        Map<String, String> parts = new LinkedHashMap<>();
        parts.put("amount", "(?:₹ ?" + SmsText.AMOUNT + " debited from|You have received ₹ ?" + SmsText.AMOUNT + " via UPI) ?");
        parts.put("account", ACCOUNT);
        parts.put("date", "Transaction date" + GAP + "\\d{1,2}-[A-Za-z]{3}-\\d{2}\\b");
        parts.put("name", "\\b(?:To|From)" + GAP + ".{1,60}?" + GAP + "RRN");
        parts.put("RRN", "RRN" + GAP + "\\d{6,20}\\b");
        String none = parts.entrySet().stream().filter(p -> !Pattern.compile(p.getValue()).matcher(text).find()).map(Map.Entry::getKey).collect(Collectors.joining(", "));
        return none.isEmpty() ? "every part is there, but not in the known order" : "not found: " + none;
    }

    @Override
    public Optional<ParsedSms> parse(String text) {
        Matcher debit = DEBIT.matcher(text), credit = CREDIT.matcher(text);
        boolean out = debit.find(), in = credit.find();
        if (out == in) return Optional.empty(); // neither, or both: do not guess
        Matcher m = out ? debit : credit;
        if (m.find()) return Optional.empty(); // two payments in one text
        m.reset();
        m.find();
        LocalDateTime noon = SmsText.dateOrNull(m.group("date") + " 12:00", AT);
        if (noon == null) return Optional.empty();
        String balance = in ? m.group("bal") : null;
        return Optional.of(new ParsedSms(in, SmsText.paise(m.group("amt")), m.group("acct"), noon,
                m.group("party").strip(), m.group("ref"), balance == null ? null : SmsText.paise(balance)));
    }
}
