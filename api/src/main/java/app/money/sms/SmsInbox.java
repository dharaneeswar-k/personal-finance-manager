package app.money.sms;

import app.money.common.IndiaTime;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Remembers which messages came in, by hash. Text is kept, masked, only when no parser could read it. */
@Component
public class SmsInbox {
    private final JdbcClient db;
    private final IndiaTime time;

    SmsInbox(JdbcClient db, IndiaTime time) {
        this.db = db;
        this.time = time;
    }

    /** text is null once it is 30 days old. */
    public record Unread(long id, String bank, String text, Instant receivedAt) {}

    /** His two automations can send the same message at the same moment. One waits here for the other. */
    void lock() {
        db.sql("select pg_advisory_xact_lock(7201)").query((rs, n) -> 0).single();
    }

    boolean seenInLastTwoMinutes(String hash) {
        return db.sql("select exists (select 1 from sms_inbox where content_hash = ? and received_at >= ?)")
                .param(hash).param(Timestamp.from(time.now().minus(Duration.ofMinutes(2)))).query(Boolean.class).single();
    }

    void parsed(String hash, String bank, int version, long txnId) {
        save(hash, bank, "PARSED", null, version, txnId);
    }

    void unread(String hash, String bank, int version, String text) {
        save(hash, bank, "UNKNOWN", SmsText.mask(text), version, null);
    }

    private void save(String hash, String bank, String status, String masked, int version, Long txnId) {
        db.sql("insert into sms_inbox (content_hash, bank_code, status, masked_text, parser_version, txn_id, received_at) values (:h, :b, :s, :m, :v, :t, :at)")
                .param("h", hash).param("b", bank).param("s", status).param("m", masked, Types.VARCHAR).param("v", version)
                .param("t", txnId, Types.BIGINT).param("at", Timestamp.from(time.now())).update();
    }

    public long countUnread() {
        return db.sql("select count(*) from sms_inbox where status = 'UNKNOWN'").query(Long.class).single();
    }

    List<Unread> unread() {
        return db.sql("select id, bank_code, masked_text, received_at from sms_inbox where status = 'UNKNOWN' order by received_at desc, id desc")
                .query((rs, n) -> new Unread(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getTimestamp(4).toInstant())).list();
    }

    void done(long id) {
        db.sql("update sms_inbox set status = 'IGNORED', masked_text = null where id = ? and status = 'UNKNOWN'").param(id).update();
    }

    @Scheduled(cron = "0 20 3 * * *", zone = "Asia/Kolkata")
    public void forgetOldText() {
        db.sql("update sms_inbox set masked_text = null where masked_text is not null and received_at < ?")
                .param(Timestamp.from(time.now().minus(Duration.ofDays(30)))).update();
    }
}
