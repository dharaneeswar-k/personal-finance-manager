package app.money.notice;

import app.money.common.IndiaTime;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Collects what the sources have to say, and keeps it for the bell. */
@Service
public class NoticeService {
    private static final Logger log = LoggerFactory.getLogger(NoticeService.class);
    private final List<NoticeSource> sources;
    private final JdbcClient db;
    private final IndiaTime time;

    NoticeService(List<NoticeSource> sources, JdbcClient db, IndiaTime time) {
        this.sources = sources;
        this.db = db;
        this.time = time;
    }

    public record Notice(long id, String title, String body, String link, Instant at, boolean unread) {}

    /** One broken source must not silence the others. */
    @Transactional
    public void collect() {
        Timestamp now = Timestamp.from(time.now());
        for (NoticeSource source : sources) {
            try {
                for (var d : source.drafts(time.today())) {
                    db.sql("insert into notice (notice_key, title, body, link, created_at) values (?, ?, ?, ?, ?) on conflict (notice_key) do nothing")
                            .param(d.key()).param(d.title()).param(d.body()).param(d.link()).param(now).update();
                }
            } catch (ArithmeticException | IllegalStateException | NullPointerException e) {
                log.error("{} could not make notices: {}", source.getClass().getSimpleName(), e.getClass().getSimpleName());
            }
        }
    }

    @Transactional(readOnly = true)
    public List<Notice> list() {
        return db.sql("select id, title, body, link, created_at, read_at from notice where created_at > ? order by created_at desc, id desc limit 100")
                .param(Timestamp.from(time.now().minus(Duration.ofDays(60))))
                .query((rs, n) -> new Notice(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getTimestamp(5).toInstant(), rs.getTimestamp(6) == null)).list();
    }

    public long unread() {
        return db.sql("select count(*) from notice where read_at is null").query(Long.class).single();
    }

    @Transactional
    public void readAll() {
        db.sql("update notice set read_at = ? where read_at is null").param(Timestamp.from(time.now())).update();
    }
}
