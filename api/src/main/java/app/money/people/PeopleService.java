package app.money.people;

import app.money.common.ApiException;
import app.money.rules.TxnType;
import app.money.transaction.TransactionService;
import app.money.transaction.TxnView;
import app.money.transaction.Txns;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Who owes whom. The balance is always worked out from the entries. Lending is not spending. */
@Service
public class PeopleService {
    private final JdbcClient db;
    private final TransactionService transactions;
    private final Txns txns;

    PeopleService(JdbcClient db, TransactionService transactions, Txns txns) {
        this.db = db;
        this.transactions = transactions;
        this.txns = txns;
    }

    /** balancePaise: plus when they owe him, minus when he owes them. */
    public record PersonView(long id, String name, long openingPaise, long balancePaise, List<TxnView> entries) {}
    public record Totals(long owedToMePaise, long iOwePaise, List<PersonView> people) {}

    @Transactional(readOnly = true)
    public Totals all() {
        List<PersonView> people = db.sql("select id, name, opening from person where active order by lower(name)").query((rs, n) -> {
            List<TxnView> entries = transactions.views(txns.findByPersonIdAndDeletedAtIsNullOrderByTxnAtDesc(rs.getLong(1)));
            // Money that left him raises what they owe. Money that came lowers it.
            long balance = rs.getLong(3) - entries.stream().mapToLong(TxnView::amountPaise).sum();
            return new PersonView(rs.getLong(1), rs.getString(2), rs.getLong(3), balance, entries);
        }).list();
        return new Totals(people.stream().mapToLong(p -> Math.max(0, p.balancePaise())).sum(),
                people.stream().mapToLong(p -> Math.max(0, -p.balancePaise())).sum(), people);
    }

    /** The same name again gives the person he already has. */
    @Transactional
    public long add(String name, long opening) {
        String clean = name.strip();
        return db.sql("select id from person where active and lower(name) = lower(?)").param(clean).query(Long.class).optional()
                .orElseGet(() -> db.sql("insert into person (name, opening) values (?, ?) returning id").param(clean).param(opening).query(Long.class).single());
    }

    /** The person with this name, made if new. For import. */
    @Transactional
    public long idOf(String name) {
        return add(name, 0);
    }

    @Transactional
    public void change(long id, String name, long opening) {
        String clean = name.strip();
        if (db.sql("select exists (select 1 from person where active and lower(name) = lower(?) and id <> ?)").param(clean).param(id).query(Boolean.class).single()) {
            throw ApiException.bad("NAME_TAKEN", "You already have someone with this name.");
        }
        if (db.sql("update person set name = ?, opening = ? where id = ? and active").param(clean).param(opening).param(id).update() == 0) throw ApiException.notFound("person");
        db.sql("update txn set merchant = ? where person_id = ?").param(clean).param(id).update();
    }

    /** Hidden, not deleted: the entries stay in History. */
    @Transactional
    public void hide(long id) {
        if (find(id).balancePaise() != 0) throw ApiException.bad("NOT_SETTLED", "There is still money open. Settle it first.");
        db.sql("update person set active = false where id = ?").param(id).update();
    }

    @Transactional
    public TxnView entry(long id, TxnType type, long amount, long accountId, LocalDate date, String note, String clientKey) {
        checkType(type);
        PersonView person = find(id);
        return transactions.add(new TransactionService.NewTxn(type, amount, accountId, null, null, person.name(), note, date, null, clientKey, id, null));
    }

    /** A payment that came by SMS and was between him and a friend. */
    @Transactional
    public void assign(long txnId, long id, TxnType type) {
        checkType(type);
        transactions.assignPerson(txnId, find(id).id(), find(id).name(), type);
    }

    private PersonView find(long id) {
        return all().people().stream().filter(p -> p.id() == id).findFirst().orElseThrow(() -> ApiException.notFound("person"));
    }

    private static void checkType(TxnType type) {
        switch (type) {
            case LENT, BORROWED, REPAYMENT_IN, REPAYMENT_OUT -> { }
            default -> throw ApiException.bad("INVALID", "Choose what happened.");
        }
    }
}
