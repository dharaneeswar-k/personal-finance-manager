package app.money.loan;

import app.money.account.Account;
import app.money.account.AccountService;
import app.money.account.AccountService.AccountView;
import app.money.category.Categories;
import app.money.category.Category;
import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.loan.Loans.Change;
import app.money.loan.Loans.Edit;
import app.money.loan.Loans.Payment;
import app.money.rules.LoanPlan;
import app.money.rules.LoanPlan.Keep;
import app.money.rules.LoanPlan.Kind;
import app.money.rules.LoanPlan.Month;
import app.money.rules.TxnStatus;
import app.money.rules.TxnType;
import app.money.transaction.TransactionService;
import app.money.transaction.TransactionService.Changes;
import app.money.transaction.TransactionService.NewTxn;
import app.money.transaction.TxnSource;
import app.money.transaction.TxnView;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Everything he can do with a loan. Nothing is ever paid or booked by itself: he confirms each one.
 * An EMI is spending on the day it is paid, outside the daily limit, like a bill.
 */
@Service
class LoanService {
    private static final int LOOK_BACK = 45;

    private final Loans loans;
    private final TransactionService transactions;
    private final AccountService accounts;
    private final Categories categories;
    private final IndiaTime time;

    LoanService(Loans loans, TransactionService transactions, AccountService accounts, Categories categories, IndiaTime time) {
        this.loans = loans;
        this.transactions = transactions;
        this.accounts = accounts;
        this.categories = categories;
        this.time = time;
    }

    /** The loan money that came to one of his banks. Usually the amount less the fee. */
    record Money(long accountId, long amount) {}

    /** made: false when a payment the bank had already reported was used. */
    record Done(long id, boolean made) {}

    @Transactional
    public long add(Edit e, Money money) {
        check(e);
        long id = loans.add(e, category(), time.today());
        checkTable(id);
        if (money != null) moneyCame(id, e, money);
        return id;
    }

    /** Borrowed money is not income: he owes it. An entry his bank already reported is corrected, not added again. */
    private void moneyCame(long id, Edit e, Money money) {
        AccountView bank = account(money.accountId());
        if (bank.type() == Account.Type.CARD || bank.type() == Account.Type.INVESTMENT) throw ApiException.bad("INVALID", "Choose the bank the money came to.");
        if (e.paidBefore() > 0) throw ApiException.bad("INVALID", "This loan is already running, so its money came long ago.");
        if (money.amount() > e.amount()) throw ApiException.bad("INVALID", "More came to your bank than you borrowed. Check both amounts.");
        Long known = loans.maybeCame(money.accountId(), money.amount(), time.today().minusDays(LOOK_BACK));
        if (known != null) transactions.markAsBorrowed(known, e.name().strip());
        long entry = known != null ? known : transactions.add(new NewTxn(TxnType.BORROWED, money.amount(), money.accountId(), null, null, e.name(), null, null, null, null, null, null)).id();
        loans.money(id, entry, known == null, money.amount());
    }

    @Transactional
    public void change(long id, Edit e) {
        LoanState old = loans.lock(id);
        check(e);
        if (!old.payments().isEmpty() && e.paidBefore() != old.about().paidBefore()) throw ApiException.bad("INVALID", "You already marked EMIs as paid here. Take those back first, then change how many were paid before.");
        if (old.loan().moneyTxn() != null && e.amount() < old.loan().moneyIn()) throw ApiException.bad("INVALID", "More came to your bank than this amount.");
        loans.change(id, e);
        checkTable(id);
    }

    /** EMIs he paid stay in History. The money that came with the loan goes with it, or his balance would be too high. */
    @Transactional
    public void remove(long id) {
        LoanState l = loans.lock(id);
        Long entry = l.loan().moneyTxn();
        if (entry != null) {
            if (l.loan().moneyMade()) transactions.deleteIfThere(entry);
            else transactions.markAsIncome(entry);
        }
        loans.show(id, false);
    }

    @Transactional
    public void restore(long id) {
        loans.show(id, true);
        LoanState l = loans.one(id);
        Long entry = l.loan().moneyTxn();
        if (entry == null) return;
        if (l.loan().moneyMade()) transactions.restore(entry);
        else transactions.markAsBorrowed(entry, l.about().name());
    }

    /** number: which EMI he saw, so a double tap pays once. txnId: he already has the entry. amount: when it was not exactly the EMI. */
    @Transactional
    public Done paid(long id, int number, Long amount, Long txnId) {
        LoanState l = loans.lock(id);
        Month next = l.open().stream().findFirst().filter(m -> m.number() == number).orElseThrow(() -> ApiException.bad("CHANGED", "This was already done. Look at the list again."));
        if (txnId != null) {
            TxnView entry = settle(l, txnId);
            loans.addPayment(id, number, entry.date(), -entry.amountPaise(), txnId, false);
            return new Done(txnId, false);
        }
        long paid = amount == null ? next.pay() : amount;
        LocalDate today = time.today(), on = next.due().isBefore(today) ? next.due() : today;
        long entry = book(l, paid, l.about().accountId(), on, "EMI " + number + " of " + l.table().size());
        loans.addPayment(id, number, on, paid, entry, true);
        return new Done(entry, true);
    }

    /** An entry from his bank becomes this loan's payment. It gets the category, so it no longer waits in "Payments to check". */
    private TxnView settle(LoanState l, long txnId) {
        TxnView entry = transactions.one(txnId);
        if (entry.type() != TxnType.EXPENSE) throw ApiException.bad("INVALID", "Choose a payment, not money that came in.");
        if (entry.status() == TxnStatus.NEEDS_CHECK || entry.categoryId() == null) transactions.change(txnId, new Changes(null, null, null, l.loan().categoryId(), null, null));
        return entry;
    }

    private long book(LoanState l, long amount, long account, LocalDate day, String note) {
        return transactions.add(new NewTxn(TxnType.EXPENSE, amount, account, null, l.loan().categoryId(), l.about().name(), note, day, null, null, null, TxnSource.Source.RECURRING)).id();
    }

    /** Takes back the last EMI he marked. An entry that this made is deleted; one he had stays. */
    @Transactional
    public void undoPaid(long id) {
        LoanState l = loans.lock(id);
        Payment last = l.payments().stream().max(Comparator.comparingInt(Payment::number)).orElseThrow(() -> ApiException.bad("NOTHING", "There is nothing to undo."));
        if (l.closing().isPresent()) throw ApiException.bad("CLOSED", "This loan is closed. Open it again first.");
        if (last.madeEntry() && last.txnId() != null) transactions.deleteIfThere(last.txnId());
        loans.removePayment(last.id());
        checkTable(id);
    }

    /** He paid a part early. charge: what the bank took for it, with GST. accountId null: he does not want an entry, because he has one. */
    @Transactional
    public Done part(long id, LocalDate day, long amount, long charge, Keep keep, Long accountId) {
        LoanState l = open(id, day);
        if (amount >= l.on(time.today()).left()) throw ApiException.bad("ALL", "This pays the whole loan. Use \"Close it\" instead.");
        Long entry = accountId == null ? null : book(l, amount + charge, payer(accountId), day, "Paid early");
        long made = loans.addChange(id, LoanPlan.Change.part(day, amount, keep), charge, entry, entry != null);
        checkTable(id);
        return new Done(made, entry != null);
    }

    /** The bank changed the rate. */
    @Transactional
    public Done rate(long id, LocalDate day, BigDecimal rate, Keep keep) {
        open(id, day);
        return changed(id, LoanPlan.Change.rate(day, rate, keep));
    }

    /** He pays another EMI from the next one on. */
    @Transactional
    public Done emi(long id, long emi) {
        LoanState l = open(id, time.today());
        return changed(id, LoanPlan.Change.emi(l.changeFrom(time.today()), emi));
    }

    /** The bank's own figure for what is left on a day. It wins over the sum here. */
    @Transactional
    public Done left(long id, LocalDate day, long amount) {
        open(id, day);
        return changed(id, LoanPlan.Change.left(day, amount));
    }

    private Done changed(long id, LoanPlan.Change c) {
        long made = loans.addChange(id, c, 0, null, false);
        checkTable(id);
        return new Done(made, false);
    }

    /** He paid all that was left. amount: everything he paid that day, with interest and charge. */
    @Transactional
    public Done close(long id, long amount, long charge, Long accountId) {
        LocalDate today = time.today();
        LoanState l = open(id, today);
        Long entry = accountId == null ? null : book(l, amount, payer(accountId), today, "Loan closed");
        // On the day of the last paid EMI or later, so the table never loses an EMI he has paid.
        long made = loans.addChange(id, new LoanPlan.Change(Kind.CLOSE, l.changeFrom(today), amount, null, Keep.EMI), charge, entry, entry != null);
        return new Done(made, entry != null);
    }

    /** Takes back one change. An entry that it made is deleted. */
    @Transactional
    public void undoChange(long id, long changeId) {
        LoanState l = loans.lock(id);
        Change c = l.changes().stream().filter(x -> x.id() == changeId).findFirst().orElseThrow(() -> ApiException.notFound("change"));
        if (c.madeEntry() && c.txnId() != null) transactions.deleteIfThere(c.txnId());
        loans.removeChange(changeId);
        checkTable(id);
    }

    private LoanState open(long id, LocalDate day) {
        LoanState l = loans.lock(id);
        if (l.over()) throw ApiException.bad("OVER", "This loan is over.");
        if (day.isAfter(time.today())) throw ApiException.bad("FUTURE", "This date has not come yet. Choose today or an earlier day.");
        LocalDate start = LoanPlan.due(l.about().terms(), 0);
        if (day.isBefore(start) && day.isBefore(l.loan().addedOn())) throw ApiException.bad("TOO_OLD", "This day is before the loan began.");
        return l;
    }

    private static void check(Edit e) {
        LocalDate first = e.firstDue();
        if (first.isBefore(LocalDate.of(1990, 1, 1)) || first.isAfter(LocalDate.of(2100, 1, 1))) throw ApiException.bad("INVALID", "Check the date of the first EMI.");
        List<Month> table;
        try {
            table = LoanPlan.table(e.terms(), List.of());
        } catch (LoanPlan.NeverEnds x) {
            throw neverEnds();
        }
        if (e.paidBefore() >= table.size()) throw ApiException.bad("OVER", "Then every EMI is paid and this loan is over. Check the first date and the number of months.");
    }

    /** Reads it back as it will be shown. A change that makes no sense is refused, and nothing is saved. */
    private void checkTable(long id) {
        LoanState l;
        try {
            l = loans.one(id);
        } catch (LoanPlan.NeverEnds x) {
            throw neverEnds();
        }
        if (l.closing().isEmpty() && l.table().size() < l.paid()) throw ApiException.bad("INVALID", "You paid more EMIs than this loan would have. Check the date and the amount.");
    }

    private static ApiException neverEnds() {
        return ApiException.bad("NEVER_ENDS", "This EMI does not even cover the interest, so the loan would never end. Check the amount, the rate and the EMI.");
    }

    private AccountView account(long id) {
        return accounts.list().stream().filter(a -> a.id() == id).findFirst().orElseThrow(() -> ApiException.notFound("account"));
    }

    private long payer(long id) {
        if (account(id).type() == Account.Type.INVESTMENT) throw ApiException.bad("INVALID", "Choose the account you paid from.");
        return id;
    }

    /** Bills, which is outside the daily limit. Without it, another category that is outside, else any. */
    private long category() {
        return categories.findAll().stream().filter(c -> c.getKind() == Category.Kind.EXPENSE && c.isActive())
                .min(Comparator.comparing((Category c) -> !c.getName().equalsIgnoreCase("Bills")).thenComparing(Category::isCountsInDailyLimit).thenComparing(Category::getId))
                .orElseThrow(() -> ApiException.notFound("category")).getId();
    }
}
