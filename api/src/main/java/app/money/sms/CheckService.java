package app.money.sms;

import app.money.category.Categories;
import app.money.category.Category;
import app.money.category.MerchantRules;
import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.rules.TxnStatus;
import app.money.rules.TxnType;
import app.money.transaction.Matches;
import app.money.transaction.TransactionService;
import app.money.transaction.Txn;
import app.money.transaction.TxnSources;
import app.money.transaction.TxnView;
import app.money.transaction.Txns;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Payments to check: what is waiting, and his answers. */
@Service
class CheckService {
    private final Txns txns;
    private final TxnSources sources;
    private final TransactionService transactions;
    private final Categories categories;
    private final MerchantRules rules;
    private final Matches matches;
    private final SmsInbox inbox;
    private final IndiaTime time;

    CheckService(Txns txns, TxnSources sources, TransactionService transactions, Categories categories,
                 MerchantRules rules, Matches matches, SmsInbox inbox, IndiaTime time) {
        this.txns = txns;
        this.sources = sources;
        this.transactions = transactions;
        this.categories = categories;
        this.rules = rules;
        this.matches = matches;
        this.inbox = inbox;
        this.time = time;
    }

    /** maybeSame: he typed it already. maybeTransfer: the other side of his own transfer. Either can be null. */
    record Payment(TxnView entry, TxnView maybeSame, TxnView maybeTransfer) {}
    record ToCheck(List<Payment> payments, List<SmsInbox.Unread> messages) {}

    @Transactional(readOnly = true)
    public ToCheck list() {
        List<Payment> payments = txns.findByStatusAndDeletedAtIsNullOrderByTxnAtDesc(TxnStatus.NEEDS_CHECK).stream()
                .map(t -> new Payment(transactions.view(t), matches.typedByHand(t).map(transactions::view).orElse(null),
                        matches.transfer(t).map(transactions::view).orElse(null))).toList();
        return new ToCheck(payments, inbox.unread());
    }

    /** What it was for. refund: money that came back for something he bought. */
    @Transactional
    public void answer(long id, long categoryId, boolean refund, boolean always) {
        Txn txn = find(id);
        if (txn.getType() != TxnType.INCOME && (refund || txn.getType() != TxnType.EXPENSE)) {
            throw ApiException.bad("INVALID", "Open this entry to change it.");
        }
        Category.Kind kind = refund || txn.getType() == TxnType.EXPENSE ? Category.Kind.EXPENSE : Category.Kind.INCOME;
        categories.findById(categoryId).filter(c -> c.getKind() == kind).orElseThrow(() -> ApiException.notFound("category"));
        if (txn.getMerchantRaw() != null && !refund) {
            rules.chose(id, txn.getMerchantRaw(), txn.getAmount(), txn.getCategoryId(), categoryId);
            if (always) rules.always(txn.getMerchantRaw(), txn.getMerchant(), categoryId, kind);
        }
        if (refund) txn.setType(TxnType.REFUND);
        txn.setCategoryId(categoryId);
        txn.setStatus(TxnStatus.OK);
    }

    /** The typed entry stays, with his note and category. It takes the bank's reference number, and the copy goes. */
    @Transactional
    public void sameAs(long id, long typedId) {
        inbox.lock();
        Txn copy = find(id);
        Txn typed = matches.typedByHand(copy).filter(t -> t.getId() == typedId)
                .orElseThrow(() -> ApiException.bad("CHANGED", "These two changed since you opened this. Look again."));
        String ref = copy.getRefNo();
        copy.setRefNo(null);
        copy.setDeletedAt(time.now());
        txns.flush();
        typed.setRefNo(ref);
        typed.setMerchantRaw(copy.getMerchantRaw());
        sources.findByTxnId(id).forEach(s -> s.setTxnId(typedId));
    }

    private Txn find(long id) {
        return txns.findById(id).filter(t -> !t.isDeleted() && t.getStatus() == TxnStatus.NEEDS_CHECK)
                .orElseThrow(() -> ApiException.notFound("payment"));
    }
}
