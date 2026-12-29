package app.money.auth;

import app.money.common.ApiErrors.ErrorBody;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.webauthn.authentication.WebAuthnAuthenticationFilter;
import org.springframework.security.web.webauthn.management.JdbcPublicKeyCredentialUserEntityRepository;
import org.springframework.security.web.webauthn.management.JdbcUserCredentialRepository;
import org.springframework.security.web.webauthn.management.PublicKeyCredentialUserEntityRepository;
import org.springframework.security.web.webauthn.management.UserCredentialRepository;
import tools.jackson.databind.json.JsonMapper;

@Configuration
class SecurityConfig {
    /** These check their own keys, never the login cookie, so CSRF does not apply. */
    private static final String[] OWN_KEY = {"/api/ingest/sms", "/api/nightly-backup", "/api/nightly-backup/done"};

    @Bean
    SecurityFilterChain security(HttpSecurity http, JsonMapper json, Environment env, @Value("${app.url}") String appUrl) throws Exception {
        if (env.acceptsProfiles(Profiles.of("e2e"))) {
            http.csrf(c -> c.spa().ignoringRequestMatchers(OWN_KEY).ignoringRequestMatchers("/api/test/**"));
            http.authorizeHttpRequests(a -> a.requestMatchers("/api/test/**").permitAll());
        } else {
            http.csrf(c -> c.spa().ignoringRequestMatchers(OWN_KEY));
        }
        return http
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/auth/login", "/api/health").permitAll()
                        .requestMatchers(OWN_KEY).permitAll()
                        .anyRequest().authenticated())
                .webAuthn(w -> w.rpName("Money").rpId(URI.create(appUrl).getHost()).allowedOrigins(appUrl).disableDefaultRegistrationPage(true)
                        .withObjectPostProcessor(new ObjectPostProcessor<WebAuthnAuthenticationFilter>() {
                            @Override
                            public <O extends WebAuthnAuthenticationFilter> O postProcess(O filter) {
                                // Without this the session keeps the id it had before the login.
                                filter.setSessionAuthenticationStrategy(new ChangeSessionIdAuthenticationStrategy());
                                return filter;
                            }
                        }))
                .formLogin(f -> f.disable())
                .httpBasic(b -> b.disable())
                .logout(l -> l.disable())
                .requestCache(r -> r.disable())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) -> write(json, res, 401, "LOGIN_NEEDED", "Log in to continue."))
                        .accessDeniedHandler((req, res, ex) -> write(json, res, 403, "REFUSED", "This was refused. Reload the page and try again.")))
                .build();
    }

    private static void write(JsonMapper json, HttpServletResponse res, int status, String code, String message) throws IOException {
        res.setStatus(status);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        res.getWriter().write(json.writeValueAsString(new ErrorBody(code, message)));
    }

    @Bean
    PublicKeyCredentialUserEntityRepository passkeyUsers(JdbcOperations jdbc) {
        return new JdbcPublicKeyCredentialUserEntityRepository(jdbc);
    }

    @Bean
    UserCredentialRepository passkeys(JdbcOperations jdbc) {
        return new JdbcUserCredentialRepository(jdbc);
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder(); // bcrypt
    }

    @Bean
    UserDetailsService userDetails(AppUsers users) {
        return name -> users.findByUsername(name)
                .map(u -> User.withUsername(u.getUsername()).password(u.getPasswordHash()).build())
                .orElseThrow(() -> new UsernameNotFoundException("No such user"));
    }

    @Bean
    AuthenticationManager authenticationManager(UserDetailsService users, PasswordEncoder encoder) {
        var provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(encoder);
        return new ProviderManager(provider);
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }
}
