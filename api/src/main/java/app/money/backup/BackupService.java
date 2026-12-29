package app.money.backup;

import app.money.auth.Passwords;
import app.money.backup.BackupFile.About;
import app.money.backup.BackupFile.Content;
import app.money.common.ApiException;
import app.money.common.DataReplaced;
import app.money.common.IndiaTime;
import app.money.common.Keys;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Everything he has, in one locked file: saved by hand, fetched every night, and put back on any server. */
@Service
class BackupService {
    private static final Logger log = LoggerFactory.getLogger(BackupService.class);
    private final BackupFile files;
    private final Tables tables;
    private final Locks locks;
    private final Passwords passwords;
    private final JdbcClient db;
    private final IndiaTime time;
    private final ApplicationEventPublisher events;
    private final LocalDate databaseEnds;

    BackupService(BackupFile files, Tables tables, Locks locks, Passwords passwords, JdbcClient db, IndiaTime time, ApplicationEventPublisher events,
                  @Value("${app.database-ends-on:}") String databaseEnds) {
        this.files = files;
        this.tables = tables;
        this.locks = locks;
        this.passwords = passwords;
        this.db = db;
        this.time = time;
        this.events = events;
        this.databaseEnds = databaseEnds.isBlank() ? null : LocalDate.parse(databaseEnds.strip());
    }

    enum Kind { SERVER, HAND, NIGHTLY }

    record Last(Instant at, Kind kind, boolean offSite) {}

    /** nightly: the script has its key. databaseEndsOn: a free database that its host deletes on that day, or null. */
    record View(Last last, Instant nightlySince, Last lastNightly, LocalDate databaseEndsOn, long entries) {}

    @Transactional(readOnly = true)
    public View view() {
        return new View(last("").orElse(null), db.sql("select created_at from backup_token").query((rs, n) -> rs.getTimestamp(1).toInstant()).optional().orElse(null),
                last("where kind = 'NIGHTLY'").orElse(null), databaseEnds, entries());
    }

    private Optional<Last> last(String which) {
        return db.sql("select made_at, kind, off_site from backup_log " + which + " order by made_at desc, id desc limit 1")
                .query((rs, n) -> new Last(rs.getTimestamp(1).toInstant(), Kind.valueOf(rs.getString(2)), rs.getBoolean(3))).optional();
    }

    long entries() {
        return db.sql("select count(*) from txn where deleted_at is null and type <> 'TRANSFER_IN'").query(Long.class).single();
    }

    byte[] byHand(String password, String address) {
        passwords.check(password, address);
        byte[] file = Safe.close(files.write(time.now()), locks.of(password));
        note(file.length, Kind.HAND);
        return file;
    }

    /** A new key for the nightly script. The old one stops. */
    @Transactional
    public String nightlyKey(String password, String address) {
        passwords.check(password, address);
        locks.of(password);
        String key = Keys.make();
        db.sql("insert into backup_token (token_hash, created_at) values (?, ?) on conflict (id) do update set token_hash = excluded.token_hash, created_at = excluded.created_at")
                .param(Keys.hash(key)).param(Timestamp.from(time.now())).update();
        return key;
    }

    void stopNightly() {
        db.sql("delete from backup_token").update();
    }

    boolean isNightlyKey(String key) {
        return !key.isEmpty() && db.sql("select count(*) from backup_token where token_hash = ?").param(Keys.hash(key)).query(Integer.class).single() == 1;
    }

    byte[] nightly() {
        return Safe.close(files.write(time.now()), locks.saved().orElseThrow());
    }

    /** Only when the script says that the file is safe in his Drive. */
    void nightlyIsSafe(long size) {
        note(size, Kind.NIGHTLY);
        log.info("The nightly backup is in his Drive, {} KB", size / 1024);
    }

    private void note(long size, Kind kind) {
        db.sql("insert into backup_log (made_at, size_bytes, off_site, kind) values (?, ?, true, ?)").param(Timestamp.from(time.now())).param(size).param(kind.name()).update();
    }

    record Look(Instant madeAt, long entries, LocalDate lastDay, long entriesNow) {}

    Look look(byte[] file, String password) {
        About a = open(file, password).about();
        return new Look(a.madeAt(), a.entries(), a.lastDay(), entries());
    }

    long putBack(byte[] file, String password) {
        Content content = open(file, password);
        files.putBack(content);
        events.publishEvent(new DataReplaced());
        log.info("A backup of {} was put back, {} entries", IndiaTime.dayOf(content.about().madeAt()), content.about().entries());
        return content.about().entries();
    }

    private Content open(byte[] file, String password) {
        try {
            Content content = files.read(Safe.open(file, password));
            if (content.about().format() > BackupFile.FORMAT || content.about().version() > tables.version()) {
                throw ApiException.bad("NEWER", "This backup was made by a newer version of the app. Update the app first.");
            }
            return content;
        } catch (Safe.WrongPassword e) {
            throw ApiException.bad("WRONG_PASSWORD", "This password does not open it. Use the password you had when you made this backup. If it still does not open, take an older file.");
        } catch (Safe.NotABackup e) {
            throw ApiException.bad("NOT_A_BACKUP", "This file is not a backup of this app. Choose a file that ends with .moneybackup.");
        }
    }
}
