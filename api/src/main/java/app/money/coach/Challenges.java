package app.money.coach;

import static app.money.coach.Talk.rupees;

import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.rules.coach.Challenge;
import app.money.rules.coach.Challenge.State;
import app.money.rules.coach.Habits;
import app.money.rules.coach.Paid;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Small games for 7 days. The goal always comes from his own weeks. */
@Component
class Challenges {
    private static final int DAYS = 7, WEEKS = 8, LAST = 3, OFTEN = 3;

    /** LESS: stay under an amount in a category. QUIET: some days without daily spending. WITHOUT: nothing at one shop. */
    enum Kind { LESS, QUIET, WITHOUT }

    record Idea(Kind kind, Long categoryId, String shop, long target, String icon, String title, String text) {}
    /** done: paise for LESS, days for QUIET, payments for WITHOUT. */
    record Running(long id, Kind kind, String icon, String title, String text, State state, long target, long done, LocalDate starts, LocalDate ends, int daysLeft) {}
    record View(Running now, List<Idea> ideas, List<Running> past, int won) {}
    private record Row(long id, Kind kind, Long category, String shop, long target, LocalDate starts, LocalDate ends) {}

    private final JdbcClient db;
    private final IndiaTime time;

    Challenges(JdbcClient db, IndiaTime time) {
        this.db = db;
        this.time = time;
    }

    View view(Look look) {
        Story s = look.story();
        List<Running> all = rows().stream().map(r -> running(r, s)).toList();
        Running now = all.stream().filter(r -> !r.ends().isBefore(s.today())).findFirst().orElse(null);
        List<Running> past = all.stream().filter(r -> r != now).toList();
        int wins = (int) past.stream().limit(LAST).filter(r -> r.state() == State.WON).count();
        return new View(now, now == null || now.state() != State.RUNNING ? ideas(look, wins) : List.of(), past, (int) all.stream().filter(r -> r.state() == State.WON).count());
    }

    private List<Row> rows() {
        return db.sql("select * from challenge where not stopped order by starts desc, id desc limit 60").query((rs, n) -> new Row(rs.getLong("id"), Kind.valueOf(rs.getString("kind")), rs.getObject("category_id", Long.class),
                rs.getString("shop"), rs.getLong("target"), rs.getObject("starts", LocalDate.class), rs.getObject("ends", LocalDate.class))).list();
    }

    private static Running running(Row r, Story s) {
        LocalDate today = s.today(), to = r.ends().isBefore(today) ? r.ends() : today;
        boolean over = r.ends().isBefore(today);
        int left = over ? 0 : (int) ChronoUnit.DAYS.between(today, r.ends()) + 1;
        List<Paid> paid = s.spent(r.starts(), to);
        return switch (r.kind()) {
            case LESS -> {
                long done = Story.sum(paid.stream().filter(p -> r.category().equals(p.category())).toList());
                yield new Running(r.id(), r.kind(), s.icon(r.category()), title(r, s), "%s of %s used".formatted(rupees(done), rupees(r.target())), Challenge.spendLess(r.target(), done, over), r.target(), done, r.starts(), r.ends(), left);
            }
            case QUIET -> {
                var busy = paid.stream().filter(Paid::daily).map(Paid::date).collect(Collectors.toSet());
                int days = (int) r.starts().datesUntil(over ? r.ends().plusDays(1) : today).filter(d -> !busy.contains(d)).count();
                int can = over ? 0 : left - (busy.contains(today) ? 1 : 0);
                yield new Running(r.id(), r.kind(), "calendar", title(r, s), "%d of %d days done".formatted(days, r.target()), Challenge.quietDays((int) r.target(), days, can), r.target(), days, r.starts(), r.ends(), left);
            }
            case WITHOUT -> {
                long done = paid.stream().filter(p -> r.shop().equalsIgnoreCase(p.shop())).count();
                yield new Running(r.id(), r.kind(), "shopping", title(r, s), done == 0 ? "Nothing there so far" : "Paid there " + Talk.times(done), Challenge.spendLess(0, done, over), 0, done, r.starts(), r.ends(), left);
            }
        };
    }

    private static String title(Row r, Story s) {
        return title(r.kind(), r.category(), r.shop(), r.target(), s);
    }

    private static String title(Kind kind, Long category, String shop, long target, Story s) {
        return switch (kind) {
            case LESS -> s.category(category) + " under " + rupees(target);
            case QUIET -> Talk.days(target) + " without spending";
            case WITHOUT -> "One week without " + shop;
        };
    }

    /** What he could try next, from his own last weeks. */
    private static List<Idea> ideas(Look look, int wins) {
        Story s = look.story();
        List<Idea> out = new ArrayList<>();
        look.cheaper().stream().findFirst().ifPresent(c -> {
            long target = Challenge.target(s.weeks(p -> Long.valueOf(c.categoryId()).equals(p.category()) && !p.bill(), WEEKS), wins);
            if (target > 0) out.add(idea(Kind.LESS, c.categoryId(), null, target, c.icon(), "Your usual week is " + rupees(c.weeks().usual() / 100 * 100) + ".", s));
        });
        if (s.weeks() >= 2) {
            long[] daily = new long[14];
            s.spent(s.today().minusDays(14), s.today().minusDays(1)).stream().filter(Paid::daily).forEach(p -> daily[(int) ChronoUnit.DAYS.between(p.date(), s.today()) - 1] += p.amount());
            int usual = Habits.quiet(daily).days() / 2, want = Math.min(4, usual + 1);
            out.add(idea(Kind.QUIET, null, null, want, "calendar", usual == 0 ? "In the last 2 weeks you had none." : "In a usual week you have " + usual + ".", s));
        }
        LocalDate from = s.today().minusDays(28);
        Map<String, List<Paid>> shops = s.spent(from, s.today()).stream().filter(p -> p.shop() != null && p.daily()).collect(Collectors.groupingBy(Paid::shop));
        shops.entrySet().stream().filter(e -> e.getValue().size() >= OFTEN).max(Comparator.comparing(e -> Story.sum(e.getValue())))
                .ifPresent(e -> out.add(idea(Kind.WITHOUT, null, e.getKey(), 0, s.icon(e.getValue().getLast().category()), "In 4 weeks you paid %s there, %s.".formatted(rupees(Story.sum(e.getValue())), Talk.times(e.getValue().size())), s)));
        return out;
    }

    private static Idea idea(Kind kind, Long category, String shop, long target, String icon, String text, Story s) {
        return new Idea(kind, category, shop, target, icon, title(kind, category, shop, target, s), text);
    }

    @Transactional
    public long start(Kind kind, Long category, String shop, long target) {
        LocalDate today = time.today();
        boolean fine = switch (kind) {
            case LESS -> category != null && target > 0;
            case QUIET -> target >= 1 && target <= DAYS;
            case WITHOUT -> shop != null && !shop.isBlank();
        };
        if (!fine) throw ApiException.bad("INVALID", "Choose one of the challenges.");
        if (rows().stream().anyMatch(r -> !r.ends().isBefore(today) && r.starts().equals(today))) throw ApiException.bad("ONE", "You started one today. Stop it first to start another.");
        // Only one at a time: the older one ends yesterday, and keeps its result.
        db.sql("update challenge set ends = ? where not stopped and ends >= ?").param(today.minusDays(1)).param(today).update();
        return db.sql("insert into challenge (kind, category_id, shop, target, starts, ends) values (?, ?, ?, ?, ?, ?) returning id").param(kind.name()).param(category).param(shop).param(kind == Kind.WITHOUT ? 0 : target)
                .param(today).param(today.plusDays(DAYS - 1L)).query(Long.class).single();
    }

    @Transactional
    public void stop(long id) {
        if (db.sql("update challenge set stopped = true where id = ?").param(id).update() == 0) throw ApiException.notFound("challenge");
    }
}
