package app.money.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import app.money.testing.TestClock;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** A real app on a real Postgres, with a clock the test can set. */
@SpringBootTest(properties = {"app.user.username=ravi", "app.user.password=test-password-1", "app.user.name=Ravi", "app.outside.world-bank-on=false", "app.prices.history-on=false"})
@AutoConfigureMockMvc
@ActiveProfiles("e2e")
abstract class ApiTest {
    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    static {
        DB.start();
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcClient db;
    @Autowired TestClock clock;

    @BeforeEach
    void cleanStart() throws Exception {
        at("2027-01-10", "10:00");
        send("POST", "/api/test/reset", null);
    }

    void at(String day, String time) {
        clock.set(LocalDate.parse(day).atTime(LocalTime.parse(time)).atZone(ZoneId.of("Asia/Kolkata")).toInstant());
    }

    Instant now() {
        return clock.instant();
    }

    record Answer(int status, String body) {
        <T> T get(String path) {
            return JsonPath.read(body, path);
        }

        long num(String path) {
            return ((Number) JsonPath.read(body, path)).longValue();
        }
    }

    Answer send(String method, String path, String json) throws Exception {
        var req = request(HttpMethod.valueOf(method), URI.create(path)).with(user("ravi"))
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
        if (json != null) req.contentType(MediaType.APPLICATION_JSON).content(json);
        var res = mvc.perform(req).andReturn().getResponse();
        return new Answer(res.getStatus(), res.getContentAsString());
    }

    Answer home() throws Exception {
        return send("GET", "/api/home", null);
    }

    long category(String name) {
        return db.sql("select id from category where name = ? order by kind limit 1").param(name).query(Long.class).single();
    }

    long account(String name) {
        return db.sql("select id from account where name = ?").param(name).query(Long.class).single();
    }

    long balance(String name) throws Exception {
        Answer a = send("GET", "/api/accounts", null);
        return ((Number) a.<java.util.List<Object>>get("$[?(@.name=='" + name + "')].balancePaise").getFirst()).longValue();
    }

    Answer add(String type, long rupees, String account, String category, String more) throws Exception {
        return send("POST", "/api/transactions", """
                {"type":"%s","amountPaise":%d,"accountId":%d%s%s}""".formatted(type, rupees * 100, account(account),
                category == null ? "" : ",\"categoryId\":" + category(category), more));
    }
}
