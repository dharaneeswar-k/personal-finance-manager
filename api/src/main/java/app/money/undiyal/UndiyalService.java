package app.money.undiyal;

import app.money.auth.AppUser;
import app.money.auth.AppUsers;
import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.rules.SalarySplit;
import app.money.rules.Undiyal;
import app.money.transaction.Ledger;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UndiyalService {
    private static final int DAYS_SHOWN = 90;
    private final DailyLimits limits;
    private final Ledger ledger;
    private final AppUsers users;
    private final IndiaTime time;
    private final JdbcClient db;
    private final JdbcTemplate many;

    UndiyalService(DailyLimits limits, Ledger ledger, AppUsers users, IndiaTime time, JdbcClient db, JdbcTemplate many) {
        this.limits = limits;
        this.ledger = ledger;
        this.users = users;
        this.time = time;
        this.db = db;
        this.many = many;
    }

    public record Today(LocalDate date, long limitPaise, long spentPaise) {}

    public record DayView(LocalDate date, long limitPaise, long spentPaise, long changePaise, long overPaise, long movedOutPaise) {}

    /** yesterdayPaise is null on the first day, when nothing has gone in yet. */
    public record View(boolean started, long totalPaise, Long yesterdayPaise, Today today, List<DayView> days) {}

    @Transactional(readOnly = true)
    public View view() {
        LocalDate today = time.today();
        Today now = new Today(today, Undiyal.limitOn(limits.all(), today), ledger.dailySpending(today, today).getOrDefault(today, 0L));
        LocalDate start = users.theUser().getUndiyalStart();
        if (start == null) return new View(false, 0, null, now, List.of());
        List<Undiyal.Day> days = finishedDays();
        // Money moved today leaves the pot at once, even though today itself goes in at midnight.
        long total = Math.max(0, (days.isEmpty() ? 0 : days.getLast().total()) - moved().getOrDefault(today, 0L));
        List<DayView> shown = days.reversed().stream().limit(DAYS_SHOWN)
                .map(d -> new DayView(d.day(), d.limit(), d.spent(), d.change(), d.over(), d.movedOut())).toList();
        return new View(true, total, days.isEmpty() ? null : days.getLast().change(), now, shown);
    }

    /** The first limit he sets also starts the pot, that day, at ₹0. */
    @Transactional
    public void setLimit(long amount) {
        limits.set(time.today(), amount);
        startPot();
    }

    /** The money for daily spending, from today to a last day. nextDays: what he does not spend stays for the next days, else it goes into the pot. */
    @Transactional
    public void plan(LocalDate until, long pool, boolean nextDays) {
        LocalDate today = time.today();
        if (nextDays) limits.share(today, until, pool);
        else limits.set(today, SalarySplit.daily(pool, 0, today, until).aDay());
        startPot();
    }

    /** The limit he had set for today, or null. Keep it to be able to go back. */
    public Long limitSetToday() {
        return limits.setOn(time.today());
    }

    @Transactional
    public void takeBackLimit(LocalDate from, Long before) {
        limits.takeBack(from, before);
    }

    /** What some finished days took out of the money for daily spending: what he spent, and what went into the pot or came out of it. */
    @Transactional(readOnly = true)
    public Used used(LocalDate from, LocalDate to) {
        if (to.isBefore(from) || users.theUser().getUndiyalStart() == null) return new Used(0, 0, 0);
        List<Undiyal.Day> days = finishedDays().stream().filter(d -> !d.day().isBefore(from) && !d.day().isAfter(to)).toList();
        return new Used(days.stream().mapToLong(Undiyal.Day::spent).sum(), days.stream().mapToLong(Undiyal.Day::change).sum(), days.stream().mapToLong(Undiyal.Day::over).sum());
    }

    public record Used(long spent, long intoPot, long over) {
        public long total() {
            return spent + intoPot;
        }
    }

    private void startPot() {
        LocalDate today = time.today();
        AppUser user = users.theUser();
        if (user.getUndiyalStart() == null) {
            user.setUndiyalStart(today);
            users.save(user);
        }
    }

    @Transactional
    public long moveOut(long amount, Long accountId) {
        if (amount > view().totalPaise()) {
            throw ApiException.bad("TOO_MUCH", "The " + PotName.NAME + " has less than this. Type a smaller amount.");
        }
        return db.sql("insert into undiyal_move (day, amount, account_id) values (:day, :amount, :account) returning id")
                .param("day", time.today()).param("amount", amount).param("account", accountId).query(Long.class).single();
    }

    @Transactional
    public void undoMove(long id) {
        db.sql("delete from undiyal_move where id = :id").param("id", id).update();
    }

    /** Midnight: keep a copy of every finished day. Reading never depends on it. */
    @Scheduled(cron = "5 0 0 * * *", zone = "Asia/Kolkata")
    @Transactional
    public void saveDays() {
        if (users.count() == 0 || users.theUser().getUndiyalStart() == null) return;
        db.sql("delete from undiyal_day").update();
        // All in one go: after some years this is thousands of days, and the database is not on this machine.
        many.batchUpdate("insert into undiyal_day (day, limit_amount, spent, change, moved_out, total) values (?, ?, ?, ?, ?, ?)",
                finishedDays().stream().map(d -> new Object[] {d.day(), d.limit(), d.spent(), d.change(), d.movedOut(), d.total()}).toList());
    }

    private List<Undiyal.Day> finishedDays() {
        AppUser user = users.theUser();
        LocalDate start = user.getUndiyalStart(), yesterday = time.today().minusDays(1);
        if (yesterday.isBefore(start)) return List.of();
        var pools = limits.pools();
        return Undiyal.days(start, yesterday, limits.all(), ledger.dailySpending(start, yesterday), moved(), user.isOverspendUsesUndiyal(), day -> limits.inPool(day, pools));
    }

    private Map<LocalDate, Long> moved() {
        Map<LocalDate, Long> out = new HashMap<>();
        db.sql("select day, sum(amount) from undiyal_move group by day").query(rs -> {
            out.put(rs.getObject(1, LocalDate.class), rs.getLong(2));
        });
        return out;
    }
}
