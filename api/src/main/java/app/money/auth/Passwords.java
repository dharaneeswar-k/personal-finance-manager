package app.money.auth;

import app.money.common.ApiException;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** His one password: asked again before something important, and changed here. */
@Service
public class Passwords {
    static final int SHORTEST = 10;
    private static final int MOST_BYTES = 72; // bcrypt reads no more
    private static final Logger log = LoggerFactory.getLogger(Passwords.class);
    private final AppUsers users;
    private final PasswordEncoder encoder;
    private final LoginThrottle throttle;
    private final Devices devices;
    private final ApplicationEventPublisher events;

    Passwords(AppUsers users, PasswordEncoder encoder, LoginThrottle throttle, Devices devices, ApplicationEventPublisher events) {
        this.users = users;
        this.encoder = encoder;
        this.throttle = throttle;
        this.devices = devices;
        this.events = events;
    }

    /** Wrong tries count together with those of the login page. */
    public void check(String password, String address) {
        throttle.check(address);
        if (!encoder.matches(password, users.theUser().getPasswordHash())) {
            throttle.wrong(address);
            throw ApiException.bad("WRONG_PASSWORD", "This is not your password. Try again.");
        }
        throttle.right(address);
    }

    /** Every other device has to log in again. */
    @Transactional
    void change(String now, String next, String address, String session) {
        check(now, address);
        if (next.strip().length() < SHORTEST) throw ApiException.bad("SHORT", "Use " + SHORTEST + " characters or more.");
        if (next.getBytes(StandardCharsets.UTF_8).length > MOST_BYTES) throw ApiException.bad("LONG", "This is too long. Use up to " + MOST_BYTES + " letters.");
        if (next.equals(now)) throw ApiException.bad("SAME", "This is your old password. Choose a new one.");
        AppUser user = users.theUser();
        user.setPasswordHash(encoder.encode(next));
        users.save(user);
        devices.end(null, session);
        events.publishEvent(new PasswordChanged(next));
        log.info("The password was changed in the app");
    }
}
