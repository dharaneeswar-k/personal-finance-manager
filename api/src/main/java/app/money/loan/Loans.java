package app.money.loan;

import app.money.common.ApiException;
import app.money.rules.LoanPlan;
import app.money.rules.LoanPlan.Keep;
import app.money.rules.LoanPlan.Terms;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The three loan tables. Only reads and writes rows: the sums are in rules, the decisions in LoanService. */
@Repository
class Loans {
    private final JdbcClient db;

    Loans(JdbcClient db) {
        this.db = db;
    }

    enum Kind {
        PRODUCT("phone"), PERSONAL("loan"), VEHICLE("travel"), HOME("house"), EDUCATION("study"), GOLD("gold"), CARD("credit-card"), OTHER("loan");

        final String icon;

        Kind(String icon) {
            this.icon = icon;
        }
    }

    /** What he types. closeCharge is null when he does not know it. */
    record Edit(String name, Kind kind, long amount, BigDecimal rate, boolean floating, int months, long emi, LocalDate firstDue, int paidBefore,
                long accountId, long fee, BigDecimal closeCharge, int remindDays) {
        Terms terms() {
            return new Terms(amount, rate, months, emi, firstDue);
        }
    }

    /** moneyIn: how much of it came to his own bank. */
    record Loan(long id, Edit about, long categoryId, Long moneyTxn, boolean moneyMade, long moneyIn, LocalDate addedOn) {}
    record Payment(long id, int number, LocalDate paidOn, long amount, Long txnId, boolean madeEntry) {}
    /** charge: what the bank took for it, with GST. */
    record Change(long id, LoanPlan.Change what, long charge, Long txnId, boolean madeEntry) {}

    List<LoanState> all() {
        Map<Long, List<Payment>> payments = new HashMap<>();
        db.sql("select * from loan_payment order by loan_id, number").query(rs -> {
            payments.computeIfAbsent(rs.getLong("loan_id"), k -> new ArrayList<>()).add(new Payment(rs.getLong("id"), rs.getInt("number"),
                    rs.getObject("paid_on", LocalDate.class), rs.getLong("amount"), rs.getObject("txn_id", Long.class), rs.getBoolean("made_entry")));
        });
        Map<Long, List<Change>> changes = new HashMap<>();
        db.sql("select * from loan_change order by loan_id, on_date, id").query(rs -> {
            changes.computeIfAbsent(rs.getLong("loan_id"), k -> new ArrayList<>()).add(new Change(rs.getLong("id"),
                    new LoanPlan.Change(LoanPlan.Kind.valueOf(rs.getString("kind")), rs.getObject("on_date", LocalDate.class), rs.getLong("amount"), rs.getBigDecimal("rate"), Keep.valueOf(rs.getString("keeps"))),
                    rs.getLong("charge"), rs.getObject("txn_id", Long.class), rs.getBoolean("made_entry")));
        });
        return db.sql("select * from loan where active order by id").query((rs, n) -> {
            long id = rs.getLong("id");
            Edit about = new Edit(rs.getString("name"), Kind.valueOf(rs.getString("kind")), rs.getLong("amount"), rs.getBigDecimal("rate"), rs.getBoolean("floating"), rs.getInt("months"),
                    rs.getLong("emi"), rs.getObject("first_due", LocalDate.class), rs.getInt("paid_before"), rs.getLong("account_id"), rs.getLong("fee"), rs.getBigDecimal("close_charge"), rs.getInt("remind_days"));
            return new LoanState(new Loan(id, about, rs.getLong("category_id"), rs.getObject("money_txn_id", Long.class), rs.getBoolean("money_made"), rs.getLong("money_amount"),
                    rs.getObject("added_on", LocalDate.class)), payments.getOrDefault(id, List.of()), changes.getOrDefault(id, List.of()));
        }).list();
    }

    LoanState one(long id) {
        return all().stream().filter(l -> l.id() == id).findFirst().orElseThrow(() -> ApiException.notFound("loan"));
    }

    /** Waits until nobody else changes this loan. */
    LoanState lock(long id) {
        db.sql("select id from loan where id = ? for update").param(id).query(Long.class).optional();
        return one(id);
    }

    long add(Edit e, long category, LocalDate today) {
        return db.sql("""
                        insert into loan (name, kind, amount, rate, floating, months, emi, first_due, paid_before, account_id, category_id, fee, close_charge, remind_days, added_on)
                        values (:name, :kind, :amount, :rate, :floating, :months, :emi, :first, :before, :account, :category, :fee, :charge, :remind, :today) returning id""")
                .params(params(e)).param("category", category).param("today", today).query(Long.class).single();
    }

    void change(long id, Edit e) {
        db.sql("""
                        update loan set name = :name, kind = :kind, amount = :amount, rate = :rate, floating = :floating, months = :months, emi = :emi, first_due = :first,
                          paid_before = :before, account_id = :account, fee = :fee, close_charge = :charge, remind_days = :remind where id = :id""")
                .params(params(e)).param("id", id).update();
    }

    private static Map<String, Object> params(Edit e) {
        Map<String, Object> out = new HashMap<>();
        out.put("name", e.name().strip());
        out.put("kind", e.kind().name());
        out.put("amount", e.amount());
        out.put("rate", e.rate());
        out.put("floating", e.floating());
        out.put("months", e.months());
        out.put("emi", e.emi());
        out.put("first", e.firstDue());
        out.put("before", e.paidBefore());
        out.put("account", e.accountId());
        out.put("fee", e.fee());
        out.put("charge", e.closeCharge());
        out.put("remind", e.remindDays());
        return out;
    }

    void money(long id, long txnId, boolean made, long amount) {
        db.sql("update loan set money_txn_id = ?, money_made = ?, money_amount = ? where id = ?").param(txnId).param(made).param(amount).param(id).update();
    }

    void show(long id, boolean active) {
        db.sql("update loan set active = ? where id = ?").param(active).param(id).update();
    }

    void addPayment(long id, int number, LocalDate paidOn, long amount, long txnId, boolean made) {
        db.sql("insert into loan_payment (loan_id, number, paid_on, amount, txn_id, made_entry) values (?, ?, ?, ?, ?, ?)")
                .param(id).param(number).param(paidOn).param(amount).param(txnId).param(made).update();
    }

    void removePayment(long paymentId) {
        db.sql("delete from loan_payment where id = ?").param(paymentId).update();
    }

    long addChange(long id, LoanPlan.Change c, long charge, Long txnId, boolean made) {
        return db.sql("insert into loan_change (loan_id, kind, on_date, amount, rate, keeps, charge, txn_id, made_entry) values (:loan, :kind, :date, :amount, :rate, :keeps, :charge, :txn, :made) returning id")
                .param("loan", id).param("kind", c.kind().name()).param("date", c.date()).param("amount", c.amount()).param("rate", c.rate()).param("keeps", c.keep().name())
                .param("charge", charge).param("txn", txnId).param("made", made).query(Long.class).single();
    }

    void removeChange(long changeId) {
        db.sql("delete from loan_change where id = ?").param(changeId).update();
    }

    /** An entry he already has that looks like this EMI: money out of the same account, from 1% less to 10% more (a late fee, GST), within 5 days, and not used for another payment. */
    Long maybePaid(LoanState l, LoanPlan.Month next) {
        return db.sql("""
                        select t.id from txn t where t.deleted_at is null and t.type = 'EXPENSE' and t.status <> 'REVERSED' and t.account_id = :account and t.amount between :low and :high
                          and t.txn_date between :from and :to and (t.category_id is null or t.category_id = :category or t.status = 'NEEDS_CHECK')
                          and not exists (select 1 from bill_payment p where p.txn_id = t.id) and not exists (select 1 from loan_payment p where p.txn_id = t.id)
                          and not exists (select 1 from loan_change c where c.txn_id = t.id)
                        order by abs(t.amount - :pay), abs(t.txn_date - :due), t.id limit 1""")
                .param("account", l.about().accountId()).param("low", next.pay() - next.pay() / 100).param("high", next.pay() + next.pay() / 10).param("category", l.loan().categoryId())
                .param("from", next.due().minusDays(5)).param("to", next.due().plusDays(5)).param("pay", next.pay()).param("due", next.due())
                .query(Long.class).optional().orElse(null);
    }

    /** The loan money, when the bank had reported it as money in. */
    Long maybeCame(long account, long amount, LocalDate since) {
        return db.sql("select id from txn where deleted_at is null and type = 'INCOME' and status <> 'REVERSED' and account_id = ? and amount = ? and txn_date >= ? order by txn_at desc limit 1")
                .param(account).param(amount).param(since).query(Long.class).optional().orElse(null);
    }
}
