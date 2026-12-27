package app.money.rules;

import java.time.LocalDate;
import java.time.YearMonth;

/** A month that may start on any day. If that day does not exist, the last day of the month is used. */
public record MonthPeriod(LocalDate from, LocalDate to) {

    public static MonthPeriod containing(LocalDate day, int startDay) {
        LocalDate start = startIn(YearMonth.from(day), startDay);
        if (day.isBefore(start)) start = startIn(YearMonth.from(day).minusMonths(1), startDay);
        return new MonthPeriod(start, startIn(YearMonth.from(start).plusMonths(1), startDay).minusDays(1));
    }

    private static LocalDate startIn(YearMonth month, int startDay) {
        return month.atDay(Math.min(startDay, month.lengthOfMonth()));
    }
}
