package app.money.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/** The test cases in docs/04-money-rules.md. Amounts are rupees here, for easy reading. */
class UndiyalTest {
    static final LocalDate D1 = LocalDate.of(2027, 1, 1);
    final TreeMap<LocalDate, Long> limits = new TreeMap<>(Map.of(D1, 400L));
    final Map<LocalDate, Long> spent = new HashMap<>();
    final Map<LocalDate, Long> moved = new HashMap<>();
    boolean overspendTakes = true;

    UndiyalTest() {
        long[] byDay = {100, 200, 550, 900, 400, 0};
        for (int i = 0; i < byDay.length; i++) spent.put(D1.plusDays(i), byDay[i]);
    }

    List<Undiyal.Day> days() {
        return Undiyal.days(D1, D1.plusDays(5), limits, spent, moved, overspendTakes, d -> false);
    }

    List<Long> totals() {
        return days().stream().map(Undiyal.Day::total).toList();
    }

    @Test
    void hisOwnExample() {
        assertThat(totals()).containsExactly(300L, 500L, 350L, 0L, 0L, 400L);
        assertThat(days()).extracting(Undiyal.Day::change).containsExactly(300L, 200L, -150L, -350L, 0L, 400L);
        assertThat(days().get(3).over()).isEqualTo(150);
    }

    @Test
    void lateExpenseCorrectsEveryDayAfterIt() {
        spent.merge(D1, 50L, Long::sum);
        assertThat(totals()).startsWith(250L, 450L, 300L, 0L);
    }

    @Test
    void newLimitStartsOnItsDay() {
        limits.put(D1.plusDays(4), 600L);
        assertThat(days().get(4).change()).isEqualTo(200);
        assertThat(days().get(5).change()).isEqualTo(600);
        assertThat(totals().getLast()).isEqualTo(800);
    }

    @Test
    void daysThatShareTheirMoneyLeaveThePotAlone() {
        var days = Undiyal.days(D1, D1.plusDays(5), limits, spent, moved, true, d -> d.isAfter(D1.plusDays(1)));
        assertThat(days).extracting(Undiyal.Day::total).containsExactly(300L, 500L, 500L, 500L, 500L, 500L);
        assertThat(days.get(3).over()).as("900 on a day of 400").isEqualTo(500);
    }

    @Test
    void overspendSwitchOff() {
        overspendTakes = false;
        assertThat(totals()).containsExactly(300L, 500L, 500L, 500L, 500L, 900L);
    }

    @Test
    void movedToSavingsLeavesThePotAndNeverGoesBelowZero() {
        moved.put(D1.plusDays(1), 450L);
        assertThat(totals()).startsWith(300L, 50L, 0L, 0L);
        moved.put(D1.plusDays(1), 9999L);
        assertThat(totals()).startsWith(300L, 0L, 0L);
    }

    @Test
    void nothingBeforeTheStartDay() {
        assertThat(Undiyal.days(D1, D1.minusDays(1), limits, spent, moved, true, d -> false)).isEmpty();
    }
}
