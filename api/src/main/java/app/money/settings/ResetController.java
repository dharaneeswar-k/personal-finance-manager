package app.money.settings;

import app.money.auth.Passwords;
import app.money.common.DataReplaced;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Empties the app, like on the first day. All of it happens or none of it. */
@RestController
class ResetController {
    private static final Logger log = LoggerFactory.getLogger(ResetController.class);
    private final Passwords passwords;
    private final JdbcTemplate db;
    private final TransactionTemplate transaction;
    private final ApplicationEventPublisher events;
    private final String sql;

    ResetController(Passwords passwords, JdbcTemplate db, TransactionTemplate transaction, ApplicationEventPublisher events) throws IOException {
        this.passwords = passwords;
        this.events = events;
        this.db = db;
        this.transaction = transaction;
        this.sql = new ClassPathResource("db/reset.sql").getContentAsString(StandardCharsets.UTF_8);
    }

    record Reset(@NotBlank(message = "Type your password.") String password) {}

    @PostMapping("/api/settings/reset")
    void reset(@Valid @RequestBody Reset body, HttpServletRequest request) {
        passwords.check(body.password(), request.getRemoteAddr());
        transaction.executeWithoutResult(t -> db.execute(sql));
        events.publishEvent(new DataReplaced());
        log.info("He reset his data");
    }
}
