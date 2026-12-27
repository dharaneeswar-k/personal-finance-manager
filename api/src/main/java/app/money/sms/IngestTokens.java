package app.money.sms;

import app.money.common.IndiaTime;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** The iPhone Shortcut's own key. It can only send messages. Only its hash is kept. */
@Component
class IngestTokens {
    private final JdbcClient db;
    private final IndiaTime time;
    private final SecureRandom random = new SecureRandom();

    IngestTokens(JdbcClient db, IndiaTime time) {
        this.db = db;
        this.time = time;
    }

    record State(Instant createdAt, Instant lastUsedAt, String lastResult) {}

    /** Makes a new key and stops the old one. */
    @Transactional
    public String replace() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Timestamp now = Timestamp.from(time.now());
        db.sql("update ingest_token set revoked_at = ? where revoked_at is null").param(now).update();
        db.sql("insert into ingest_token (token_hash, created_at) values (?, ?)").param(hash(token)).param(now).update();
        return token;
    }

    Optional<Long> find(String token) {
        return db.sql("select id from ingest_token where token_hash = ? and revoked_at is null").param(hash(token)).query(Long.class).optional();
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

    static String hash(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
