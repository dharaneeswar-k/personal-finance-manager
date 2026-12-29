package app.money.plan;

import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.rules.Saving;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Savings goals and the big costs of the year. Both only count: no money moves. */
@Service
public class GoalService {
    private final JdbcClient db;
    private final IndiaTime time;

    GoalService(JdbcClient db, IndiaTime time) {
        this.db = db;
        this.time = time;
    }

    public record EntryView(long id, long amountPaise, LocalDate date) {}
    public record GoalView(long id, String name, boolean emergency, long targetPaise, LocalDate targetDate, long savedPaise,
                           long perMonthPaise, int barPercent, List<EntryView> entries) {}
    /** setAsidePaise: put aside on earlier pay days. */
    public record CostView(long id, String name, long amountPaise, LocalDate dueOn, long setAsidePaise, long perMonthPaise, boolean done) {}
    public record Year(long totalPaise, long perMonthPaise, List<CostView> costs) {}

    @Transactional(readOnly = true)
    public List<GoalView> goals() {
        LocalDate today = time.today();
        return db.sql("select * from goal order by emergency desc, target_date, id").query((rs, n) -> {
            long id = rs.getLong("id"), target = rs.getLong("target");
            List<EntryView> entries = db.sql("select id, amount, day from goal_entry where goal_id = ? order by day desc, id desc").param(id)
                    .query((e, i) -> new EntryView(e.getLong(1), e.getLong(2), e.getObject(3, LocalDate.class))).list();
            long saved = entries.stream().mapToLong(EntryView::amountPaise).sum();
            LocalDate by = rs.getObject("target_date", LocalDate.class);
            return new GoalView(id, rs.getString("name"), rs.getBoolean("emergency"), target, by, saved,
                    Saving.perMonth(target - saved, today, by), Math.clamp(saved * 100 / target, 0, 100), entries);
        }).list();
    }

    @Transactional
    public void add(String name, long target, LocalDate by, boolean emergency) {
        db.sql("insert into goal (name, target, target_date, emergency) values (?, ?, ?, ?)")
                .param(name.strip()).param(target).param(by).param(emergency).update();
    }

    @Transactional
    public void change(long id, String name, long target, LocalDate by, boolean emergency) {
        found(db.sql("update goal set name = ?, target = ?, target_date = ?, emergency = ? where id = ?")
                .param(name.strip()).param(target).param(by).param(emergency).param(id).update(), "goal");
    }

    @Transactional
    public void remove(long id) {
        db.sql("delete from goal where id = ?").param(id).update();
    }

    @Transactional
    public long save(long id, long amount) {
        long saved = goals().stream().filter(g -> g.id() == id).findFirst().orElseThrow(() -> ApiException.notFound("goal")).savedPaise();
        if (saved + amount < 0) throw ApiException.bad("TOO_MUCH", "This goal has less than that.");
        return db.sql("insert into goal_entry (goal_id, amount, day) values (?, ?, ?) returning id")
                .param(id).param(amount).param(time.today()).query(Long.class).single();
    }

    @Transactional
    public void removeEntry(long goalId, long entryId) {
        db.sql("delete from goal_entry where id = ? and goal_id = ?").param(entryId).param(goalId).update();
    }

    @Transactional(readOnly = true)
    public Year year() {
        LocalDate today = time.today();
        List<CostView> costs = db.sql("select id, name, amount, due_on, done, set_aside from planned_cost order by done, due_on, id")
                .query((rs, n) -> {
                    LocalDate due = rs.getObject(4, LocalDate.class);
                    boolean done = rs.getBoolean(5);
                    long aside = rs.getLong(6);
                    return new CostView(rs.getLong(1), rs.getString(2), rs.getLong(3), due, aside, done ? 0 : Saving.perMonth(rs.getLong(3) - aside, today, due), done);
                }).list();
        return new Year(costs.stream().filter(c -> !c.done()).mapToLong(CostView::amountPaise).sum(),
                costs.stream().mapToLong(CostView::perMonthPaise).sum(), costs);
    }

    @Transactional
    public void addCost(String name, long amount, LocalDate due) {
        db.sql("insert into planned_cost (name, amount, due_on) values (?, ?, ?)").param(name.strip()).param(amount).param(due).update();
    }

    @Transactional
    public void changeCost(long id, String name, long amount, LocalDate due, boolean done) {
        found(db.sql("update planned_cost set name = ?, amount = ?, due_on = ?, done = ? where id = ?")
                .param(name.strip()).param(amount).param(due).param(done).param(id).update(), "cost");
    }

    /** Counts money as put aside for a big cost. Minus takes it back. */
    @Transactional
    public void setAside(long id, long amount) {
        db.sql("update planned_cost set set_aside = greatest(0, set_aside + ?) where id = ?").param(amount).param(id).update();
    }

    @Transactional
    public void removeCost(long id) {
        db.sql("delete from planned_cost where id = ?").param(id).update();
    }

    /** What the goals ask for this month, less what already went in this month. */
    @Transactional(readOnly = true)
    public long stillPlannedSince(LocalDate monthStart) {
        LocalDate today = time.today();
        return goals().stream().mapToLong(g -> {
            long thisMonth = g.entries().stream().filter(e -> !e.date().isBefore(monthStart)).mapToLong(EntryView::amountPaise).sum();
            return Math.max(0, Saving.perMonth(g.targetPaise() - (g.savedPaise() - thisMonth), today, g.targetDate()) - Math.max(0, thisMonth));
        }).sum();
    }

    private static void found(int rows, String what) {
        if (rows == 0) throw ApiException.notFound(what);
    }
}
