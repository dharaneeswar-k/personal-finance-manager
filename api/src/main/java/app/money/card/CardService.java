package app.money.card;

import app.money.account.Account;
import app.money.account.AccountService;
import app.money.account.AccountService.AccountView;
import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.common.Money;
import app.money.invest.Holdings;
import app.money.notice.NoticeSource;
import app.money.rules.CardBill;
import app.money.rules.TxnType;
import app.money.transaction.Ledger;
import app.money.transaction.TransactionService;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Credit cards. A purchase is spending on its own day, so paying the bill is only a transfer from his bank to the card. */
@Service
public class CardService implements NoticeSource {
    private static final int FD_DAYS = 15;
    private final JdbcClient db;
    private final AccountService accounts;
    private final TransactionService transactions;
    private final Ledger ledger;
    private final Holdings holdings;
    private final IndiaTime time;

    CardService(JdbcClient db, AccountService accounts, TransactionService transactions, Ledger ledger, Holdings holdings, IndiaTime time) {
        this.db = db;
        this.accounts = accounts;
        this.transactions = transactions;
        this.ledger = ledger;
        this.holdings = holdings;
        this.time = time;
    }

    /** owed and bill are null when he did not change them. bill: the part of owed that is on the last bill. */
    public record Edit(String name, long limit, Long owed, Long bill, int statementDay, int dueDay, int remindDays, Long fdId) {}

    public record BillView(LocalDate statementDate, LocalDate dueDate, long inDays, long openPaise) {}
    public record FdView(long id, String name, long valuePaise, LocalDate maturityDate, long inDays) {}
    public record Details(long limitPaise, long leftPaise, int statementDay, int dueDay, int remindDays, BillView bill, boolean billPaid, BillView next, FdView fd, boolean fdGone) {}

    /** owedPaise is minus when he paid too much. details is null for a card account that has no limit and dates yet. */
    public record CardView(long id, String name, long owedPaise, Details details) {}

    /** made: false when a payment the bank had already reported was used. */
    public record Paid(long txnId, boolean made) {}

    private record Row(long limit, int statementDay, int dueDay, int remindDays, Long fdId, LocalDate billStatement, long billAmount) {}

    @Transactional(readOnly = true)
    public List<CardView> list() {
        LocalDate today = time.today();
        Map<Long, Row> rows = rows();
        Map<Long, Holdings.Fd> fds = new HashMap<>();
        holdings.fds().forEach(f -> fds.put(f.id(), f));
        return accounts.list().stream().filter(a -> a.active() && a.type() == Account.Type.CARD).map(a -> view(a, rows.get(a.id()), fds, today)).toList();
    }

    private CardView view(AccountView a, Row r, Map<Long, Holdings.Fd> fds, LocalDate today) {
        long owed = -a.balancePaise();
        if (r == null) return new CardView(a.id(), a.name(), owed, null);
        CardBill last = CardBill.last(today, r.statementDay(), r.dueDay()), next = last.next(r.statementDay(), r.dueDay());
        long onBill = last.statement().equals(r.billStatement()) ? r.billAmount() : -a.openingBalancePaise() - ledger.movedUpTo(a.id(), last.statement());
        long open = CardBill.open(onBill, ledger.cameAfter(a.id(), last.statement()), owed);
        Holdings.Fd fd = r.fdId() == null ? null : fds.get(r.fdId());
        return new CardView(a.id(), a.name(), owed, new Details(r.limit(), r.limit() - owed, r.statementDay(), r.dueDay(), r.remindDays(),
                bill(last, open, today), onBill > 0 && open == 0, bill(next, Math.max(0, owed - open), today),
                fd == null ? null : new FdView(fd.id(), fd.name(), fd.valueOn(today), fd.end(), ChronoUnit.DAYS.between(today, fd.end())), r.fdId() != null && fd == null));
    }

    private static BillView bill(CardBill b, long open, LocalDate today) {
        return new BillView(b.statement(), b.due(), ChronoUnit.DAYS.between(today, b.due()), open);
    }

    @Transactional
    public long add(Edit e) {
        long owed = e.owed() == null ? 0 : e.owed();
        long id = accounts.add(e.name(), Account.Type.CARD, -owed);
        // When he does not know how much is on the last bill, all of it is. Then a payment is never missed.
        save(id, e, owed, e.bill() == null ? owed : e.bill());
        return id;
    }

    @Transactional
    public void change(long id, Edit e) {
        CardView card = find(id);
        if (e.owed() != null) {
            AccountView account = accounts.list().stream().filter(a -> a.id() == id).findFirst().orElseThrow();
            long moved = account.balancePaise() - account.openingBalancePaise();
            accounts.change(id, null, -e.owed() - moved, null, null);
        }
        accounts.change(id, e.name(), null, null, null);
        save(id, e, e.owed() == null ? Math.max(0, card.owedPaise()) : e.owed(), e.bill());
    }

    private void save(long id, Edit e, long owed, Long bill) {
        if (e.statementDay() == e.dueDay()) throw ApiException.bad("INVALID", "The bill day and the pay day cannot be the same.");
        if (bill != null && bill > owed) throw ApiException.bad("INVALID", "The last bill cannot be more than what you owe.");
        if (e.fdId() != null && holdings.fds().stream().noneMatch(f -> f.id() == e.fdId())) throw ApiException.notFound("FD");
        db.sql("""
                        insert into credit_card (account_id, credit_limit, statement_day, due_day, remind_days, investment_id) values (:id, :limit, :statement, :due, :remind, :fd)
                        on conflict (account_id) do update set credit_limit = excluded.credit_limit, statement_day = excluded.statement_day, due_day = excluded.due_day,
                          remind_days = excluded.remind_days, investment_id = excluded.investment_id""")
                .param("id", id).param("limit", e.limit()).param("statement", e.statementDay()).param("due", e.dueDay()).param("remind", e.remindDays()).param("fd", e.fdId()).update();
        if (bill == null) return;
        // Kept as the full bill, so what he already paid since then is not taken away twice.
        LocalDate statement = CardBill.last(time.today(), e.statementDay(), e.dueDay()).statement();
        db.sql("update credit_card set bill_statement = ?, bill_amount = ? where account_id = ?")
                .param(statement).param(bill + ledger.cameAfter(id, statement)).param(id).update();
    }

    /** He paid in his bank's app. All of the bill or a part of it. */
    @Transactional
    public Paid pay(long id, long from, long amount, String clientKey) {
        CardView card = find(id);
        AccountView bank = accounts.list().stream().filter(a -> a.id() == from).findFirst().orElseThrow(() -> ApiException.notFound("account"));
        if (bank.type() == Account.Type.CARD || bank.type() == Account.Type.INVESTMENT) throw ApiException.bad("INVALID", "Choose the bank you paid from.");
        Long known = alreadyReported(card, from, amount);
        if (known != null) {
            transactions.markAsTransfer(known, id);
            return new Paid(known, false);
        }
        return new Paid(transactions.add(new TransactionService.NewTxn(TxnType.TRANSFER_OUT, amount, from, id, null, card.name() + " bill",
                null, null, null, clientKey, null, null)).id(), true);
    }

    /** The bank's message about this payment came first, and it still waits in "Payments to check". */
    private Long alreadyReported(CardView card, long from, long amount) {
        LocalDate since = time.today().minusDays(5);
        if (card.details() != null && !card.details().bill().statementDate().isBefore(since)) since = card.details().bill().statementDate().plusDays(1);
        return db.sql("""
                        select id from txn where deleted_at is null and type = 'EXPENSE' and status = 'NEEDS_CHECK' and account_id = ? and amount = ? and txn_date >= ?
                        order by txn_at desc limit 1""")
                .param(from).param(amount).param(since).query(Long.class).optional().orElse(null);
    }

    /** Card money that has to leave his bank up to a day. A card without dates counts in full. */
    @Transactional(readOnly = true)
    public long dueUntil(LocalDate until) {
        long sum = 0;
        for (CardView c : list()) {
            if (c.details() == null) {
                sum += Math.max(0, c.owedPaise());
                continue;
            }
            for (BillView b : List.of(c.details().bill(), c.details().next())) if (!b.dueDate().isAfter(until)) sum += b.openPaise();
        }
        return sum;
    }

    private CardView find(long id) {
        return list().stream().filter(c -> c.id() == id).findFirst().orElseThrow(() -> ApiException.notFound("card"));
    }

    private Map<Long, Row> rows() {
        Map<Long, Row> out = new HashMap<>();
        db.sql("select * from credit_card").query(rs -> {
            out.put(rs.getLong("account_id"), new Row(rs.getLong("credit_limit"), rs.getInt("statement_day"), rs.getInt("due_day"), rs.getInt("remind_days"),
                    rs.getObject("investment_id", Long.class), rs.getObject("bill_statement", LocalDate.class), rs.getLong("bill_amount")));
        });
        return out;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Draft> drafts(LocalDate today) {
        List<Draft> out = new ArrayList<>();
        for (CardView c : list()) {
            Details d = c.details();
            if (d == null) continue;
            String link = "/plan/cards/" + c.id();
            BillView b = d.bill();
            if (b.openPaise() > 0 && b.inDays() <= d.remindDays()) {
                String when = b.inDays() < 0 ? "late" : b.inDays() == 0 ? "today" : "soon";
                out.add(new Draft("card:%d:%s:%s".formatted(c.id(), b.dueDate(), when), c.name() + (b.inDays() < 0 ? " bill was due" : " bill is due " + in(b.inDays())),
                        Money.rupees(b.openPaise()) + " to pay. Pay it in your bank app, then note it here.", link + "#pay"));
            }
            FdView fd = d.fd();
            if (fd != null && fd.inDays() <= FD_DAYS) {
                out.add(new Draft("card:%d:fd:%d:%s".formatted(c.id(), fd.id(), fd.maturityDate()),
                        "The FD behind " + c.name() + (fd.inDays() > 0 ? " matures " + in(fd.inDays()) : " has matured"), "Ask your bank what happens to the card.", link));
            }
        }
        return out;
    }

    private static String in(long days) {
        return days == 0 ? "today" : days == 1 ? "tomorrow" : "in " + days + " days";
    }
}
