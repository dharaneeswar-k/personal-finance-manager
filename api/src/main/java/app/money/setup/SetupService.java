package app.money.setup;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What a new user sets up, and what of it is there already. Nothing is stored about a step that is done: the thing itself is the proof. */
@Service
public class SetupService {
    /** In the order he sees them. money: the numbers on Home need it. */
    public enum Step {
        BALANCES(true, "select exists (select 1 from account where opening_date is not null and active and type <> 'INVESTMENT')"),
        SALARY(true, "select exists (select 1 from bill b join category c on c.id = b.category_id where b.active and c.kind = 'INCOME')"),
        BILLS(true, "select exists (select 1 from bill b join category c on c.id = b.category_id where b.active and c.kind = 'EXPENSE') or exists (select 1 from loan)"),
        LIMIT(true, "select exists (select 1 from daily_limit) or exists (select 1 from daily_pool)"),
        FACE(false, "select exists (select 1 from user_credentials)"),
        NOTIFY(false, "select exists (select 1 from push_device)"),
        SMS(false, "select exists (select 1 from ingest_token where last_used_at is not null)"),
        BACKUP(false, "select exists (select 1 from backup_log) or exists (select 1 from backup_token)");

        final boolean money;
        final String proof;

        Step(boolean money, String proof) {
            this.money = money;
            this.proof = proof;
        }
    }

    public record State(Step step, boolean done, boolean skipped) {}

    private final JdbcClient db;

    SetupService(JdbcClient db) {
        this.db = db;
    }

    @Transactional(readOnly = true)
    public List<State> steps() {
        Set<Step> skipped = EnumSet.noneOf(Step.class);
        db.sql("select step from setup_skip").query(String.class).list().forEach(s -> skipped.add(Step.valueOf(s)));
        return EnumSet.allOf(Step.class).stream().map(s -> {
            boolean done = db.sql(s.proof).query(Boolean.class).single();
            return new State(s, done, !done && skipped.contains(s));
        }).toList();
    }

    /** Most of the numbers on Home are still missing, so Home offers the setup. One missing thing alone does not need it. */
    public boolean isNew() {
        return steps().stream().filter(s -> s.step().money && !s.done() && !s.skipped()).count() >= 2;
    }

    public boolean isOpen(Step step) {
        return steps().stream().anyMatch(s -> s.step() == step && !s.done() && !s.skipped());
    }

    void skip(Step step) {
        db.sql("insert into setup_skip (step) values (?) on conflict do nothing").param(step.name()).update();
    }

    void bringBack(Step step) {
        db.sql("delete from setup_skip where step = ?").param(step.name()).update();
    }
}
