package app.money.invest;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Old prices of all funds from AMFI's free history file. It always asks for every fund: which ones he has is never sent. */
@Component
class OldPrices {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd-MMM-uuuu", Locale.ENGLISH);
    private final String url;

    OldPrices(@Value("${app.prices.history-url}") String url) {
        this.url = url;
    }

    record Nav(BigDecimal price, LocalDate date) {}
    /** rows: how many usable rows the file had. 0 means that something was wrong with it. */
    record Found(Map<String, Nav> last, int rows) {}

    /** The last price of some funds between two days. */
    Found last(LocalDate from, LocalDate to, Set<String> codes) throws IOException {
        URI address = URI.create(url.replace("{from}", from.format(DATE)).replace("{to}", to.format(DATE)));
        try (HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build()) {
            HttpRequest request = HttpRequest.newBuilder(address).timeout(Duration.ofSeconds(90)).header("User-Agent", "money-app").build();
            HttpResponse<InputStream> answer = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (var body = answer.body()) {
                if (answer.statusCode() != 200) throw new IOException("AMFI answered " + answer.statusCode());
                return read(new InputStreamReader(body, StandardCharsets.UTF_8), codes);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Stopped while fetching", e);
        }
    }

    /** Line by line, and only his funds are kept: the file is large. The first line says where the price is. A fund name can hold a semicolon, so the columns are counted from the end. */
    static Found read(java.io.Reader text, Set<String> codes) throws IOException {
        Map<String, Nav> last = new HashMap<>();
        int rows = 0, price = -1, columns = 0;
        try (BufferedReader lines = new BufferedReader(text)) {
            for (String line = lines.readLine(); line != null; line = lines.readLine()) {
                String[] part = line.strip().split(";", -1);
                if (price < 0) {
                    List<String> names = Arrays.stream(part).map(p -> p.strip().toLowerCase(Locale.ENGLISH)).toList();
                    if (names.contains("scheme code") && names.contains("net asset value") && names.getLast().contains("date")) {
                        columns = part.length;
                        price = columns - names.indexOf("net asset value");
                    }
                    continue;
                }
                String code = part[0].strip();
                if (part.length < columns || !code.matches("\\d{3,10}")) continue;
                rows++;
                if (!codes.contains(code)) continue;
                try {
                    Nav nav = new Nav(new BigDecimal(part[part.length - price].strip()), LocalDate.parse(part[part.length - 1].strip(), DATE));
                    if (nav.price().signum() > 0) last.merge(code, nav, (a, b) -> b.date().isAfter(a.date()) ? b : a);
                } catch (NumberFormatException | DateTimeParseException e) {
                    // no usable price in this row
                }
            }
        }
        return new Found(last, rows);
    }
}
