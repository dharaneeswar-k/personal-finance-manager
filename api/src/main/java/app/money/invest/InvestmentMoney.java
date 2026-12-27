package app.money.invest;

import app.money.account.Accounts;
import app.money.common.ApiException;
import app.money.rules.TxnType;
import app.money.transaction.TransactionService;
import java.time.LocalDate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Moves money between his bank and the hidden Investments account. Always a transfer, never spending. */
@Component
class InvestmentMoney {
    private final JdbcClient db;
    private final TransactionService transactions;
    private final Accounts accounts;

    InvestmentMoney(JdbcClient db, TransactionService transactions, Accounts accounts) {
        this.db = db;
        this.transactions = transactions;
        this.accounts = accounts;
    }

    long account() {
        return db.sql("select id from account where type = 'INVESTMENT' order by id limit 1").query(Long.class).single();
    }

    /**
     * The transfer that paid for something. A payment the bank already reported is used instead of a new one.
     * Something bought before he started counting an account is already missing from its opening balance, so it needs none: null.
     */
    Long pay(long from, long amount, LocalDate day, String name) {
        checkBank(from);
        Long known = db.sql("""
                        select t.id from txn t where t.deleted_at is null and t.account_id = :from and t.amount = :amount and t.txn_date between :a and :b
                          and (t.type = 'TRANSFER_OUT' and exists (select 1 from txn i where i.transfer_group = t.transfer_group and i.account_id = :inv and i.id <> t.id)
                               or t.type = 'EXPENSE' and t.status = 'NEEDS_CHECK')
                          and not exists (select 1 from investment_lot l where l.txn_id = t.id) and not exists (select 1 from fixed_deposit f where f.txn_id = t.id)
                        order by abs(t.txn_date - :day), t.type desc limit 1""")
                .param("from", from).param("amount", amount).param("a", day.minusDays(5)).param("b", day.plusDays(5)).param("inv", account()).param("day", day)
                .query(Long.class).optional().orElse(null);
        if (known != null) {
            if (!transactions.one(known).type().isTransfer()) transactions.markAsTransfer(known, account());
            return known;
        }
        if (!day.isAfter(countedSince(from).minusDays(1))) return null;
        return transactions.add(new TransactionService.NewTxn(TxnType.TRANSFER_OUT, amount, from, account(), null, name, null, day, null, null, null, null)).id();
    }

    Long bringBack(long to, long amount, LocalDate day, String name) {
        checkBank(to);
        if (amount == 0) return null;
        return transactions.add(new TransactionService.NewTxn(TxnType.TRANSFER_OUT, amount, account(), to, null, name, null, day, null, null, null, null)).id();
    }

    Long interest(long to, long amount, LocalDate day, String name) {
        Long category = db.sql("select id from category where kind = 'INCOME' and lower(name) = 'interest' limit 1").query(Long.class).single();
        return transactions.add(new TransactionService.NewTxn(TxnType.INCOME, amount, to, null, category, name + " interest", null, day, null, null, null, null)).id();
    }

    /** Sent to investments, but he has not said yet what he bought. */
    long notPlaced() {
        return db.sql("""
                        select coalesce(sum(t.amount), 0) from txn t where t.deleted_at is null and t.type = 'TRANSFER_OUT'
                          and exists (select 1 from txn i where i.transfer_group = t.transfer_group and i.account_id = :inv and i.id <> t.id)
                          and not exists (select 1 from investment_lot l where l.txn_id = t.id) and not exists (select 1 from fixed_deposit f where f.txn_id = t.id)
                          and not exists (select 1 from investment_sale s where s.txn_id = t.id)""")
                .param("inv", account()).query(Long.class).single();
    }

    private LocalDate countedSince(long accountId) {
        LocalDate opening = accounts.findById(accountId).orElseThrow(() -> ApiException.notFound("account")).getOpeningDate();
        if (opening != null) return opening;
        LocalDate first = db.sql("select min(txn_date) from txn where account_id = ? and deleted_at is null").param(accountId).query(LocalDate.class).optional().orElse(null);
        LocalDate start = db.sql("select undiyal_start from app_user limit 1").query(LocalDate.class).optional().orElse(null);
        if (first == null && start == null) return LocalDate.of(1, 1, 1).plusYears(9998); // nothing is counted yet
        return first == null ? start : start == null || first.isBefore(start) ? first : start;
    }

    private void checkBank(long id) {
        if (accounts.findById(id).filter(a -> a.getType() != app.money.account.Account.Type.INVESTMENT).isEmpty()) throw ApiException.notFound("account");
    }
}
