package app.money.category;

import app.money.common.IndiaTime;
import java.sql.Timestamp;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Guesses a category from the shop's name. His own rules come first, then the seed list. */
@Component
public class MerchantRules {
    private final JdbcClient db;
    private final IndiaTime time;

    MerchantRules(JdbcClient db, IndiaTime time) {
        this.db = db;
        this.time = time;
    }

    public record Guess(long ruleId, String merchant, long categoryId) {}
    public record Rule(long id, String shop, String category) {}
    private record Row(Guess guess, String pattern, boolean his) {}

    public Optional<Guess> guess(String merchantRaw, Category.Kind kind) {
        String shop = normal(merchantRaw);
        if (shop.isEmpty()) return Optional.empty();
        Optional<Guess> found = db.sql("""
                        select r.id, r.pattern, r.merchant, r.category_id, r.source from merchant_rule r
                        join category c on c.id = r.category_id
                        where c.active and c.kind = ? order by r.source desc, length(r.pattern) desc, r.id""")
                .param(kind.name())
                .query((rs, n) -> new Row(new Guess(rs.getLong(1), rs.getString(3), rs.getLong(4)), normal(rs.getString(2)), rs.getString(5).equals("USER")))
                .list().stream().filter(r -> matches(r, shop)).map(Row::guess).findFirst();
        found.ifPresent(g -> db.sql("update merchant_rule set hits = hits + 1 where id = ?").param(g.ruleId()).update());
        return found;
    }

    /** His rule is for exactly that shop. A short seed word must be a whole word: "ola" is not "cola". */
    private static boolean matches(Row rule, String shop) {
        if (rule.his()) return shop.equals(rule.pattern());
        return rule.pattern().length() >= 6 ? shop.contains(rule.pattern()) : (" " + shop + " ").contains(" " + rule.pattern() + " ");
    }

    /** "Always use this for this shop." A new answer replaces the old one. */
    public void always(String merchantRaw, String merchant, long categoryId, Category.Kind kind) {
        String shop = normal(merchantRaw);
        if (shop.isEmpty()) return;
        db.sql("delete from merchant_rule r using category c where c.id = r.category_id and r.source = 'USER' and r.pattern = ? and c.kind = ?")
                .param(shop).param(kind.name()).update();
        db.sql("insert into merchant_rule (pattern, merchant, category_id, source) values (?, ?, ?, 'USER')")
                .param(shop).param(merchant).param(categoryId).update();
    }

    /** Kept so the Python model can learn from what he chose. */
    public void chose(long txnId, String merchantRaw, long amount, Long guessed, long chosen) {
        db.sql("insert into category_feedback (txn_id, merchant_raw, amount, guessed_category, final_category, created_at) values (:t, :m, :a, :g, :f, :at)")
                .param("t", txnId).param("m", merchantRaw).param("a", amount).param("g", guessed, java.sql.Types.BIGINT).param("f", chosen)
                .param("at", Timestamp.from(time.now())).update();
    }

    public List<Rule> his() {
        return db.sql("select r.id, r.merchant, c.name from merchant_rule r join category c on c.id = r.category_id where r.source = 'USER' order by lower(r.merchant), r.id")
                .query((rs, n) -> new Rule(rs.getLong(1), rs.getString(2), rs.getString(3))).list();
    }

    public void remove(long id) {
        db.sql("delete from merchant_rule where id = ? and source = 'USER'").param(id).update();
    }

    static String normal(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ENGLISH).replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
    }
}
