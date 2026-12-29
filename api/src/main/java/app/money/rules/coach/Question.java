package app.money.rules.coach;

import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the numbers, days and names out of a question typed on a phone: "hw much did i spnd on food last mnth".
 * What is left, without them, goes to Words, which finds out what is asked.
 */
public final class Question {
    private Question() {}

    public enum Kind { CATEGORY, SHOP }
    public record Thing(Kind kind, Long id, String name) {}
    /** said: the days in words, as they go into an answer. */
    public record Days(LocalDate from, LocalDate to, String said) {}
    /** amount in paise. months: "for 12 months". rest: the question for Words. */
    public record Read(String rest, Long amount, Integer months, Days days, Thing thing) {}

    private static final String MONTHS = "january|february|march|april|may|june|july|august|september|october|november|december";
    private static final Map<String, String> SHORT = new HashMap<>();
    private static final Set<String> FILLERS = Set.of("bro", "vro", "da", "dude", "sir", "please", "pls", "plz", "hey", "hi", "hello", "ok", "okay", "nah", "ah");
    private static final Pattern LAST = Pattern.compile("\\b(?:last|past|previous)\\s+(\\d{1,3})\\s+(day|week|month)s?\\b");
    private static final Pattern NAMED = Pattern.compile("\\b(?:in |on |of )?(" + MONTHS + ")\\b");
    private static final Pattern FOR_MONTHS = Pattern.compile("\\b(?:for |in )?(\\d{1,3})\\s+(month|year)s?\\b");
    private static final Pattern AMOUNT = Pattern.compile("(?:(?:rs|inr|rupees|₹)\\.?\\s*)?\\b(\\d[\\d,]*(?:\\.\\d+)?)\\s*(k|thousand|lakhs?|lacs?|l|crores?|cr)?\\b\\s*(?:rs|rupees|/-)?");

    private static final Set<String> CALENDAR = new java.util.HashSet<>(List.of((MONTHS + "|today|yesterday|week|month|year|days|weeks|months|last|this|previous|current|since|salary|lakh|thousand").split("\\|")));

    static {
        for (String pair : ("hw=how mch=much muh=much u=you r=are ur=your wat=what wht=what wats=what whats=what wen=when wn=when mnth=month mth=month mon=month yest=yesterday ystrday=yesterday tdy=today tmrw=tomorrow wk=week "
                + "amt=amount sal=salary bal=balance nxt=next lst=last spnd=spend spnt=spent spended=spent wil=will cn=can shld=should bcz=because becoz=because luke=like exp=expense exps=expenses trans=payments transaction=payment "
                + "transactions=payments invst=invest jan=january feb=february mar=march apr=april jun=june jul=july aug=august sep=september sept=september oct=october nov=november dec=december rps=rs rupee=rupees "
                + "ths=this thz=this dis=this mony=money networth=net~worth afrd=afford abt=about gd=good im=i'm dont=don't cant=can't").split(" ")) {
            String[] p = pair.split("=");
            SHORT.put(p[0], p[1].replace('~', ' '));
        }
    }

    /** known: every word that Words has seen, to mend spelling. things: his categories and shops. salary: when the last one came, or null. */
    public static Read read(String text, LocalDate today, LocalDate monthFrom, LocalDate salary, Collection<Thing> things, Set<String> known) {
        String q = mend(text, things, known);
        Days days = null;
        Matcher m = LAST.matcher(q);
        if (m.find()) {
            int n = Integer.parseInt(m.group(1));
            LocalDate from = switch (m.group(2)) {
                case "day" -> today.minusDays(n - 1L);
                case "week" -> today.minusWeeks(n).plusDays(1);
                default -> today.minusMonths(n).plusDays(1);
            };
            days = new Days(from, today, "in the last " + n + " " + m.group(2) + (n == 1 ? "" : "s"));
            q = m.replaceFirst(" ");
        }
        if (days == null) {
            LocalDate monday = today.minusDays(today.getDayOfWeek().getValue() - 1L), before = monthFrom.minusMonths(1);
            Object[][] named = {
                {"yesterday", new Days(today.minusDays(1), today.minusDays(1), "yesterday")}, {"today", new Days(today, today, "today")},
                {"(?:this|current) week", new Days(monday, today, "this week")}, {"last week|previous week", new Days(monday.minusWeeks(1), monday.minusDays(1), "last week")},
                {"(?:this|current) month", new Days(monthFrom, today, "this month")}, {"last month|previous month", new Days(before, monthFrom.minusDays(1), "last month")},
                {"this year", new Days(LocalDate.of(today.getYear(), 1, 1), today, "this year")}, {"last year", new Days(LocalDate.of(today.getYear() - 1, 1, 1), LocalDate.of(today.getYear() - 1, 12, 31), "last year")},
                {"(?:since|after) (?:my |the )?(?:last )?salary", salary == null ? null : new Days(salary, today, "since your salary")}};
            for (Object[] n : named) {
                Matcher found = Pattern.compile("\\b(?:" + n[0] + ")\\b").matcher(q);
                if (n[1] != null && found.find()) {
                    days = (Days) n[1];
                    q = found.replaceFirst(" ");
                    break;
                }
            }
        }
        if (days == null && (m = NAMED.matcher(q)).find()) {
            Month month = Month.valueOf(m.group(1).toUpperCase(Locale.ENGLISH));
            YearMonth when = YearMonth.of(today.getYear(), month);
            if (when.atDay(1).isAfter(today)) when = when.minusYears(1);
            days = new Days(when.atDay(1), when.atEndOfMonth().isAfter(today) ? today : when.atEndOfMonth(), "in " + capital(m.group(1)));
            q = m.replaceFirst(" ");
        }
        Integer months = null;
        if ((m = FOR_MONTHS.matcher(q)).find()) {
            months = Integer.parseInt(m.group(1)) * (m.group(2).equals("year") ? 12 : 1);
            q = m.replaceFirst(" ");
        }
        Long amount = null;
        if ((m = AMOUNT.matcher(q)).find()) {
            amount = paise(m.group(1), m.group(2));
            q = m.replaceFirst(" amount ");
        }
        Thing thing = null;
        for (Thing t : things) {
            String name = t.name().toLowerCase(Locale.ENGLISH);
            if ((thing == null || name.length() > thing.name().length()) && Pattern.compile("(?<![\\p{L}\\d])" + Pattern.quote(name) + "(?![\\p{L}\\d])").matcher(q).find()) thing = t;
        }
        if (thing != null) q = q.replace(thing.name().toLowerCase(Locale.ENGLISH), " thing ");
        return new Read(q.replaceAll("\\s+", " ").strip(), amount, months, days, thing);
    }

    private static Long paise(String number, String unit) {
        double times = unit == null ? 1 : unit.startsWith("k") || unit.startsWith("t") ? 1_000 : unit.startsWith("l") ? 1_00_000 : 1_00_00_000;
        double rupees = Double.parseDouble(number.replace(",", "")) * times;
        return rupees > 0 && rupees < 1e9 ? Math.round(rupees * 100) : null;
    }

    /** Small letters, no signs, short forms written out, and small spelling mistakes mended. */
    private static String mend(String text, Collection<Thing> things, Set<String> known) {
        String q = " " + text.toLowerCase(Locale.ENGLISH).replace('’', '\'').replaceAll("[?!.;:\"()]+(?=\\s|$)", " ").replaceAll("(?<=\\d),(?=\\d)", "") + " ";
        Set<String> names = new java.util.HashSet<>();
        for (Thing t : things) names.addAll(List.of(t.name().toLowerCase(Locale.ENGLISH).split("\\s+")));
        List<String> out = new ArrayList<>();
        for (String word : q.strip().split("[\\s,]+")) {
            if (word.isEmpty() || FILLERS.contains(word)) continue;
            String w = SHORT.getOrDefault(word, word);
            boolean fine = known.contains(w) || names.contains(w) || CALENDAR.contains(w) || !w.chars().allMatch(Character::isLetter);
            if (!fine && w.length() >= 3) w = nearest(w, names, w.length() == 3 ? w : nearest(w, CALENDAR, nearest(w, known, w)));
            out.add(w);
        }
        return String.join(" ", out);
    }

    /** One mistake in a short word, two in a long one. When two words are equally near, it is left as it is. */
    private static String nearest(String word, Set<String> known, String otherwise) {
        int best = word.length() >= 8 ? 3 : 2;
        String found = null;
        boolean two = false;
        for (String k : known) {
            if (k.length() < 4 || Math.abs(k.length() - word.length()) >= best) continue;
            int d = apart(word, k);
            if (d < best) {
                best = d;
                found = k;
                two = false;
            } else if (d == best && found != null) {
                two = true;
            }
        }
        return found == null || two ? otherwise : found;
    }

    /** Letters to add, take away, change or swap to get from one word to the other. */
    static int apart(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int change = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + change);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
            }
        }
        return d[a.length()][b.length()];
    }

    private static String capital(String word) {
        return word.substring(0, 1).toUpperCase(Locale.ENGLISH) + word.substring(1);
    }

    /** The days before, as many as in these: to compare this week with last week. */
    public static Days before(Days days) {
        long n = ChronoUnit.DAYS.between(days.from(), days.to()) + 1;
        return new Days(days.from().minusDays(n), days.from().minusDays(1), "the " + (n == 1 ? "day" : n + " days") + " before");
    }
}
