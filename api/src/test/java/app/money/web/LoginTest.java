package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import jakarta.servlet.http.Cookie;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

class LoginTest extends ApiTest {

    /** Uses the real cookie and header, not the test shortcut. */
    MockHttpServletResponse login(String password, String ip) throws Exception {
        Cookie token = mvc.perform(get("/api/auth/me")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(token).isNotNull();
        return mvc.perform(post("/api/auth/login").cookie(token).header("X-XSRF-TOKEN", token.getValue())
                .with(r -> { r.setRemoteAddr(ip); return r; })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"ravi\",\"password\":\"" + password + "\"}")).andReturn().getResponse();
    }

    @Test
    void refusedWithoutLogin() throws Exception {
        for (String path : new String[] {"/api/home", "/api/transactions", "/api/accounts", "/api/settings", "/api/undiyal", "/api/auth/me"}) {
            var res = mvc.perform(get(path)).andReturn().getResponse();
            assertThat(res.getStatus()).as(path).isEqualTo(401);
            assertThat(res.getContentAsString()).contains("LOGIN_NEEDED");
        }
    }

    @Test
    void rightPasswordOpensASession() throws Exception {
        Cookie token = mvc.perform(get("/api/auth/me")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        var opened = mvc.perform(post("/api/auth/login").cookie(token).header("X-XSRF-TOKEN", token.getValue())
                .contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"ravi\",\"password\":\"test-password-1\"}"))
                .andReturn().getResponse();
        Cookie session = java.util.Arrays.stream(opened.getCookies()).filter(c -> !c.getName().equals("XSRF-TOKEN")).findFirst().orElseThrow();
        assertThat(mvc.perform(get("/api/home").cookie(session)).andReturn().getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void wrongPasswordIsRefusedAndSlowedDown() throws Exception {
        for (int i = 0; i < 5; i++) assertThat(login("wrong", "10.0.0.1").getStatus()).isEqualTo(401);
        assertThat(login("test-password-1", "10.0.0.1").getStatus()).isEqualTo(429);
        assertThat(login("test-password-1", "10.0.0.2").getStatus()).isEqualTo(200);
        clock.set(now().plus(Duration.ofSeconds(31)));
        assertThat(login("test-password-1", "10.0.0.1").getStatus()).isEqualTo(200);
    }

    @Test
    void missingCsrfIsRefused() throws Exception {
        var res = mvc.perform(post("/api/transactions")
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("ravi"))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn().getResponse();
        assertThat(res.getStatus()).isEqualTo(403);
        assertThat(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andReturn().getResponse().getStatus()).isEqualTo(403);
    }

    @Test
    void passwordIsStoredHashed() {
        assertThat(db.sql("select password_hash from app_user").query(String.class).single()).startsWith("{bcrypt}");
    }
}
