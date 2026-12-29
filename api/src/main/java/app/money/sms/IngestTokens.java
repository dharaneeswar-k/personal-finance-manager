package app.money.sms;

import app.money.common.IndiaTime;
import app.money.common.Keys;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** The iPhone Shortcut's own key. It can only send messages. Only its hash is kept. */
@Component
class IngestTokens {
    private final JdbcClient db;
    private final IndiaTime time;

    IngestTokens(JdbcClient db, IndiaTime time) {
        this.db = db;
        this.time = time;
    }

    record State(Instant createdAt, Instant lastUsedAt, String lastResult) {}

    /** Makes a new key and stops the old one. */
    @Transactional
    public String replace() {
        String token = Keys.make();
        Timestamp now = Timestamp.from(time.now());
        db.sql("update ingest_token set revoked_at = ? where revoked_at is null").param(now).update();
        db.sql("insert into ingest_token (token_hash, created_at) values (?, ?)").param(Keys.hash(token)).param(now).update();
        return token;
    }

    Optional<Long> find(String token) {
        return db.sql("select id from ingest_token where token_hash = ? and revoked_at is null").param(Keys.hash(token)).query(Long.class).optional();
    }

    void used(long id, String result) {
        db.sql("update ingest_token set last_used_at = ?, last_result = ? where id = ?")
                .param(Timestamp.from(time.now())).param(result).param(id).update();
    }

    Optional<State> state() {
        return db.sql("select created_at, last_used_at, last_result from ingest_token where revoked_at is null")
                .query((rs, n) -> new State(rs.getTimestamp(1).toInstant(),
                        rs.getTimestamp(2) == null ? null : rs.getTimestamp(2).toInstant(), rs.getString(3))).optional();
    }
}
