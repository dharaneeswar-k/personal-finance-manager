package app.money.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MonthPeriodTest {
    @ParameterizedTest
    @CsvSource({
        "2027-01-15, 1, 2027-01-01, 2027-01-31",
        "2027-01-15, 25, 2026-12-25, 2027-01-24",
        "2027-01-25, 25, 2027-01-25, 2027-02-24",
        "2027-02-27, 31, 2027-01-31, 2027-02-27",
        "2027-02-28, 31, 2027-02-28, 2027-03-30",
        "2028-02-29, 30, 2028-02-29, 2028-03-29"
    })
    void contains(LocalDate day, int start, LocalDate from, LocalDate to) {
        assertThat(MonthPeriod.containing(day, start)).isEqualTo(new MonthPeriod(from, to));
    }
}
