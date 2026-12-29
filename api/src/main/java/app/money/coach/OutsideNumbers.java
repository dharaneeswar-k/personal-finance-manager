package app.money.coach;

import app.money.common.IndiaTime;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** How much prices rose in India in a year, from the World Bank. Free, without a key. The question is the same for everyone and says nothing about him. */
@Component
class OutsideNumbers {
    private static final Logger log = LoggerFactory.getLogger(OutsideNumbers.class);
    private static final String PRICES = "PRICE_RISE", SOURCE = "World Bank";
    private static final int MAX_BYTES = 500_000, YEARS = 10, AGAIN_AFTER_DAYS = 30;

    /** percent: 4.95 is 4.95% dearer than the year before. */
    record Rise(int year, BigDecimal percent) {
        String text() {
            return percent.setScale(1, RoundingMode.HALF_UP) + "%";
        }

        /** How much less this money can buy after one more year like this. */
        long lost(long paise) {
            BigDecimal more = percent.movePointLeft(2);
            return BigDecimal.valueOf(paise).multiply(more).divide(BigDecimal.ONE.add(more), 0, RoundingMode.HALF_UP).longValueExact();
        }
    }

    private final JdbcClient db;
    private final ObjectMapper json;
    private final IndiaTime time;
    private final boolean on;
    private final String url;
    private volatile LocalDate asked;

    OutsideNumbers(JdbcClient db, ObjectMapper json, IndiaTime time, @Value("${app.outside.world-bank-on}") boolean on, @Value("${app.outside.world-bank-url}") String url) {
        this.db = db;
        this.json = json;
        this.time = time;
        this.on = on;
        this.url = url;
    }

    /** The newest year there is. It is always one or two years old: the whole year has to be over first. */
    Optional<Rise> rise() {
        return rises().stream().findFirst();
    }

    /** The newest first. */
    List<Rise> rises() {
        return db.sql("select extract(year from day)::int, value from outside_number where code = ? order by day desc limit ?").param(PRICES).param(YEARS).query((rs, n) -> new Rise(rs.getInt(1), rs.getBigDecimal(2))).list();
    }

    /** A little after the start, and once a day after that. It really asks only once a month. */
    @Scheduled(initialDelay = 45_000, fixedDelay = 86_400_000)
    void refresh() {
        LocalDate today = time.today();
        if (!on || asked != null && asked.isAfter(today.minusDays(AGAIN_AFTER_DAYS))) return;
        asked = today;
        try {
            List<Rise> found = read(fetch());
            found.forEach(this::keep);
            log.info("Price rise: {} years read", found.size());
        } catch (IOException | RuntimeException e) {
            log.warn("Price rise could not be fetched: {}", e.getClass().getSimpleName());
        }
    }

    private void keep(Rise r) {
        db.sql("insert into outside_number (code, day, value, source) values (?, ?, ?, ?) on conflict (code, day) do update set value = excluded.value, source = excluded.source")
                .param(PRICES).param(LocalDate.of(r.year(), 12, 31)).param(r.percent()).param(SOURCE).update();
    }

    private String fetch() throws IOException {
        try (HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30)).header("User-Agent", "money-app").build();
            HttpResponse<java.io.InputStream> answer = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (var body = answer.body()) {
                if (answer.statusCode() != 200) throw new IOException("World Bank answered " + answer.statusCode());
                return new String(body.readNBytes(MAX_BYTES), java.nio.charset.StandardCharsets.UTF_8);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Stopped while fetching", e);
        }
    }

    /** [ about the pages, [ {"date": "2024", "value": 4.95}, … ] ]. A year without a value is not counted yet. Strange values are left out. */
    List<Rise> read(String text) {
        List<Rise> out = new ArrayList<>();
        JsonNode rows = json.readTree(text).path(1);
        for (JsonNode row : rows) {
            JsonNode value = row.path("value");
            String year = row.path("date").asString("");
            if (!value.isNumber() || !year.matches("\\d{4}")) continue;
            BigDecimal percent = value.decimalValue().setScale(4, RoundingMode.HALF_UP);
            if (percent.abs().compareTo(BigDecimal.valueOf(50)) < 0) out.add(new Rise(Integer.parseInt(year), percent));
        }
        return out;
    }
}
