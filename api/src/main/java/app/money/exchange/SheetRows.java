package app.money.exchange;

import app.money.rules.TxnType;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/** Finds the columns of a sheet by their names and reads each row. Never guesses: a row that is not clear has a problem in words. */
final class SheetRows {
    enum Column { DATE, TIME, TYPE, AMOUNT, DEBIT, CREDIT, ACCOUNT, TO_ACCOUNT, CATEGORY, SHOP, NOTE, REFERENCE, PERSON, STATUS, ID, REFUND_OF }

    /** type is null for "money in or out, kind not known". problem is null when the row is clear. */
    record Row(int number, LocalDate date, LocalTime time, TxnType type, boolean moneyIn, long amount, String account, String toAccount,
               String category, String shop, String note, String reference, String person, String status, String id, String refundOf, String problem) {}

    private static final Map<Column, Set<String>> NAMES = new EnumMap<>(Map.ofEntries(
            Map.entry(Column.DATE, Set.of("date", "txn date", "tran date", "trans date", "transaction date", "posting date", "value date", "day")),
            Map.entry(Column.TIME, Set.of("time")),
            Map.entry(Column.TYPE, Set.of("type", "dr cr", "cr dr", "debit credit", "transaction type")),
            Map.entry(Column.AMOUNT, Set.of("amount", "amt", "transaction amount", "amount rs", "amount inr", "rs", "rupees", "price", "spent")),
            Map.entry(Column.DEBIT, Set.of("debit", "debits", "debit amount", "dr", "withdrawal", "withdrawals", "withdrawal amount", "withdrawal amt", "money out", "paid out")),
            Map.entry(Column.CREDIT, Set.of("credit", "credits", "credit amount", "cr", "deposit", "deposits", "deposit amount", "deposit amt", "money in", "paid in")),
            Map.entry(Column.ACCOUNT, Set.of("account", "from account", "paid from", "bank", "paid with")),
            Map.entry(Column.TO_ACCOUNT, Set.of("to account")),
            Map.entry(Column.CATEGORY, Set.of("category", "source")),
            Map.entry(Column.SHOP, Set.of("shop", "merchant", "description", "narration", "particulars", "transaction remarks", "remarks", "transaction particulars", "details", "payee", "name", "item", "where")),
            Map.entry(Column.NOTE, Set.of("note", "notes", "comment", "comments")),
            Map.entry(Column.REFERENCE, Set.of("reference", "reference no", "reference number", "ref no", "ref", "chq ref no", "chq ref number", "utr", "utr number", "transaction id", "tran id", "txn id")),
            Map.entry(Column.PERSON, Set.of("person", "friend")),
            Map.entry(Column.STATUS, Set.of("status")),
            Map.entry(Column.ID, Set.of("id")),
            Map.entry(Column.REFUND_OF, Set.of("refund of"))));

    static final Map<TxnType, String> TYPE_WORDS = new EnumMap<>(Map.of(TxnType.EXPENSE, "Expense", TxnType.INCOME, "Income", TxnType.REFUND, "Refund",
            TxnType.TRANSFER_OUT, "Transfer", TxnType.LENT, "Lent", TxnType.BORROWED, "Borrowed", TxnType.REPAYMENT_IN, "Paid back to me", TxnType.REPAYMENT_OUT, "I paid back"));

    /** Day before month, as in India. */
    private static final List<DateTimeFormatter> DATES = List.of(
            dates("uuuu-M-d"), dates("d/M/uuuu"), dates("d-M-uuuu"), dates("d.M.uuuu"), dates("d/M/uu"), dates("d-M-uu"),
            dates("d MMM uuuu"), dates("d-MMM-uuuu"), dates("d/MMM/uuuu"), dates("d MMM uu"), dates("d-MMM-uu"), dates("d MMMM uuuu"));
    private static final Pattern AMOUNT = Pattern.compile("(?i)([-−(]?)\\s*(?:rs\\.?|inr|₹)?\\s*([-−]?)\\s*(\\d[\\d,]*(?:\\.\\d{1,2})?)\\s*\\)?\\s*(cr|dr)?\\.?");

    private SheetRows() {}

    private static DateTimeFormatter dates(String pattern) {
        return new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern).toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
    }

    /** Empty when there is no row with a date and an amount as its headings. Banks put a few lines above it. */
    static Optional<List<Row>> read(List<List<String>> sheet) {
        for (int i = 0; i < Math.min(sheet.size(), 40); i++) {
            Map<Column, Integer> columns = columns(sheet.get(i));
            boolean money = columns.containsKey(Column.AMOUNT) || columns.containsKey(Column.DEBIT) || columns.containsKey(Column.CREDIT);
            if (columns.containsKey(Column.DATE) && money) return Optional.of(rows(sheet, i + 1, columns));
        }
        return Optional.empty();
    }

    private static Map<Column, Integer> columns(List<String> headings) {
        Map<Column, Integer> out = new EnumMap<>(Column.class);
        for (int c = 0; c < headings.size(); c++) {
            String name = headings.get(c).toLowerCase(Locale.ENGLISH).replaceAll("\\([^)]*\\)", " ").replaceAll("[^a-z]+", " ").strip();
            for (var e : NAMES.entrySet()) {
                if (e.getValue().contains(name)) out.putIfAbsent(e.getKey(), c);
            }
        }
        return out;
    }

    private static List<Row> rows(List<List<String>> sheet, int from, Map<Column, Integer> columns) {
        List<Row> out = new ArrayList<>();
        // "-500" and "500" in one column mean out and in. With no minus anywhere, an amount alone is spending.
        boolean signs = columns.containsKey(Column.AMOUNT) && !columns.containsKey(Column.TYPE) && sheet.stream().skip(from)
                .map(r -> at(r, columns, Column.AMOUNT)).anyMatch(a -> a.matches("\\s*[-−(].*"));
        for (int i = from; i < sheet.size(); i++) {
            Row row = row(sheet.get(i), i + 1, columns, signs);
            if (row != null) out.add(row);
        }
        return out;
    }

    private static Row row(List<String> cells, int number, Map<Column, Integer> columns, boolean signs) {
        java.util.function.Function<Column, String> get = c -> at(cells, columns, c);
        Long debit = paise(get.apply(Column.DEBIT)), credit = paise(get.apply(Column.CREDIT)), plain = paise(get.apply(Column.AMOUNT));
        String amountText = get.apply(Column.AMOUNT);
        String dateText = get.apply(Column.DATE);
        boolean hasDebit = debit != null && debit != 0, hasCredit = credit != null && credit != 0;
        String word = get.apply(Column.TYPE).toLowerCase(Locale.ENGLISH).strip();

        boolean moneyIn;
        long amount = 0;
        String problem = null;
        TxnType type = null;
        if (hasDebit || hasCredit) {
            moneyIn = hasCredit;
            amount = Math.abs(hasCredit ? credit : debit);
            if (hasDebit && hasCredit) problem = "Money in and money out are both filled in";
        } else if (plain != null && plain != 0) {
            amount = Math.abs(plain);
            type = type(word);
            boolean credited = amountText.matches("(?i).*\\bcr\\.?\\s*") || amountText.matches("(?i).*\\dcr\\.?\\s*");
            if (type != null) moneyIn = type.isMoneyIn();
            else if (word.matches("cr|credit|credited|in|deposit")) moneyIn = true;
            else if (word.matches("dr|debit|debited|out|withdrawal")) moneyIn = false;
            else if (!word.isEmpty()) {
                moneyIn = false;
                problem = "\"" + shorten(get.apply(Column.TYPE)) + "\" is not a type I know";
            } else moneyIn = credited || signs && plain > 0;
        } else {
            boolean empty = List.of(get.apply(Column.AMOUNT), get.apply(Column.DEBIT), get.apply(Column.CREDIT)).stream().allMatch(s -> s.isBlank() || s.matches("[-0., ]+"));
            if (empty || date(dateText) == null) return null; // an empty line, a heading or an opening balance
            moneyIn = false;
            problem = "I could not read the amount";
        }
        LocalDate date = date(dateText);
        if (date == null && problem == null) problem = dateText.isBlank() ? "There is no date" : "I could not read the date";
        return new Row(number, date, time(get.apply(Column.TIME), dateText), type, moneyIn, amount, blank(get.apply(Column.ACCOUNT)), blank(get.apply(Column.TO_ACCOUNT)),
                blank(get.apply(Column.CATEGORY)), limit(get.apply(Column.SHOP), 120), limit(get.apply(Column.NOTE), 200), reference(get.apply(Column.REFERENCE)),
                blank(get.apply(Column.PERSON)), blank(get.apply(Column.STATUS)), blank(get.apply(Column.ID)), blank(get.apply(Column.REFUND_OF)), problem);
    }

    private static TxnType type(String word) {
        return TYPE_WORDS.entrySet().stream().filter(e -> e.getValue().equalsIgnoreCase(word)).map(Map.Entry::getKey).findFirst().orElse(null);
    }

    private static String at(List<String> cells, Map<Column, Integer> columns, Column column) {
        Integer c = columns.get(column);
        return c == null || c >= cells.size() ? "" : cells.get(c);
    }

    /** Null when it is not an amount. Never through a floating point number. */
    static Long paise(String text) {
        var m = AMOUNT.matcher(text.strip());
        if (!m.matches()) return null;
        BigDecimal value = new BigDecimal(m.group(3).replace(",", "")).movePointRight(2);
        if (value.precision() > 15) return null;
        long paise = value.longValueExact();
        return m.group(1).isEmpty() && m.group(2).isEmpty() ? paise : -paise;
    }

    static LocalDate date(String text) {
        String t = text.strip().replaceAll("\\s+", " ");
        if (t.matches("\\d{4}-\\d\\d-\\d\\dT.*")) t = t.substring(0, 10);
        for (String part : List.of(t, t.replaceAll(",? \\d{1,2}:\\d\\d.*$", ""))) {
            for (DateTimeFormatter f : DATES) {
                try {
                    LocalDate day = LocalDate.parse(part, f);
                    if (day.getYear() >= 2000 && day.getYear() < 2100) return day;
                } catch (DateTimeException e) {
                    // try the next style
                }
            }
        }
        return null;
    }

    private static LocalTime time(String text, String dateText) {
        String t = text.isBlank() && dateText.matches("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d.*") ? dateText.substring(11) : text;
        if (t.matches("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d.*")) t = LocalDateTime.parse(t).toLocalTime().toString();
        var m = Pattern.compile("(\\d{1,2}):(\\d\\d).*").matcher(t);
        if (!m.matches() || Integer.parseInt(m.group(1)) > 23 || Integer.parseInt(m.group(2)) > 59) return null;
        LocalTime time = LocalTime.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
        return time.equals(LocalTime.MIDNIGHT) ? null : time;
    }

    private static String reference(String text) {
        String t = text.strip();
        return t.length() < 4 || t.length() > 60 || t.matches("[0-]+") ? null : t;
    }

    private static String blank(String text) {
        return text.isBlank() ? null : text.strip();
    }

    private static String limit(String text, int most) {
        String t = text.strip().replaceAll("\\s+", " ");
        return t.isEmpty() ? null : t.length() > most ? t.substring(0, most) : t;
    }

    private static String shorten(String text) {
        return text.length() > 20 ? text.substring(0, 20) + "…" : text;
    }
}
