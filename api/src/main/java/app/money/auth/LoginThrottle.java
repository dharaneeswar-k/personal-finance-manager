package app.money.auth;

import app.money.common.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** After 5 wrong passwords from one address, each further one doubles the wait: 30 s up to 15 min. */
@Component
class LoginThrottle {
    private static final int FREE_TRIES = 5;
    private static final Duration LONGEST = Duration.ofMinutes(15);
    private static final int MAX_ADDRESSES = 10_000;

    private record Tries(int wrong, Instant waitUntil) {}

    private final Clock clock;
    private final Map<String, Tries> byAddress = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Tries> eldest) {
            return size() > MAX_ADDRESSES;
        }
    };

    LoginThrottle(Clock clock) {
        this.clock = clock;
    }

    synchronized void check(String address) {
        Tries tries = byAddress.get(address);
        if (tries != null && clock.instant().isBefore(tries.waitUntil())) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "WAIT", "Too many wrong tries. Wait a few minutes, then try again.");
        }
    }

    synchronized void wrong(String address) {
        Tries before = byAddress.remove(address);
        int wrong = before == null ? 1 : before.wrong() + 1;
        Duration wait = Duration.ZERO;
        if (wrong >= FREE_TRIES) {
            wait = Duration.ofSeconds(30L << Math.min(wrong - FREE_TRIES, 6));
            if (wait.compareTo(LONGEST) > 0) wait = LONGEST;
        }
        byAddress.put(address, new Tries(wrong, clock.instant().plus(wait)));
    }

    synchronized void right(String address) {
        byAddress.remove(address);
    }
}
