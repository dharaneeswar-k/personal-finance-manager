package app.money.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;

/** Where he is logged in now. */
@Service
class Devices {
    /** Set when a login is first used. */
    static final String NAME = "device";

    record Device(String id, String name, Instant since, Instant lastUsed, boolean current) {}

    private final FindByIndexNameSessionRepository<? extends Session> sessions;
    private final AppUsers users;

    Devices(FindByIndexNameSessionRepository<? extends Session> sessions, AppUsers users) {
        this.sessions = sessions;
        this.users = users;
    }

    List<Device> list(String current) {
        return all().stream().map(s -> new Device(hash(s.getId()), name(s), s.getCreationTime(), s.getLastAccessedTime(), s.getId().equals(current)))
                .sorted(Comparator.comparing(Device::current).thenComparing(Device::lastUsed).reversed()).toList();
    }

    /** id is null: every login except this one. */
    void end(String id, String current) {
        for (Session s : all()) {
            if (id == null ? !s.getId().equals(current) : hash(s.getId()).equals(id)) sessions.deleteById(s.getId());
        }
    }

    private List<Session> all() {
        return List.copyOf(sessions.findByPrincipalName(users.theUser().getUsername()).values());
    }

    private static String name(Session s) {
        String name = s.getAttribute(NAME);
        return name == null ? "Unknown device" : name;
    }

    /** The real id is the login itself, so it never leaves the server. */
    private static String hash(String id) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(id.getBytes(StandardCharsets.UTF_8)), 0, 12);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** "iPhone, Safari". Only for him to recognise it. */
    static String describe(String agent) {
        String a = agent == null ? "" : agent;
        String device = a.contains("iPhone") ? "iPhone" : a.contains("iPad") ? "iPad" : a.contains("Android") ? "Android" : a.contains("Mac OS") ? "Mac"
                : a.contains("Windows") ? "Windows" : a.contains("Linux") ? "Linux" : "Unknown device";
        String browser = a.contains("Edg/") ? "Edge" : a.contains("Firefox/") || a.contains("FxiOS") ? "Firefox" : a.contains("Chrome/") || a.contains("CriOS") ? "Chrome"
                : a.contains("Safari/") ? "Safari" : "";
        return browser.isEmpty() ? device : device + ", " + browser;
    }
}
