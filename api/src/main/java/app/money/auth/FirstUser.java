package app.money.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the one user on first run, from environment variables. Does nothing after that, unless app.user.follow is on:
 * on a host without a command line, a new password in its settings is the only way to change it.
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

    public FirstUser(AppUsers users, PasswordEncoder encoder, @Value("${app.user.username}") String username,
              @Value("${app.user.password}") String password, @Value("${app.user.name}") String name,
              @Value("${app.user.follow:false}") boolean follow, JdbcClient db) {
        this.users = users;
        this.encoder = encoder;
        this.username = username;
        this.password = password;
        this.name = name;
        this.follow = follow;
        this.db = db;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() > 0) {
            if (follow) changePassword();
            return;
        }
        if (username.isBlank() || password.length() < 10) {
            throw new IllegalStateException("Set APP_USERNAME, and APP_PASSWORD with at least 10 characters, for the first run");
        }
        users.save(new AppUser(username, encoder.encode(password), name.isBlank() ? username : name));
    }

    private void changePassword() {
        AppUser user = users.theUser();
        if (password.length() < 10 || encoder.matches(password, user.getPasswordHash())) return;
        user.setPasswordHash(encoder.encode(password));
        users.save(user);
        db.sql("delete from spring_session").update(); // log out everywhere
    }
}
