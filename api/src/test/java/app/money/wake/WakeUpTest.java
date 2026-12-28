package app.money.wake;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class WakeUpTest {
    @Test
    void aWeekendWaitsForFridaysPrice() {
        LocalDate friday = LocalDate.of(2027, 1, 8);
        assertThat(WakeUp.lastWorkingDay(friday)).isEqualTo(friday.minusDays(1));
        assertThat(WakeUp.lastWorkingDay(friday.plusDays(1))).isEqualTo(friday);
        assertThat(WakeUp.lastWorkingDay(friday.plusDays(2))).isEqualTo(friday);
        assertThat(WakeUp.lastWorkingDay(friday.plusDays(3))).isEqualTo(friday);
    }
}
