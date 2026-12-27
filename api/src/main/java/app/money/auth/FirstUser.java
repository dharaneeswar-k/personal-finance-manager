package app.money.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the one user on first run, from environment variables. Does nothing after that. */
@Component
class FirstUser implements ApplicationRunner {
    private final AppUsers users;
    private final PasswordEncoder encoder;
    private final String username;
    private final String password;
    private final String name;

    FirstUser(AppUsers users, PasswordEncoder encoder, @Value("${app.user.username}") String username,
              @Value("${app.user.password}") String password, @Value("${app.user.name}") String name) {
        this.users = users;
        this.encoder = encoder;
        this.username = username;
        this.password = password;
        this.name = name;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.count() > 0) return;
        if (username.isBlank() || password.length() < 10) {
            throw new IllegalStateException("Set APP_USERNAME, and APP_PASSWORD with at least 10 characters, for the first run");
        }
        users.save(new AppUser(username, encoder.encode(password), name.isBlank() ? username : name));
    }
}
