package app.money.push;

import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.notice.NoticeService;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.security.interfaces.ECPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/** Sends new notices to the phones where he turned notifications on. */
@Service
public class PushService {
    private static final Logger log = LoggerFactory.getLogger(PushService.class);

    private record Phone(long id, String endpoint, byte[] key, byte[] secret) {}
    private record Notice(long id, String title, String body, String link) {}

    private final NoticeService notices;
    private final JdbcClient db;
    private final IndiaTime time;
    private final JsonMapper json;
    private final List<String> hosts;
    private final boolean anyUrl;
    private final String subject;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final SecureRandom random = new SecureRandom();

    PushService(NoticeService notices, JdbcClient db, IndiaTime time, JsonMapper json, @Value("${app.push.hosts}") List<String> hosts,
                @Value("${app.push.any-url:false}") boolean anyUrl, @Value("${app.url}") String appUrl) {
        this.notices = notices;
        this.db = db;
        this.time = time;
        this.json = json;
        this.hosts = hosts;
        this.anyUrl = anyUrl;
        this.subject = appUrl.startsWith("https://") ? appUrl : "https://localhost";
    }

    /** The browser needs this to make its address for us. */
    String publicKey() {
        return PushCrypto.base64(PushCrypto.point((ECPublicKey) keys().getPublic()));
    }

    void add(String endpoint, String p256dh, String auth) {
        byte[] key, secret;
        try {
            key = Base64.getUrlDecoder().decode(p256dh);
            secret = Base64.getUrlDecoder().decode(auth);
            PushCrypto.publicKey(key);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PUSH", "This browser sent a key I cannot use.");
        }
        if (secret.length != 16 || !(anyUrl || allowed(endpoint, hosts))) throw new ApiException(HttpStatus.BAD_REQUEST, "PUSH", "This browser's notification service is not known.");
        // Old news is not sent when he turns it on.
        db.sql("update notice set pushed = true where not pushed").update();
        db.sql("insert into push_device (endpoint, p256dh, auth, created_at) values (?, ?, ?, ?) on conflict (endpoint) do update set p256dh = excluded.p256dh, auth = excluded.auth")
                .param(endpoint).param(key).param(secret).param(Timestamp.from(time.now())).update();
    }

    void remove(String endpoint) {
        db.sql("delete from push_device where endpoint = ?").param(endpoint).update();
    }

    /** Every ten minutes in the day, never at night. Less often where a free database wants to sleep. */
    @Scheduled(cron = "${app.push.cron}", zone = "Asia/Kolkata")
    public void sendNew() {
        List<Phone> phones = db.sql("select id, endpoint, p256dh, auth from push_device")
                .query((rs, n) -> new Phone(rs.getLong(1), rs.getString(2), rs.getBytes(3), rs.getBytes(4))).list();
        if (phones.isEmpty()) return;
        notices.collect();
        List<Notice> news = db.sql("select id, title, body, link from notice where not pushed and read_at is null and created_at > ? order by id limit 5")
                .param(Timestamp.from(time.now().minus(Duration.ofDays(1))))
                .query((rs, n) -> new Notice(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4))).list();
        for (Notice notice : news) {
            // Marked first: one lost notification is better than the same one every ten minutes. It stays in the app's list.
            db.sql("update notice set pushed = true where id = ?").param(notice.id()).update();
            byte[] message = json.writeValueAsBytes(Map.of("title", hide(notice.title()), "body", hide(notice.body()), "link", notice.link()));
            for (Phone phone : phones) send(phone, message);
        }
    }

    /** A lock screen is seen by others, so no amounts there. */
    static String hide(String text) {
        return text.replaceAll("₹[\\d,]+(\\.\\d+)?", "₹•••");
    }

    private void send(Phone phone, byte[] message) {
        try {
            URI to = URI.create(phone.endpoint());
            KeyPair ours = keys();
            byte[] salt = new byte[16];
            random.nextBytes(salt);
            String token = PushCrypto.token(to.getScheme() + "://" + to.getAuthority(), time.now().plus(Duration.ofHours(12)).getEpochSecond(), subject, ours.getPrivate());
            var request = HttpRequest.newBuilder(to).timeout(Duration.ofSeconds(10)).header("TTL", "43200").header("Content-Encoding", "aes128gcm")
                    .header("Content-Type", "application/octet-stream").header("Authorization", "vapid t=" + token + ", k=" + publicKey())
                    .POST(HttpRequest.BodyPublishers.ofByteArray(PushCrypto.encrypt(message, phone.key(), phone.secret(), PushCrypto.newKeys(), salt))).build();
            int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status == 404 || status == 410) db.sql("delete from push_device where id = ?").param(phone.id()).update();
            else if (status >= 300) log.warn("The notification service answered {}", status);
        } catch (IOException | GeneralSecurityException e) {
            log.warn("A notification was not sent: {}", e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Only the real services of Apple, Google, Mozilla and Microsoft, so this server cannot be made to call other addresses. */
    static boolean allowed(String endpoint, List<String> hosts) {
        try {
            URI uri = URI.create(endpoint);
            String host = uri.getHost();
            return "https".equals(uri.getScheme()) && host != null && uri.getUserInfo() == null && (uri.getPort() == -1 || uri.getPort() == 443)
                    && hosts.stream().anyMatch(h -> host.equals(h) || host.endsWith("." + h));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private synchronized KeyPair keys() {
        try {
            var saved = db.sql("select public_key, private_key from push_key").query((rs, n) -> List.of(rs.getBytes(1), rs.getBytes(2))).optional();
            if (saved.isPresent()) {
                return new KeyPair(PushCrypto.publicKey(saved.get().getFirst()), KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(saved.get().getLast())));
            }
            KeyPair fresh = PushCrypto.newKeys();
            db.sql("insert into push_key (public_key, private_key) values (?, ?)").param(PushCrypto.point((ECPublicKey) fresh.getPublic())).param(fresh.getPrivate().getEncoded()).update();
            return fresh;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No notification keys", e);
        }
    }
}
