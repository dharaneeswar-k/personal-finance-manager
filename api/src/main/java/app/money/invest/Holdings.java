package app.money.invest;

import app.money.account.Account;
import app.money.account.AccountService;
import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.rules.FdMath;
import app.money.rules.Lots;
import app.money.rules.Lots.Lot;
import app.money.rules.Repeat;
import app.money.transaction.TransactionService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Everything that changes what he owns. */
@Service
public class Holdings {
    public enum Type { FD, STOCK, FUND, GOLD }

    private final JdbcClient db;
    private final InvestmentMoney money;
    private final PriceService prices;
    private final TransactionService transactions;
    private final AccountService accounts;
    private final IndiaTime time;

    Holdings(JdbcClient db, InvestmentMoney money, PriceService prices, TransactionService transactions, AccountService accounts, IndiaTime time) {
        this.db = db;
        this.money = money;
        this.prices = prices;
        this.transactions = transactions;
        this.accounts = accounts;
        this.time = time;
    }

    public record Fd(long id, String name, long accountId, long amount, BigDecimal rate, int months, LocalDate start, LocalDate end,
                     Long bankMaturity, boolean paidOut, boolean remind, String status) {
        public long maturity() {
            return bankMaturity != null ? bankMaturity : paidOut ? amount : FdMath.maturity(amount, rate, months);
        }

        public long valueOn(LocalDate day) {
            return paidOut ? amount : FdMath.valueOn(day, amount, rate, start, end, maturity());
        }

        /** What it earns between two days, inside the deposit or paid to his bank. Nothing after it ends. */
        long interest(LocalDate from, LocalDate to) {
            if (!paidOut) return valueOn(to) - valueOn(from);
            return from.isBefore(end) ? FdMath.paidOut(amount, rate, ChronoUnit.DAYS.between(from, to.isBefore(end) ? to : end)) : 0;
        }
    }

    public record Buy(BigDecimal quantity, long cost, LocalDate date, long accountId) {}
    public record Holding(long id, Type type, String name, String code, Integer purity) {}
    public record Sip(long amount, int day, long accountId, LocalDate nextDue) {}
    public record SipOf(long id, String name, String code, Sip sip) {}
    public record SipDue(long id, String name, long amount, long accountId, LocalDate date) {}
    /** addedBank: the account that came with it, new or no longer hidden, else null. */
    public record AddedFd(long id, Long addedBank) {}

    // Fixed deposits

    @Transactional
    public long addFd(long accountId, long amount, BigDecimal rate, int months, LocalDate start, boolean remind) {
        notLater(start);
        String bank = db.sql("select name from account where id = ? and type = 'BANK'").param(accountId).query(String.class).optional().orElseThrow(() -> ApiException.notFound("bank"));
        String name = bank + " FD";
        Long txn = money.pay(accountId, amount, start, name);
        return insertFd(name, accountId, amount, rate, months, start, remind, txn);
    }

    /**
     * A bank that is not in the app yet, or hidden, comes with its FD. That money was never counted here, so nothing leaves an account.
     * balance: what is in the bank now, null when he does not know.
     */
    @Transactional
    public AddedFd addFdInBank(String bank, Long balance, long amount, BigDecimal rate, int months, LocalDate start, boolean remind) {
        Long known = accounts.bankNamed(bank).orElse(null);
        if (known != null && !accounts.bringBack(known, balance)) return new AddedFd(addFd(known, amount, rate, months, start, remind), null);
        notLater(start);
        long account = known != null ? known : accounts.add(bank, Account.Type.BANK, balance == null ? 0 : balance);
        return new AddedFd(insertFd(bank.strip() + " FD", account, amount, rate, months, start, remind, null), account);
    }

    private long insertFd(String name, long accountId, long amount, BigDecimal rate, int months, LocalDate start, boolean remind, Long txn) {
        long id = insert(Type.FD, name, null, null);
        db.sql("""
                        insert into fixed_deposit (investment_id, account_id, amount, rate, months, start_date, maturity_date, remind, txn_id)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                .param(id).param(accountId).param(amount).param(rate).param(months).param(start).param(FdMath.maturityDate(start, months)).param(remind).param(txn).update();
        return id;
    }

    @Transactional
    public void changeFd(long id, Long bankMaturity, boolean paidOut, boolean remind) {
        openFd(id);
        db.sql("update fixed_deposit set bank_maturity_amount = ?, interest_paid_out = ?, remind = ? where investment_id = ?")
                .param(bankMaturity).param(paidOut).param(remind).param(id).update();
    }

    /** At maturity or early: what he put in comes back as a transfer, the rest is interest. */
    @Transactional
    public void closeFd(long id, long received, LocalDate day, long toAccount) {
        notLater(day);
        Fd fd = openFd(id);
        if (day.isBefore(fd.start())) throw ApiException.bad("INVALID", "This is before the FD started.");
        money.bringBack(toAccount, Math.min(received, fd.amount()), day, fd.name());
        if (received > fd.amount()) money.interest(toAccount, received - fd.amount(), day, fd.name());
        end(id, "CLOSED");
    }

    /** The bank started it again with the full amount. No money came to his account, so nothing is booked. */
    @Transactional
    public long renewFd(long id, long amount, BigDecimal rate, int months) {
        Fd fd = openFd(id);
        if (time.today().isBefore(fd.end())) throw ApiException.bad("NOT_YET", "This FD has not matured yet.");
        end(id, "RENEWED");
        long next = insertFd(fd.name(), fd.accountId(), amount, rate, months, fd.end(), fd.remind(), null);
        db.sql("update credit_card set investment_id = ? where investment_id = ?").param(next).param(id).update(); // the new FD now stands behind the same card
        return next;
    }

    private void end(long id, String status) {
        db.sql("update fixed_deposit set status = ? where investment_id = ?").param(status).param(id).update();
        db.sql("update investment set active = false where id = ?").param(id).update();
    }

    public List<Fd> fds() {
        return fds("i.active and f.status = 'OPEN'");
    }

    /** With those he renewed: what they earned is inside the next one. */
    List<Fd> fdsSoFar() {
        return fds("i.active and f.status = 'OPEN' or f.status = 'RENEWED'");
    }

    private List<Fd> fds(String which) {
        return db.sql("select f.*, i.name from fixed_deposit f join investment i on i.id = f.investment_id where " + which + " order by f.maturity_date, i.id")
                .query((rs, n) -> new Fd(rs.getLong("investment_id"), rs.getString("name"), rs.getLong("account_id"), rs.getLong("amount"),
                        rs.getBigDecimal("rate").stripTrailingZeros(), rs.getInt("months"), rs.getObject("start_date", LocalDate.class), rs.getObject("maturity_date", LocalDate.class),
                        rs.getObject("bank_maturity_amount", Long.class), rs.getBoolean("interest_paid_out"), rs.getBoolean("remind"), rs.getString("status"))).list();
    }

    Fd openFd(long id) {
        return fds().stream().filter(f -> f.id() == id).findFirst().orElseThrow(() -> ApiException.notFound("FD"));
    }

    // Stocks, funds and gold

    /** The same stock or fund again is another buy, not a second holding. buy null: a new SIP that has not bought anything yet. priceToday: when he knows it. */
    @Transactional
    public long add(Type type, String name, String code, Integer purity, Buy buy, Sip sip, BigDecimal priceToday) {
        if (buy == null && sip == null) throw ApiException.bad("INVALID", "Type what you bought.");
        if (buy != null) notLater(buy.date());
        String clean = name.strip(), key = switch (type) {
            case STOCK -> code == null || code.isBlank() ? clean.toUpperCase(Locale.ROOT) : code.strip().toUpperCase(Locale.ROOT);
            case FUND -> code == null || code.isBlank() ? "OWN:" + clean.toUpperCase(Locale.ROOT) : code.strip();
            case GOLD -> "GOLD" + purity;
            case FD -> throw new IllegalArgumentException("FD has its own form");
        };
        long id = db.sql("select id from investment where active and type = ? and code = ?").param(type.name()).param(key).query(Long.class).optional()
                .orElseGet(() -> insert(type, clean, key, purity));
        if (type == Type.FUND) prices.copyToOwned(); // first, so the real price is used and not what he paid
        if (sip != null && sip(id) != null) throw ApiException.bad("HAS_SIP", "You already have a SIP in this fund. Open it to change the amount.");
        if (buy != null) buyMore(id, buy);
        if (sip != null) setSip(id, sip);
        if (priceToday != null) typePrice(id, priceToday);
        return id;
    }

    @Transactional
    public void buyMore(long id, Buy buy) {
        notLater(buy.date());
        Holding h = holding(id);
        Long txn = money.pay(buy.accountId(), buy.cost(), buy.date(), h.name());
        db.sql("insert into investment_lot (investment_id, bought_on, quantity, cost, txn_id) values (?, ?, ?, ?, ?)")
                .param(id).param(buy.date()).param(buy.quantity()).param(buy.cost()).param(txn).update();
        // What he paid is a true price for that day, so he never starts with an empty value. Charges make it a little high.
        if (buy.cost() > 0 && !prices.latest().containsKey(h.code())) {
            prices.type(h.code(), BigDecimal.valueOf(buy.cost()).movePointLeft(2).divide(buy.quantity(), 4, RoundingMode.HALF_UP), buy.date());
        }
    }

    @Transactional
    public long sell(long id, BigDecimal quantity, long received, LocalDate day, long toAccount) {
        notLater(day);
        Holding h = holding(id);
        List<Lot> lots = lots(id);
        if (total(lots).compareTo(quantity) < 0) throw ApiException.bad("TOO_MUCH", "You do not have that many.");
        var sold = Lots.sell(lots, quantity);
        save(sold.left());
        Long txn = money.bringBack(toAccount, received, day, h.name());
        db.sql("insert into investment_sale (investment_id, sold_on, quantity, received, profit, txn_id) values (?, ?, ?, ?, ?, ?)")
                .param(id).param(day).param(quantity).param(received).param(received - sold.cost()).param(txn).update();
        endIfEmpty(id);
        return received - sold.cost();
    }

    /** A bonus or a split: the count changes, what he paid does not. */
    @Transactional
    public void changeQuantity(long id, BigDecimal newTotal) {
        Holding h = holding(id);
        List<Lot> lots = lots(id);
        if (lots.isEmpty()) throw ApiException.bad("INVALID", "There is nothing to change yet.");
        BigDecimal old = total(lots);
        save(Lots.scale(lots, newTotal));
        var last = prices.latest().get(h.code());
        prices.split(h.code(), old, newTotal);
        if (last != null) prices.type(h.code(), last.price().multiply(old).divide(newTotal, 4, RoundingMode.HALF_UP));
    }

    @Transactional
    public void typePrice(long id, BigDecimal price) {
        prices.type(holding(id).code(), price);
    }

    @Transactional
    public void setSip(long id, Sip sip) {
        if (holding(id).type() != Type.FUND) throw ApiException.bad("INVALID", "Only a fund has a monthly SIP.");
        db.sql("""
                        insert into sip (investment_id, amount, day_of_month, account_id, next_due) values (?, ?, ?, ?, ?)
                        on conflict (investment_id) do update set amount = excluded.amount, day_of_month = excluded.day_of_month, account_id = excluded.account_id, next_due = excluded.next_due""")
                .param(id).param(sip.amount()).param(sip.day()).param(sip.accountId()).param(sip.nextDue()).update();
    }

    @Transactional
    public void stopSip(long id) {
        db.sql("delete from sip where investment_id = ?").param(id).update();
        endIfEmpty(id);
    }

    /** Nothing left and no SIP that will buy more: it leaves the list. */
    private void endIfEmpty(long id) {
        if (lots(id).isEmpty() && sip(id) == null) db.sql("update investment set active = false where id = ?").param(id).update();
    }

    /** Every SIP he has, the next one first. */
    public List<SipOf> sips() {
        return db.sql("select i.id, i.name, i.code, s.amount, s.day_of_month, s.account_id, s.next_due from sip s join investment i on i.id = s.investment_id where i.active order by s.next_due, i.id")
                .query((rs, n) -> new SipOf(rs.getLong(1), rs.getString(2), rs.getString(3), new Sip(rs.getLong(4), rs.getInt(5), rs.getLong(6), rs.getObject(7, LocalDate.class)))).list();
    }

    /** What his SIPs will take from his banks from today up to a day. A late one is asked about instead: its money may be gone already. */
    public List<SipDue> sipsUntil(LocalDate until) {
        List<SipDue> out = new ArrayList<>();
        for (SipOf s : sips()) {
            for (LocalDate day = s.sip().nextDue(); !day.isAfter(until); day = Repeat.MONTHLY.after(day, s.sip().day())) {
                if (!day.isBefore(time.today())) out.add(new SipDue(s.id(), s.name(), s.sip().amount(), s.sip().accountId(), day));
            }
        }
        out.sort(Comparator.comparing(SipDue::date));
        return out;
    }

    /** due is the one he saw, so a double tap counts once. units null: skipped this month. */
    @Transactional
    public void sipDone(long id, LocalDate due, BigDecimal units) {
        db.sql("select investment_id from sip where investment_id = ? for update").param(id).query(Long.class).optional().orElseThrow(() -> ApiException.notFound("SIP"));
        Sip sip = sip(id);
        if (!sip.nextDue().equals(due)) throw ApiException.bad("CHANGED", "This was already done. Look at the list again.");
        if (units != null) buyMore(id, new Buy(units, sip.amount(), due.isAfter(time.today()) ? time.today() : due, sip.accountId()));
        db.sql("update sip set next_due = ? where investment_id = ?").param(Repeat.MONTHLY.after(due, sip.day())).param(id).update();
    }

    /** Added by mistake: it goes away together with the transfers it made. */
    @Transactional
    public void remove(long id) {
        if (db.sql("update investment set active = false where id = ? and active").param(id).update() == 0) throw ApiException.notFound("investment");
        txnsOf(id).forEach(transactions::deleteIfThere);
    }

    @Transactional
    public void restore(long id) {
        db.sql("update investment set active = true where id = ?").param(id).update();
        txnsOf(id).forEach(t -> transactions.restore(t));
    }

    private List<Long> txnsOf(long id) {
        return db.sql("select txn_id from investment_lot where investment_id = :id union select txn_id from fixed_deposit where investment_id = :id")
                .param("id", id).query(Long.class).list().stream().filter(Objects::nonNull).toList();
    }

    public List<Holding> holdings() {
        return db.sql("select id, type, name, code, purity from investment where active and type <> 'FD' order by array_position(array['STOCK','FUND','GOLD'], type), id")
                .query((rs, n) -> new Holding(rs.getLong(1), Type.valueOf(rs.getString(2)), rs.getString(3), rs.getString(4), rs.getObject(5, Integer.class))).list();
    }

    Holding holding(long id) {
        return holdings().stream().filter(h -> h.id() == id).findFirst().orElseThrow(() -> ApiException.notFound("investment"));
    }

    List<Lot> lots(long id) {
        return db.sql("select id, quantity, cost from investment_lot where investment_id = ? order by bought_on, id").param(id)
                .query((rs, n) -> new Lot(rs.getLong(1), rs.getBigDecimal(2), rs.getLong(3))).list();
    }

    Sip sip(long id) {
        return db.sql("select amount, day_of_month, account_id, next_due from sip where investment_id = ?").param(id)
                .query((rs, n) -> new Sip(rs.getLong(1), rs.getInt(2), rs.getLong(3), rs.getObject(4, LocalDate.class))).optional().orElse(null);
    }

    static BigDecimal total(List<Lot> lots) {
        return lots.stream().map(Lot::quantity).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** A used-up lot is deleted; its story stays in the sale and in History. */
    private void save(List<Lot> lots) {
        for (Lot l : lots) {
            if (l.quantity().signum() == 0) db.sql("delete from investment_lot where id = ?").param(l.id()).update();
            else db.sql("update investment_lot set quantity = ?, cost = ? where id = ?").param(l.quantity()).param(l.cost()).param(l.id()).update();
        }
    }

    private long insert(Type type, String name, String code, Integer purity) {
        return db.sql("insert into investment (type, name, code, purity) values (?, ?, ?, ?) returning id").param(type.name()).param(name).param(code).param(purity).query(Long.class).single();
    }

    private void notLater(LocalDate day) {
        if (day.isAfter(time.today())) throw ApiException.bad("FUTURE", "This date is in the future.");
    }
}
