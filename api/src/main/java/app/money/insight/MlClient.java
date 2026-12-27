package app.money.insight;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Asks the Python service. It may be slow, wrong or stopped: then the answer is empty and the app goes on without it. */
@Component
class MlClient {
    private static final Logger log = LoggerFactory.getLogger(MlClient.class);
    private static final Duration LIMIT = Duration.ofMillis(300);
    private static final Duration REST = Duration.ofSeconds(30);

    record Health(String status, String model) {}

    private final String url;
    private final JsonMapper json;
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(LIMIT).build();
    /** After a failure, nobody waits for it again for half a minute. */
    private final AtomicLong quietUntil = new AtomicLong(System.nanoTime());

    MlClient(@Value("${app.ml.url:}") String url, JsonMapper json) {
        this.url = url;
        this.json = json;
    }

    Optional<Health> health() {
        return ask(HttpRequest.newBuilder(), "/health", Health.class);
    }

    <T> Optional<T> post(String path, Object body, Class<T> answer) {
        return ask(HttpRequest.newBuilder().header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))), path, answer);
    }

    private <T> Optional<T> ask(HttpRequest.Builder request, String path, Class<T> answer) {
        if (url.isBlank() || System.nanoTime() - quietUntil.get() < 0) return Optional.empty();
        try {
            var res = http.send(request.uri(URI.create(url + path)).timeout(LIMIT).build(), HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 200) return Optional.of(json.readValue(res.body(), answer));
            log.warn("Python service answered {} for {}", res.statusCode(), path);
        } catch (IOException | JacksonException e) {
            quietUntil.set(System.nanoTime() + REST.toNanos());
            log.warn("Python service did not answer {}: {}", path, e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return Optional.empty();
    }
}
