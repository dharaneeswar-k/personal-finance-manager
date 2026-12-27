package app.money.auth;

import app.money.common.ApiErrors.ErrorBody;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import tools.jackson.databind.json.JsonMapper;

@Configuration
class SecurityConfig {
    /** Checks its own key, never the login cookie, so CSRF does not apply. */
    private static final String SMS = "/api/ingest/sms";

    @Bean
    SecurityFilterChain security(HttpSecurity http, JsonMapper json, Environment env) throws Exception {
        if (env.acceptsProfiles(Profiles.of("e2e"))) {
            http.csrf(c -> c.spa().ignoringRequestMatchers("/api/test/**", SMS));
            http.authorizeHttpRequests(a -> a.requestMatchers("/api/test/**").permitAll());
        } else {
            http.csrf(c -> c.spa().ignoringRequestMatchers(SMS));
        }
        return http
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/auth/login", "/api/health", SMS).permitAll()
                        .anyRequest().authenticated())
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
