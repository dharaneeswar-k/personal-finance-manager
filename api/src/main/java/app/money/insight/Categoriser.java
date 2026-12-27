package app.money.insight;

import app.money.category.Categories;
import app.money.category.Category;
import app.money.category.MerchantRules;
import app.money.category.MerchantRules.Guess;
import app.money.common.IndiaTime;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** The order of guesses: his own rule, the seed rules, then the trained model if it is switched on and sure. Otherwise he is asked. */
@Component
public class Categoriser {
    private static final long KEEP_NANOS = 60_000_000_000L;

    private record Ask(String text, long amountPaise, String at, String account) {}
    private record Answer(String category, Double probability, String model) {}

    private record Known(boolean model, long until) {}

    private final MerchantRules rules;
    private final Categories categories;
    private final MlClient ml;
    private volatile Known known;

    Categoriser(MerchantRules rules, Categories categories, MlClient ml) {
        this.rules = rules;
        this.categories = categories;
        this.ml = ml;
    }

    public Optional<Guess> guess(String merchantRaw, Category.Kind kind, long amount, Instant at, String account) {
        Optional<Guess> byRule = rules.guess(merchantRaw, kind);
        if (byRule.isPresent() || merchantRaw == null || kind == Category.Kind.INCOME || !hasModel()) return byRule;
        String when = at.atZone(IndiaTime.ZONE).toLocalDateTime().toString();
        String text = merchantRaw.length() > 300 ? merchantRaw.substring(0, 300) : merchantRaw;
        return ml.post("/categorise", new Ask(text, amount, when, account), Answer.class)
                .filter(a -> a.category() != null)
                .flatMap(a -> categories.findAll().stream().filter(c -> c.isActive() && c.getKind() == kind && c.getName().equals(a.category())).findFirst())
                .map(c -> new Guess(0, merchantRaw, c.getId()));
    }

    /** Asked at most once a minute, so importing a long statement does not wait for a service with nothing to say. */
    boolean hasModel() {
        Known k = known;
        if (k == null || System.nanoTime() - k.until() > 0) {
            k = new Known(ml.health().map(h -> h.model() != null).orElse(false), System.nanoTime() + KEEP_NANOS);
            known = k;
        }
        return k.model();
    }
}
