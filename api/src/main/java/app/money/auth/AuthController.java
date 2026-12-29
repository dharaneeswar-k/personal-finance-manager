package app.money.auth;

import app.money.common.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
class AuthController {
    private final AuthenticationManager manager;
    private final SecurityContextRepository contexts;
    private final LoginThrottle throttle;
    private final AppUsers users;
    private final Passwords passwords;

    AuthController(AuthenticationManager manager, SecurityContextRepository contexts, LoginThrottle throttle, AppUsers users, Passwords passwords) {
        this.passwords = passwords;
        this.manager = manager;
        this.contexts = contexts;
        this.throttle = throttle;
        this.users = users;
    }

    record Login(@NotBlank(message = "Type your username.") String username,
                 @NotBlank(message = "Type your password.") String password) {}

    record NewPassword(@NotBlank(message = "Type your password of now.") String now, @NotBlank(message = "Type a new password.") String next) {}

    record Me(String name) {}

    @PostMapping("/login")
    Me login(@Valid @RequestBody Login body, HttpServletRequest request, HttpServletResponse response) {
        String address = request.getRemoteAddr();
        throttle.check(address);
        try {
            var auth = manager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(body.username().strip(), body.password()));
            throttle.right(address);
            if (request.getSession(false) != null) request.changeSessionId();
            var context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(auth);
            SecurityContextHolder.setContext(context);
            contexts.saveContext(context, request, response);
            return me(request);
        } catch (AuthenticationException e) {
            throttle.wrong(address);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "WRONG_LOGIN", "The username or password is wrong. Try again.");
        }
    }

    @PostMapping("/password")
    void password(@Valid @RequestBody NewPassword body, HttpServletRequest request) {
        passwords.change(body.now(), body.next(), request.getRemoteAddr(), request.getSession().getId());
    }

    @PostMapping("/logout")
    void logout(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null) session.invalidate();
        SecurityContextHolder.clearContext();
    }

    @GetMapping("/me")
    Me me(HttpServletRequest request) {
        // Both kinds of login, password and passkey, come here first.
        var session = request.getSession(false);
        if (session != null && session.getAttribute(Devices.NAME) == null) session.setAttribute(Devices.NAME, Devices.describe(request.getHeader("User-Agent")));
        return new Me(users.theUser().getDisplayName());
    }
}
