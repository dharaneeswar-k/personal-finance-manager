package app.money.sms;

import app.money.common.ApiException;
import app.money.common.IndiaTime;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayDeque;
import java.util.Deque;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The address the iPhone Shortcut sends to, and its setup in Settings. */
@RestController
class IngestController {
    /** Only what happened, never the text, an amount or the key. */
    private static final Logger log = LoggerFactory.getLogger(IngestController.class);
    private static final int MAX_TEXT = 2000, MAX_BODY = 16_000, PER_MINUTE = 60;
    private final IngestTokens tokens;
    private final SmsService sms;
    private final JsonMapper json;
    private final IndiaTime time;
    private final Deque<Instant> calls = new ArrayDeque<>();

    IngestController(IngestTokens tokens, SmsService sms, JsonMapper json, IndiaTime time) {
        this.tokens = tokens;
        this.sms = sms;
        this.json = json;
        this.time = time;
    }

    record Setup(boolean ready, Instant lastUsedAt, String lastResult) {}
    record NewToken(String token) {}

    /** The key is checked before the body is read, so a stranger cannot make the server work. */
    @PostMapping("/api/ingest/sms")
    ResponseEntity<String> receive(@RequestHeader(name = "Authorization", required = false) String authorization, HttpServletRequest request) throws IOException {
        String token = authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7) ? authorization.substring(7).strip() : "";
        long id = tokens.find(token).orElseThrow(() -> {
            log.info("Bank SMS refused: {}", token.isEmpty() ? "no key" : "wrong key");
            return new ApiException(HttpStatus.UNAUTHORIZED, "BAD_TOKEN", "This key does not work. Make a new one in Settings.");
        });
        if (!allowed()) {
            log.info("Bank SMS refused: more than {} in a minute", PER_MINUTE);
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY", "Too many messages. Wait a minute.");
        }
        byte[] body = request.getInputStream().readNBytes(MAX_BODY + 1);
        JsonNode sent = body.length > MAX_BODY ? null : read(body);
        String text = string(sent, "text");
        if (text == null || text.isBlank() || text.length() > MAX_TEXT) {
            log.info("Bank SMS refused: {}", body.length > MAX_BODY || text != null && text.length() > MAX_TEXT ? "too long" : text == null ? "no field named text" : "empty text");
            throw ApiException.bad("INVALID", "Send the message as \"text\", up to 2,000 characters.");
        }
        String at = string(sent, "at");
        String word = sms.receive(text, instant(at)).word;
        tokens.used(id, word);
        log.info("Bank {} received: {}", at == null ? "SMS" : "email", word);
        return ResponseEntity.accepted().contentType(MediaType.TEXT_PLAIN).body(word);
    }

    private JsonNode read(byte[] body) {
        try {
            return json.readTree(body);
        } catch (JacksonException e) {
            return null;
        }
    }

    private static String string(JsonNode sent, String name) {
        JsonNode value = sent == null ? null : sent.get(name);
        return value == null || !value.isString() ? null : value.stringValue();
    }

    /** Optional: when an email arrived. Anything that is not a time is left out. */
    private static Instant instant(String at) {
        try {
            return at == null ? null : Instant.parse(at);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private synchronized boolean allowed() {
        Instant now = time.now();
        while (!calls.isEmpty() && !calls.peekFirst().isAfter(now.minusSeconds(60))) calls.removeFirst();
        if (calls.size() >= PER_MINUTE) return false;
        calls.addLast(now);
        return true;
    }

    @GetMapping("/api/sms/setup")
    Setup setup() {
        return tokens.state().map(s -> new Setup(true, s.lastUsedAt(), s.lastResult())).orElse(new Setup(false, null, null));
    }

    @PostMapping("/api/sms/token")
    NewToken newToken() {
        return new NewToken(tokens.replace());
    }
}
