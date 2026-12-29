package app.money.payday;

import app.money.common.ApiException;
import app.money.payday.Line.Kind;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The salaries he has split, and the parts of each. Only reads and writes: the sums are in PayDayService. */
@Component
class PayMonths {
    private final JdbcClient db;

    PayMonths(JdbcClient db) {
        this.db = db;
    }

    /** endedOn: when it ended early. */
    record Month(long id, LocalDate starts, LocalDate until, LocalDate endedOn, Instant startedAt, long salary, long gone, long pool, boolean nextDays, Long txnId, Long paidBill, Long oldLimit) {
        LocalDate last() {
            return endedOn == null ? until : endedOn;
        }

        boolean runsOn(LocalDate day) {
            return !day.isAfter(last());
        }
    }

    /** doneOn: when he ticked it off. */
    record Part(long id, Line line, LocalDate doneOn, Long goalEntry) {}

    /** The newest first. */
    List<Month> all() {
        return db.sql("select * from pay_month order by starts desc, id desc").query(PayMonths::month).list();
    }

    Optional<Month> latest() {
        return db.sql("select * from pay_month order by starts desc, id desc limit 1").query(PayMonths::month).optional();
    }

    private static Month month(ResultSet rs, int n) throws SQLException {
        return new Month(rs.getLong("id"), rs.getObject("starts", LocalDate.class), rs.getObject("until", LocalDate.class), rs.getObject("ended_on", LocalDate.class),
                rs.getTimestamp("started_at").toInstant(), rs.getLong("salary"), rs.getLong("gone"), rs.getLong("pool"), rs.getBoolean("next_days"),
                rs.getObject("txn_id", Long.class), rs.getObject("paid_bill", Long.class), rs.getObject("old_limit", Long.class));
    }

    long add(Month m, List<Line> lines) {
        long id = db.sql("insert into pay_month (starts, until, started_at, salary, gone, pool, next_days, txn_id, paid_bill, old_limit) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) returning id")
                .params(m.starts(), m.until(), Timestamp.from(m.startedAt()), m.salary(), m.gone(), m.pool(), m.nextDays(), m.txnId(), m.paidBill(), m.oldLimit()).query(Long.class).single();
        lines.forEach(l -> addPart(id, l));
        return id;
    }

    void addPart(long month, Line l) {
        db.sql("insert into pay_month_part (month_id, kind, ref, name, icon, due, amount) values (?, ?, ?, ?, ?, ?, ?)")
                .params(month, l.kind().name(), l.ref(), l.name(), l.icon(), l.due(), l.amount()).update();
    }

    void removePart(long id) {
        db.sql("delete from pay_month_part where id = ?").param(id).update();
    }

    void setAmount(long part, long amount) {
        db.sql("update pay_month_part set amount = ? where id = ?").params(amount, part).update();
    }

    void setPool(long month, long pool, boolean nextDays) {
        db.sql("update pay_month set pool = ?, next_days = ? where id = ?").params(pool, nextDays, month).update();
    }

    /** The last day it counts. Null: as planned. */
    void end(long month, LocalDate last) {
        db.sql("update pay_month set ended_on = ? where id = ?").param(1, last, java.sql.Types.DATE).param(2, month).update();
    }

    void remove(long month) {
        db.sql("delete from pay_month where id = ?").param(month).update();
    }

    List<Part> parts(long month) {
        return db.sql("select * from pay_month_part where month_id = ? order by id").param(month).query((rs, n) -> new Part(rs.getLong("id"),
                new Line(Kind.valueOf(rs.getString("kind")), rs.getObject("ref", Long.class), rs.getString("name"), rs.getString("icon"), rs.getObject("due", LocalDate.class), rs.getLong("amount")),
                rs.getObject("done_on", LocalDate.class), rs.getObject("goal_entry_id", Long.class))).list();
    }

    Part part(long month, long id) {
        return parts(month).stream().filter(p -> p.id() == id).findFirst().orElseThrow(() -> ApiException.notFound("part"));
    }

    void tick(long part, LocalDate on, Long goalEntry) {
        db.sql("update pay_month_part set done_on = ?, goal_entry_id = ? where id = ?").param(1, on, java.sql.Types.DATE).param(2, goalEntry, java.sql.Types.BIGINT).param(3, part).update();
    }

    /** Money that looks like his salary: it has the Salary category, or no category and about the amount and the day of his regular salary. The newest one. */
    Optional<Came> came(LocalDate since, Instant after, Long notThis, Long amount, LocalDate due) {
        return db.sql("""
                        select t.id, t.amount, t.txn_date, t.txn_at, a.name from txn t join account a on a.id = t.account_id left join category c on c.id = t.category_id
                        where t.deleted_at is null and t.status <> 'REVERSED' and t.type = 'INCOME' and t.txn_date >= :since and t.txn_at > :after and t.id <> :not
                          and (lower(c.name) = 'salary' or t.category_id is null and t.amount between :amount * 7 / 10 and :amount * 3 / 2 and abs(t.txn_date - cast(:due as date)) <= 7)
                        order by t.txn_at desc, t.id desc limit 1""")
                .param("since", since).param("after", Timestamp.from(after)).param("not", notThis == null ? -1 : notThis)
                .param("amount", amount == null ? -1 : amount).param("due", due == null ? since : due)
                .query((rs, n) -> new Came(rs.getLong(1), rs.getLong(2), rs.getObject(3, LocalDate.class), rs.getTimestamp(4).toInstant(), rs.getString(5))).optional();
    }

    record Came(long txnId, long amount, LocalDate date, Instant at, String account) {}
}
