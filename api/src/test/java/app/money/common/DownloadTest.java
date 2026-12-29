package app.money.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.BufferedReader;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A small server on this computer stands in for the outside ones. */
class DownloadTest {
    private final CountDownLatch over = new CountDownLatch(1);
    private HttpServer server;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/file", x -> say(x, 200, "one\ntwo\n"));
        server.createContext("/gone", x -> say(x, 503, "later"));
        server.createContext("/stops", x -> {
            x.sendResponseHeaders(200, 1000);
            x.getResponseBody().write("one\n".getBytes(StandardCharsets.UTF_8));
            x.getResponseBody().flush();
            try {
                over.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        server.start();
    }

    @AfterEach
    void stop() {
        over.countDown();
        server.stop(0);
    }

    private static void say(HttpExchange x, int status, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        x.sendResponseHeaders(status, bytes.length);
        x.getResponseBody().write(bytes);
        x.close();
    }

    private String get(String path, Duration atMost, long bytes) throws IOException {
        return Download.read(URI.create("http://localhost:" + server.getAddress().getPort() + path), atMost, bytes, text -> String.join("|", new BufferedReader(text).lines().toList()));
    }

    @Test
    void readsAFileUpToItsLimit() throws IOException {
        assertThat(get("/file", Duration.ofSeconds(5), 1000)).isEqualTo("one|two");
        assertThat(get("/file", Duration.ofSeconds(5), 3)).isEqualTo("one");
    }

    @Test
    void anErrorIsNotAFile() {
        assertThatThrownBy(() -> get("/gone", Duration.ofSeconds(5), 1000)).isInstanceOf(IOException.class).hasMessageContaining("503");
    }

    @Test
    void aServerThatStopsInTheMiddleDoesNotHoldUpTheRest() {
        long start = System.nanoTime();
        assertThatThrownBy(() -> get("/stops", Duration.ofSeconds(1), 1000)).isInstanceOfAny(IOException.class, java.io.UncheckedIOException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
    }
}
