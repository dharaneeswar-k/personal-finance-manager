package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;

import app.money.auth.AppUsers;
import app.money.auth.FirstUser;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** On a real port, because cookies and saved logins do not exist in the mock one. Logins on several devices, and notifications. Passkeys are tested in the browser, with a real one made by Chromium. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {"app.user.username=ravi", "app.user.password=test-password-1", "app.user.name=Ravi"})
class SafetyTest extends ApiTest {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    @LocalServerPort int port;

    private static final String PHONE = "Mozilla/5.0 (iPhone; CPU iPhone OS 19_0 like Mac OS X) Version/19.0 Mobile/15E148 Safari/604.1";
    private static final String LAPTOP = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Chrome/140.0 Safari/537.36";

    @Test
    void heSeesHisLoginsAndEndsOne() throws Exception {
        String phone = login(PHONE), laptop = login(LAPTOP);
        Answer list = with(phone, "GET", "/api/safety", null);
        assertThat(list.<List<String>>get("$.devices[*].name")).containsExactly("iPhone, Safari", "Mac, Chrome");
        assertThat(list.<List<Boolean>>get("$.devices[*].current")).containsExactly(true, false);
        assertThat(list.body()).doesNotContain(new String(java.util.Base64.getDecoder().decode(laptop.substring(laptop.indexOf('=') + 1))));

        with(phone, "DELETE", "/api/devices/" + list.get("$.devices[1].id"), null);
        assertThat(with(laptop, "GET", "/api/home", null).status()).isEqualTo(401);
        assertThat(with(phone, "GET", "/api/home", null).status()).isEqualTo(200);

        String again = login(LAPTOP);
        with(phone, "DELETE", "/api/devices", null);
        assertThat(with(again, "GET", "/api/home", null).status()).isEqualTo(401);
        with(phone, "POST", "/api/auth/logout", null);
        assertThat(with(phone, "GET", "/api/home", null).status()).isEqualTo(401);
    }

    @Test
    void aNewPasswordInTheSettingsLogsOutEverywhere(@Autowired AppUsers users, @Autowired PasswordEncoder encoder) throws Exception {
        String phone = login(PHONE);
        String before = users.theUser().getPasswordHash();
        start(users, encoder, "test-password-1", true);
        start(users, encoder, "short", true);
        start(users, encoder, "another-password-2", false);
        assertThat(users.theUser().getPasswordHash()).isEqualTo(before);
        assertThat(with(phone, "GET", "/api/home", null).status()).isEqualTo(200);
        try {
            start(users, encoder, "another-password-2", true);
            assertThat(encoder.matches("another-password-2", users.theUser().getPasswordHash())).isTrue();
            assertThat(with(phone, "GET", "/api/home", null).status()).isEqualTo(401);
        } finally {
            start(users, encoder, "test-password-1", true);
        }
    }

    /** The host only wins with a new password. Without that rule, every restart would undo what he chose in the app. */
    @Test
    void aPasswordChangedInTheAppStaysAfterARestart(@Autowired AppUsers users, @Autowired PasswordEncoder encoder) throws Exception {
        String phone = login(PHONE), laptop = login(LAPTOP);
        start(users, encoder, "test-password-1", true);
        try {
            assertThat(with(phone, "POST", "/api/auth/password", "{\"now\":\"test-password-1\",\"next\":\"chosen in the app\"}").status()).isEqualTo(200);
            assertThat(with(phone, "GET", "/api/home", null).status()).as("this phone stays in").isEqualTo(200);
            assertThat(with(laptop, "GET", "/api/home", null).status()).as("the others log in again").isEqualTo(401);
            start(users, encoder, "test-password-1", true);
            assertThat(encoder.matches("chosen in the app", users.theUser().getPasswordHash())).isTrue();
            assertThat(with(phone, "GET", "/api/home", null).status()).isEqualTo(200);
            start(users, encoder, "forgot it, new one", true);
            assertThat(encoder.matches("forgot it, new one", users.theUser().getPasswordHash())).isTrue();
            assertThat(with(phone, "GET", "/api/home", null).status()).isEqualTo(401);
        } finally {
            start(users, encoder, "test-password-1", true);
        }
    }

    private void start(AppUsers users, PasswordEncoder encoder, String password, boolean follow) {
        new FirstUser(users, encoder, "ravi", password, "Ravi", follow, db, event -> { }).run(null);
    }

    @Test
    void anUnreadableLoginOnlyLogsOut() throws Exception {
        String phone = login(PHONE);
        db.sql("update spring_session_attributes set attribute_bytes = 'x'::bytea").update();
        assertThat(with(phone, "GET", "/api/home", null).status()).isEqualTo(401);
    }

    @Test
    void passkeysNeedTheRightPlaceAndALogin() throws Exception {
        assertThat(with(null, "POST", "/webauthn/register/options", null).status()).as("no login, no new passkey").isEqualTo(400);
        assertThat(with(null, "POST", "/webauthn/authenticate/options", null).<String>get("$.rpId")).isEqualTo("localhost");
        assertThat(with(null, "POST", "/login/webauthn", "{}").status()).isEqualTo(401);
    }

    private static final List<String> RECEIVED = new CopyOnWriteArrayList<>();
    private static final HttpServer SERVICE = start();

    private static HttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/", x -> {
                int size = x.getRequestBody().readAllBytes().length;
                RECEIVED.add(x.getRequestURI().getPath() + " " + x.getRequestHeaders().getFirst("Content-Encoding") + " " + (size > 100)
                        + " " + x.getRequestHeaders().getFirst("Authorization").startsWith("vapid t="));
                x.sendResponseHeaders(x.getRequestURI().getPath().equals("/gone") ? 410 : 201, -1);
                x.close();
            });
            server.start();
            return server;
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void anyAddress(DynamicPropertyRegistry registry) {
        registry.add("app.push.any-url", () -> true);
    }

    @Test
    void aNoticeIsSentOnceAndADeadPhoneIsForgotten() throws Exception {
        RECEIVED.clear();
        String bill = "{\"name\":\"%s\",\"amountPaise\":100,\"categoryId\":%d,\"accountId\":%d,\"repeats\":\"MONTHLY\",\"nextDue\":\"2027-01-11\",\"remindDays\":3}";
        send("POST", "/api/bills", bill.formatted("Old news", category("Bills"), account("ICICI")));
        send("GET", "/api/notices", null);
        on("/phone");
        on("/gone");
        send("POST", "/api/test/push", null);
        assertThat(RECEIVED).as("nothing new since he turned it on").isEmpty();
        send("POST", "/api/bills", bill.formatted("Rent", category("Bills"), account("ICICI")));
        send("POST", "/api/test/push", null);
        send("POST", "/api/test/push", null);
        assertThat(RECEIVED).containsExactly("/phone aes128gcm true true", "/gone aes128gcm true true");
        assertThat(db.sql("select count(*) from push_device").query(Long.class).single()).isEqualTo(1);
    }

    private void on(String path) throws Exception {
        Answer a = send("POST", "/api/push/on", "{\"endpoint\":\"http://127.0.0.1:%d%s\",\"p256dh\":\"%s\",\"auth\":\"BTBZMqHH6r4Tts7J_aSIgg\"}"
                .formatted(SERVICE.getAddress().getPort(), path, send("GET", "/api/push/key", null).<String>get("$.key")));
        assertThat(a.status()).isEqualTo(200);
    }

    private String login(String agent) throws Exception {
        var res = HTTP.send(to("/api/auth/login").header("User-Agent", agent).header("Cookie", "XSRF-TOKEN=t")
                .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"ravi\",\"password\":\"test-password-1\"}")).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(res.statusCode()).isEqualTo(200);
        String cookie = res.headers().allValues("Set-Cookie").stream().filter(h -> h.startsWith("money_session=")).findFirst().orElseThrow();
        assertThat(cookie).contains("HttpOnly", "Secure", "SameSite=Lax", "Max-Age=2592000");
        return cookie.substring(0, cookie.indexOf(';'));
    }

    private Answer with(String session, String method, String path, String body) throws Exception {
        var res = HTTP.send(to(path).header("Cookie", "XSRF-TOKEN=t" + (session == null ? "" : "; " + session))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        return new Answer(res.statusCode(), res.body());
    }

    private HttpRequest.Builder to(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).header("X-XSRF-TOKEN", "t").header("Content-Type", "application/json");
    }
}
