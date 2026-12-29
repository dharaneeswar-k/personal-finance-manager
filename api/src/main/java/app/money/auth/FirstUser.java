package app.money.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the one user on first run, from environment variables. Does nothing after that, unless app.user.follow is on:
 * on a host without a command line, a new password in its settings is the way back in when he forgot his own.
 * A password he changed in the app stays, as long as the one in the host's settings stays the same.
 */
@Component
public class FirstUser implements ApplicationRunner {
    private final AppUsers users;
    private final PasswordEncoder encoder;
    private final String username;
    private final String password;
    private final String name;
    private final boolean follow;
    private final JdbcClient db;
    private final ApplicationEventPublisher events;

    public FirstUser(AppUsers users, PasswordEncoder encoder, @Value("${app.user.username}") String username,
              @Value("${app.user.password}") String password, @Value("${app.user.name}") String name,
              @Value("${app.user.follow:false}") boolean follow, JdbcClient db, ApplicationEventPublisher events) {
        this.users = users;
        this.encoder = encoder;
        this.username = username;
        this.password = password;
        this.name = name;
        this.follow = follow;
        this.db = db;
        this.events = events;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() > 0) {
            if (follow) followHost();
            return;
        }
        if (username.isBlank() || password.length() < Passwords.SHORTEST) {
            throw new IllegalStateException("Set APP_USERNAME, and APP_PASSWORD with at least 10 characters, for the first run");
        }
        String hash = encoder.encode(password);
        AppUser user = new AppUser(username, hash, name.isBlank() ? username : name);
        user.setHostPasswordHash(hash);
        users.save(user);
    }

    private void followHost() {
        AppUser user = users.theUser();
        String last = user.getHostPasswordHash();
        if (password.length() < Passwords.SHORTEST || last != null && encoder.matches(password, last)) return;
        boolean same = last == null && encoder.matches(password, user.getPasswordHash());
        String hash = same ? user.getPasswordHash() : encoder.encode(password);
        user.setPasswordHash(hash);
        user.setHostPasswordHash(hash);
        users.save(user);
        if (same) return;
        db.sql("delete from spring_session").update(); // log out everywhere
        events.publishEvent(new PasswordChanged(password));
    }
}
