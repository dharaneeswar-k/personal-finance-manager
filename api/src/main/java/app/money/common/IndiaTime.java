package app.money.common;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.stereotype.Component;

/** The only place that decides what "today" is. */
@Component
public class IndiaTime {
    public static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private final Clock clock;

    public IndiaTime(Clock clock) {
        this.clock = clock;
    }

    public Instant now() {
        return clock.instant();
    }

    public LocalDate today() {
        return dayOf(now());
    }

    public static LocalDate dayOf(Instant instant) {
        return instant.atZone(ZONE).toLocalDate();
    }
}
