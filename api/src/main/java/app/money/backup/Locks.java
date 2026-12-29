package app.money.backup;

import app.money.auth.PasswordChanged;
import app.money.backup.Safe.Lock;
import java.util.Optional;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The lock of his backups. It always fits his password of now, so he has only one password to remember. */
@Component
class Locks {
    private final JdbcClient db;

    Locks(JdbcClient db) {
        this.db = db;
    }

    /** password: already checked. */
    Lock of(String password) {
        return saved().orElseGet(() -> save(password));
    }

    Optional<Lock> saved() {
        return db.sql("select salt, rounds, secret from backup_lock").query((rs, n) -> new Lock(rs.getBytes(1), rs.getInt(2), rs.getBytes(3))).optional();
    }

    @EventListener
    void changed(PasswordChanged event) {
        save(event.password());
    }

    private Lock save(String password) {
        Lock lock = Safe.lockFor(password);
        db.sql("insert into backup_lock (salt, rounds, secret) values (?, ?, ?) on conflict (id) do update set salt = excluded.salt, rounds = excluded.rounds, secret = excluded.secret")
                .param(lock.salt()).param(lock.rounds()).param(lock.secret()).update();
        return lock;
    }
}
