package app.money.common;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Reads a public file from outside, the same file for everyone. The time limit counts until the last letter is read: a server that stops in the middle
 * must not hold up the other daily jobs.
 */
public final class Download {
    private static final Duration CONNECT = Duration.ofSeconds(15);

    private Download() {}

    public interface Use<T> {
        T of(Reader text) throws IOException;
    }

    public static <T> T read(URI address, Duration atMost, long maxBytes, Use<T> use) throws IOException {
        try (HttpClient http = HttpClient.newBuilder().connectTimeout(CONNECT).followRedirects(HttpClient.Redirect.NORMAL).build()) {
            Thread limit = Thread.ofVirtual().start(() -> {
                try {
                    Thread.sleep(atMost);
                    http.shutdownNow();
                } catch (InterruptedException e) {
                    // read in time
                }
            });
            try {
                HttpResponse<InputStream> answer = http.send(HttpRequest.newBuilder(address).timeout(atMost).header("User-Agent", "money-app").build(), HttpResponse.BodyHandlers.ofInputStream());
                try (Reader text = new InputStreamReader(new Capped(answer.body(), maxBytes), StandardCharsets.UTF_8)) {
                    if (answer.statusCode() != 200) throw new IOException("The other server answered " + answer.statusCode());
                    return use.of(text);
                }
            } finally {
                limit.interrupt();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Stopped while fetching", e);
        }
    }

    /** Ends after so many bytes. */
    private static final class Capped extends FilterInputStream {
        private long left;

        Capped(InputStream in, long most) {
            super(in);
            left = most;
        }

        @Override
        public int read() throws IOException {
            if (left <= 0) return -1;
            int b = super.read();
            if (b >= 0) left--;
            return b;
        }

        @Override
        public int read(byte[] to, int from, int most) throws IOException {
            if (left <= 0) return -1;
            int n = super.read(to, from, (int) Math.min(most, left));
            if (n > 0) left -= n;
            return n;
        }
    }
}
