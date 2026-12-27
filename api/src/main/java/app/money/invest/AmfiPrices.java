package app.money.invest;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Mutual fund prices from AMFI's free daily file. */
@Component
class AmfiPrices implements PriceSource {
    private static final DateTimeFormatter DATE = new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d-MMM-uuuu").toFormatter(Locale.ENGLISH);
    private static final int MAX_BYTES = 20_000_000;
    private final String url;

    AmfiPrices(@Value("${app.prices.amfi-url}") String url) {
        this.url = url;
    }

    @Override
    public List<Quote> fetch() throws IOException {
        try (HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60)).header("User-Agent", "money-app").build();
            HttpResponse<java.io.InputStream> answer = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (var body = answer.body()) {
                if (answer.statusCode() != 200) throw new IOException("AMFI answered " + answer.statusCode());
                byte[] bytes = body.readNBytes(MAX_BYTES);
                return read(new StringReader(new String(bytes, StandardCharsets.UTF_8)));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Stopped while fetching", e);
        }
    }

    /**
     * Rows look like code;isin;isin;scheme name;price;date. Company names, headings and blank lines sit between them and are skipped,
     * and so is a row without a usable price. The name may itself hold a semicolon, so the ends are read first.
     */
    static List<Quote> read(Reader text) throws IOException {
        List<Quote> out = new ArrayList<>();
        try (BufferedReader lines = new BufferedReader(text)) {
            for (String line = lines.readLine(); line != null; line = lines.readLine()) {
                String[] part = line.strip().split(";", -1);
                if (part.length < 6 || !part[0].strip().matches("\\d{3,10}")) continue;
                try {
                    BigDecimal price = new BigDecimal(part[part.length - 2].strip());
                    LocalDate date = LocalDate.parse(part[part.length - 1].strip(), DATE);
                    String name = String.join(";", List.of(part).subList(3, part.length - 2)).strip();
                    if (price.signum() > 0 && !name.isEmpty()) out.add(new Quote(part[0].strip(), name, price, date));
                } catch (NumberFormatException | DateTimeParseException e) {
                    // "N.A." or a broken row: there is no price in it
                }
            }
        }
        return out;
    }
}
