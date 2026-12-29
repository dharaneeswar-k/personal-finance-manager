package app.money.coach;

import app.money.common.Money;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** How the coach talks: a few words, the sum behind them, and where to go next. */
final class Talk {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH), YEAR = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private Talk() {}

    /** One line of a sum. It has an amount, or words. */
    record Line(String name, Long paise, String text) {
        static Line of(String name, long paise) {
            return new Line(name, paise, null);
        }

        /** For an average: paise in it would look exact. */
        static Line near(String name, long paise) {
            return of(name, Math.round(paise / 100.0) * 100);
        }

        static Line of(String name, String text) {
            return new Line(name, null, text);
        }
    }

    record Go(String label, String to) {}

    static String rupees(long paise) {
        return Money.rupees(paise);
    }

    /** Without paise: for numbers that are only near. */
    static String about(long paise) {
        return Money.rupees(Math.round(paise / 100.0) * 100);
    }

    static String day(LocalDate date, LocalDate today) {
        return date.format(date.getYear() == today.getYear() ? DAY : YEAR);
    }

    static String days(long n) {
        return n == 1 ? "1 day" : n + " days";
    }

    static String times(long n) {
        return n == 1 ? "once" : n + " times";
    }

    /** Never "100 in 100": his next weeks can always be different. */
    static String chance(int of100) {
        return of100 >= 99 ? "more than 99 in 100" : of100 <= 1 ? "less than 1 in 100" : of100 + " in 100";
    }

    /** 24 is "2.4". */
    static String tenths(long tenths) {
        return tenths % 10 == 0 ? Long.toString(tenths / 10) : tenths / 10 + "." + Math.abs(tenths % 10);
    }
}
