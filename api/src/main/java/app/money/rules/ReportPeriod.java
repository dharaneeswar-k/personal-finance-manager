package app.money.rules;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

/** The days a report covers, and the pieces of its chart. A month and a year follow his own month start. */
public record ReportPeriod(Kind kind, LocalDate from, LocalDate to, List<Piece> pieces) {
    public enum Kind { WEEK, MONTH, YEAR }

    public record Piece(LocalDate from, LocalDate to) {}

    public static ReportPeriod containing(Kind kind, LocalDate day, int startDay) {
        return switch (kind) {
            case WEEK -> {
                LocalDate monday = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                yield new ReportPeriod(kind, monday, monday.plusDays(6), steps(monday, monday.plusDays(6), 1));
            }
            case MONTH -> {
                MonthPeriod m = MonthPeriod.containing(day, startDay);
                yield new ReportPeriod(kind, m.from(), m.to(), steps(m.from(), m.to(), 7));
            }
            case YEAR -> {
                List<Piece> months = new ArrayList<>();
                int year = MonthPeriod.containing(day, startDay).from().getYear();
                MonthPeriod m = MonthPeriod.containing(LocalDate.of(year, 1, 31), startDay);
                while (m.from().getYear() == year) {
                    months.add(new Piece(m.from(), m.to()));
                    m = MonthPeriod.containing(m.to().plusDays(1), startDay);
                }
                yield new ReportPeriod(kind, months.getFirst().from(), months.getLast().to(), months);
            }
        };
    }

    private static List<Piece> steps(LocalDate from, LocalDate to, int days) {
        List<Piece> out = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(days)) {
            LocalDate end = d.plusDays(days - 1L);
            out.add(new Piece(d, end.isAfter(to) ? to : end));
        }
        return out;
    }
}
