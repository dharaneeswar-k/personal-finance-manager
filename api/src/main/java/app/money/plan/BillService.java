package app.money.plan;

import app.money.category.Categories;
import app.money.category.Category;
import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.common.Money;
import app.money.notice.NoticeSource;
import app.money.rules.Repeat;
import app.money.rules.TxnType;
import app.money.transaction.TransactionService;
import app.money.transaction.TxnSource;
import app.money.transaction.TxnView;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Bills and regular income. Nothing is ever paid or booked by itself: he confirms each one. */
@Service
public class BillService implements NoticeSource {
    private final JdbcClient db;
    private final TransactionService transactions;
    private final Categories categories;
    private final IndiaTime time;

    BillService(JdbcClient db, TransactionService transactions, Categories categories, IndiaTime time) {
        this.db = db;
        this.transactions = transactions;
        this.categories = categories;
        this.time = time;
    }

    public record Edit(String name, long amount, long categoryId, long accountId, Repeat repeats, LocalDate nextDue, int remindDays) {}

    /** maybePaid: an entry he already has that looks like this bill. canUndo: the last "paid" or "skip" can be taken back. */
    public record BillView(long id, String name, long amountPaise, boolean moneyIn, long categoryId, String category, String icon,
                           long accountId, Repeat repeats, LocalDate nextDue, long inDays, int remindDays, boolean canUndo, TxnView maybePaid) {}

    private record Row(long id, Edit bill, int dueDay) {}

    @Transactional(readOnly = true)
    public List<BillView> list() {
        LocalDate today = time.today();
        return rows().stream().map(r -> {
            Edit b = r.bill();
            Category c = categories.findById(b.categoryId()).orElseThrow();
            boolean in = c.getKind() == Category.Kind.INCOME;
            return new BillView(r.id(), b.name(), b.amount(), in, b.categoryId(), c.getName(), c.getIcon(), b.accountId(), b.repeats(), b.nextDue(),
                    ChronoUnit.DAYS.between(today, b.nextDue()), b.remindDays(), lastPayment(r.id()) != null, maybePaid(b, in));
        }).toList();
    }

    @Transactional
    public long add(Edit b) {
        return db.sql("""
                        insert into bill (name, amount, category_id, account_id, repeats, due_day, next_due, remind_days)
                        values (:name, :amount, :category, :account, :repeats, :day, :due, :remind) returning id""")
                .param("name", b.name().strip()).param("amount", b.amount()).param("category", b.categoryId()).param("account", b.accountId())
                .param("repeats", b.repeats().name()).param("day", b.nextDue().getDayOfMonth()).param("due", b.nextDue()).param("remind", b.remindDays())
                .query(Long.class).single();
    }

    @Transactional
    public void change(long id, Edit b) {
        Row old = find(id);
        int day = old.bill().nextDue().equals(b.nextDue()) ? old.dueDay() : b.nextDue().getDayOfMonth();
        db.sql("""
                        update bill set name = :name, amount = :amount, category_id = :category, account_id = :account,
                          repeats = :repeats, due_day = :day, next_due = :due, remind_days = :remind where id = :id""")
                .param("name", b.name().strip()).param("amount", b.amount()).param("category", b.categoryId()).param("account", b.accountId())
                .param("repeats", b.repeats().name()).param("day", day).param("due", b.nextDue()).param("remind", b.remindDays()).param("id", id).update();
    }

    /** Entries already made from it stay in History. */
    @Transactional
    public void remove(long id) {
        db.sql("update bill set active = false where id = ?").param(id).update();
    }

    @Transactional
    public void restore(long id) {
        db.sql("update bill set active = true where id = ?").param(id).update();
    }

    /** txnId: he already has the entry. Otherwise one is made. due: which one he saw, so a double tap pays once. */
    @Transactional
    public void paid(long id, LocalDate due, Long amount, Long txnId) {
        Row row = lock(id, due);
        Edit b = row.bill();
        long entry;
        if (txnId != null) {
            entry = transactions.one(txnId).id();
        } else {
            boolean in = categories.findById(b.categoryId()).orElseThrow().getKind() == Category.Kind.INCOME;
            entry = transactions.add(new TransactionService.NewTxn(in ? TxnType.INCOME : TxnType.EXPENSE, amount == null ? b.amount() : amount,
                    b.accountId(), null, b.categoryId(), b.name(), null, null, null, null, null, TxnSource.Source.RECURRING)).id();
        }
        moveOn(row, entry, txnId == null);
    }

    /** The entry of the last time it was paid or arrived, or null. */
    public Long lastEntry(long id) {
        Payment last = lastPayment(id);
        return last == null ? null : last.txnId();
    }

    @Transactional
    public void skip(long id, LocalDate due) {
        moveOn(lock(id, due), null, false);
    }

    /** Takes back the last "paid" or "skip". An entry that this made is deleted; one he had stays. */
    @Transactional
    public void undo(long id) {
        Payment last = lastPayment(id);
        if (last == null) throw ApiException.bad("NOTHING", "There is nothing to undo.");
        if (last.madeEntry() && last.txnId() != null) transactions.deleteIfThere(last.txnId());
        db.sql("update bill set next_due = ?, active = true where id = ?").param(last.due()).param(id).update();
        db.sql("delete from bill_payment where id = ?").param(last.id()).update();
    }

    private void moveOn(Row row, Long txnId, boolean madeEntry) {
        Edit b = row.bill();
        db.sql("insert into bill_payment (bill_id, due, txn_id, made_entry) values (?, ?, ?, ?)")
                .param(row.id()).param(b.nextDue()).param(txnId).param(madeEntry).update();
        db.sql("update bill set next_due = ?, active = ? where id = ?")
                .param(b.repeats().after(b.nextDue(), row.dueDay())).param(b.repeats() != Repeat.ONCE).param(row.id()).update();
    }

    private Row lock(long id, LocalDate due) {
        db.sql("select id from bill where id = ? for update").param(id).query(Long.class).optional();
        Row row = find(id);
        if (!row.bill().nextDue().equals(due)) throw ApiException.bad("CHANGED", "This was already done. Look at the list again.");
        return row;
    }

    private record Payment(long id, LocalDate due, Long txnId, boolean madeEntry) {}

    private Payment lastPayment(long billId) {
        return db.sql("select id, due, txn_id, made_entry from bill_payment where bill_id = ? order by id desc limit 1").param(billId)
                .query((rs, n) -> new Payment(rs.getLong(1), rs.getObject(2, LocalDate.class), rs.getObject(3, Long.class), rs.getBoolean(4)))
                .optional().orElse(null);
    }

    /** Same amount and direction, within 5 days of the due date, and not used for another bill. */
    private TxnView maybePaid(Edit b, boolean in) {
        return db.sql("""
                        select t.id from txn t where t.deleted_at is null and t.type = :type and t.amount = :amount
                          and t.txn_date between :from and :to and (t.category_id is null or t.category_id = :category)
                          and not exists (select 1 from bill_payment p where p.txn_id = t.id) and not exists (select 1 from loan_payment l where l.txn_id = t.id)
                        order by abs(t.txn_date - :due) limit 1""")
                .param("type", in ? "INCOME" : "EXPENSE").param("amount", b.amount()).param("category", b.categoryId())
                .param("from", b.nextDue().minusDays(5)).param("to", b.nextDue().plusDays(5)).param("due", b.nextDue())
                .query(Long.class).optional().map(transactions::one).orElse(null);
    }

    private List<Row> rows() {
        return db.sql("select * from bill where active order by next_due, id").query((rs, n) -> new Row(rs.getLong("id"), new Edit(
                rs.getString("name"), rs.getLong("amount"), rs.getLong("category_id"), rs.getLong("account_id"), Repeat.valueOf(rs.getString("repeats")),
                rs.getObject("next_due", LocalDate.class), rs.getInt("remind_days")), rs.getInt("due_day"))).list();
    }

    private Row find(long id) {
        return rows().stream().filter(r -> r.id() == id).findFirst().orElseThrow(() -> ApiException.notFound("bill"));
    }

    /** One time that a bill has to be paid, or that regular money comes. */
    public record ToPay(long id, String name, String icon, long amountPaise, LocalDate due) {}

    /** Bills still to pay up to a day. A weekly one is there once for each week. Late ones are in it, money coming in is not. */
    @Transactional(readOnly = true)
    public List<ToPay> toPayUntil(LocalDate until) {
        return times(until, Category.Kind.EXPENSE).toList();
    }

    private Stream<ToPay> times(LocalDate until, Category.Kind kind) {
        List<ToPay> out = new ArrayList<>();
        for (Row r : rows()) {
            Edit b = r.bill();
            Category c = categories.findById(b.categoryId()).orElseThrow();
            if (c.getKind() != kind) continue;
            LocalDate due = b.nextDue();
            while (!due.isAfter(until)) {
                out.add(new ToPay(r.id(), b.name(), c.getIcon(), b.amount(), due));
                LocalDate next = b.repeats().after(due, r.dueDay());
                if (!next.isAfter(due)) break;
                due = next;
            }
        }
        return out.stream();
    }

    public long dueUntil(LocalDate until) {
        return toPayUntil(until).stream().mapToLong(ToPay::amountPaise).sum();
    }

    public record OtherPayment(String name, long amountPaise, LocalDate date) {}

    /**
     * True for an entry t that is a bill or an EMI. Also one that he never linked: it has the name of a bill or loan, or its amount and category.
     * A piece of SQL, so everything that leaves bills out leaves out the same ones.
     */
    public static final String IS_ONE = """
            exists (select 1 from bill_payment p where p.txn_id = t.id)
              or exists (select 1 from loan_payment l where l.txn_id = t.id) or exists (select 1 from loan_change h where h.txn_id = t.id)
              or exists (select 1 from loan l where l.active and (lower(l.name) = lower(t.merchant) or l.emi = t.amount and l.category_id = t.category_id))
              or exists (select 1 from bill b where b.active and (lower(b.name) = lower(t.merchant) or b.amount = t.amount and b.category_id = t.category_id))""";

    /**
     * What he paid between two days that is not one of his bills or EMIs, the largest first. Refunds are taken off.
     */
    @Transactional(readOnly = true)
    public List<OtherPayment> otherPayments(LocalDate from, LocalDate to) {
        return db.sql("""
                        select coalesce(t.merchant, t.note, c.name, 'A payment') as name,
                          case when t.type = 'REFUND' then -t.amount else t.amount - coalesce((select sum(r.amount) from txn r
                            where r.refund_of = t.id and r.deleted_at is null and r.status <> 'REVERSED'), 0) end as net, t.txn_date
                        from txn t left join category c on c.id = t.category_id
                        where t.deleted_at is null and t.status <> 'REVERSED' and t.txn_date between :from and :to
                          and (t.type = 'EXPENSE' or t.type = 'REFUND' and t.refund_of is null)
                          and not (""" + IS_ONE + """
                          )
                        order by net desc, t.id""")
                .param("from", from).param("to", to).query((rs, n) -> new OtherPayment(rs.getString(1), rs.getLong(2), rs.getObject(3, LocalDate.class))).list();
    }

    /** Regular money that comes after today, up to a day. What should be here already is left out: he has not confirmed it. */
    @Transactional(readOnly = true)
    public List<ToPay> toComeUntil(LocalDate until) {
        LocalDate today = time.today();
        return times(until, Category.Kind.INCOME).filter(t -> t.due().isAfter(today)).toList();
    }

    /** Regular money that should be here by now, the oldest first. */
    public record ToCome(long id, String name, long amountPaise) {}

    public Optional<ToCome> shouldHaveCome() {
        return moneyIn().filter(r -> !r.bill().nextDue().isAfter(time.today())).findFirst().map(r -> new ToCome(r.id(), r.bill().name(), r.bill().amount()));
    }

    /** Everything that comes back, as if it came every month: a yearly bill is one twelfth. Bills that come only once are left out. */
    @Transactional(readOnly = true)
    public long perMonth(boolean moneyIn) {
        long year = rows().stream().filter(r -> (categories.findById(r.bill().categoryId()).orElseThrow().getKind() == Category.Kind.INCOME) == moneyIn)
                .mapToLong(r -> r.bill().amount() * r.bill().repeats().timesAYear()).sum();
        return year / 12;
    }

    public boolean hasRegularIncome() {
        return moneyIn().findAny().isPresent();
    }

    private Stream<Row> moneyIn() {
        return rows().stream().filter(r -> categories.findById(r.bill().categoryId()).orElseThrow().getKind() == Category.Kind.INCOME);
    }

    /** next: when it should come. after: the one after that. */
    public record Salary(long billId, String name, long amountPaise, long categoryId, LocalDate next, LocalDate after) {}

    /** His regular Salary. Without one, the largest money that comes regularly. */
    @Transactional(readOnly = true)
    public Optional<Salary> salary() {
        return moneyIn().filter(r -> r.bill().repeats() != Repeat.ONCE)
                .max(Comparator.comparing((Row r) -> categories.findById(r.bill().categoryId()).orElseThrow().getName().equalsIgnoreCase("Salary")).thenComparing(r -> r.bill().amount()))
                .map(r -> new Salary(r.id(), r.bill().name(), r.bill().amount(), r.bill().categoryId(), r.bill().nextDue(), r.bill().repeats().after(r.bill().nextDue(), r.dueDay())));
    }

    /** The next regular Salary, or null when he has not added one. */
    public LocalDate nextSalary() {
        return rows().stream().map(Row::bill)
                .filter(b -> categories.findById(b.categoryId()).filter(c -> c.getKind() == Category.Kind.INCOME && c.getName().equalsIgnoreCase("Salary")).isPresent())
                .map(Edit::nextDue).filter(Objects::nonNull).min(LocalDate::compareTo).orElse(null);
    }

    @Override
    public List<Draft> drafts(LocalDate today) {
        return list().stream().filter(b -> b.inDays() <= b.remindDays()).map(b -> {
            String when = b.inDays() < 0 ? "late" : b.inDays() == 0 ? "today" : "soon";
            String title = b.moneyIn() ? (b.inDays() > 0 ? b.name() + " comes " + in(b.inDays()) : "Did " + b.name() + " arrive?")
                    : b.inDays() < 0 ? b.name() + " was due" : b.name() + " is due " + in(b.inDays());
            return new Draft("bill:%d:%s:%s".formatted(b.id(), b.nextDue(), when), title,
                    Money.rupees(b.amountPaise()) + (b.moneyIn() ? ". Tap to confirm it." : ". Tap to mark it paid."), "/plan/bills?open=" + b.id());
        }).toList();
    }

    private static String in(long days) {
        return days == 0 ? "today" : days == 1 ? "tomorrow" : "in " + days + " days";
    }
}
