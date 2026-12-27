package app.money.auth;

import app.money.auth.Devices.Device;
import jakarta.servlet.http.HttpSession;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Logins, passkeys and the last backup, all shown on one Settings page. */
@RestController
@RequestMapping("/api")
class DeviceController {
    record Passkey(String id, String name, Instant since, Instant lastUsed) {}
    record Backup(Instant at, boolean offSite) {}
    record Safety(List<Device> devices, List<Passkey> passkeys, Backup backup) {}

    private final Devices devices;
    private final JdbcClient db;

    DeviceController(Devices devices, JdbcClient db) {
        this.devices = devices;
        this.db = db;
    }

    @GetMapping("/safety")
    Safety safety(HttpSession session) {
        var passkeys = db.sql("select credential_id, label, created, last_used from user_credentials order by created desc")
                .query((rs, n) -> new Passkey(rs.getString(1), rs.getString(2), utc(rs.getObject(3, LocalDateTime.class)), utc(rs.getObject(4, LocalDateTime.class)))).list();
        var backup = db.sql("select made_at, off_site from backup_log order by id desc limit 1")
                .query((rs, n) -> new Backup(rs.getTimestamp(1).toInstant(), rs.getBoolean(2))).optional().orElse(null);
        return new Safety(devices.list(session.getId()), passkeys, backup);
    }

    @DeleteMapping("/devices/{id}")
    void end(@PathVariable String id, HttpSession session) {
        devices.end(id, session.getId());
    }

    @DeleteMapping("/devices")
    void endOthers(HttpSession session) {
        devices.end(null, session.getId());
    }

    @DeleteMapping("/passkeys/{id}")
    void removePasskey(@PathVariable String id) {
        db.sql("delete from user_credentials where credential_id = ?").param(id).update();
    }

    /** Spring Security saves these in the time zone of the server, which is always UTC here. */
    private static Instant utc(LocalDateTime t) {
        return t == null ? null : t.toInstant(ZoneOffset.UTC);
    }
}
