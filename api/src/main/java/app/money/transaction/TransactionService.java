package app.money.transaction;

import app.money.account.Account;
import app.money.account.Accounts;
import app.money.category.Categories;
import app.money.category.Category;
import app.money.category.MerchantRules;
import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.rules.TxnStatus;
import app.money.rules.TxnType;
import app.money.transaction.TxnView.PartView;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransactionService {
    private final Txns txns;
    private final TxnSplits splits;
    private final TxnSources sources;
    private final Accounts accounts;
    private final Categories categories;
    private final MerchantRules rules;
    private final IndiaTime time;

    TransactionService(Txns txns, TxnSplits splits, TxnSources sources, Accounts accounts, Categories categories, MerchantRules rules, IndiaTime time) {
        this.txns = txns;
        this.splits = splits;
        this.sources = sources;
        this.accounts = accounts;
        this.categories = categories;
        this.rules = rules;
        this.time = time;
    }

    /** toAccountId makes it a transfer. clientKey stops a repeated send from saving twice. source is MANUAL when null. */
    public record NewTxn(TxnType type, long amount, long accountId, Long toAccountId, Long categoryId,
                         String merchant, String note, LocalDate date, Long refundOf, String clientKey, Long personId, TxnSource.Source source) {}

    /** Null means "leave as it is". */
    public record Changes(Long amount, Long accountId, Long toAccountId, Long categoryId, String note, LocalDate date) {}

    @Transactional
    public TxnView add(NewTxn n) {
        if (n.clientKey() != null) {
            var before = sources.findBySourceAndExternalKey(TxnSource.Source.MANUAL, n.clientKey());
            if (before.isPresent()) return view(txns.findById(before.get().getTxnId()).orElseThrow());
        }
        account(n.accountId());
        Instant at = at(n.date());
        Txn txn = new Txn(n.accountId(), n.type(), n.amount(), at);
        txn.setMerchant(clean(n.merchant()));
        txn.setNote(clean(n.note()));
        txn.setPersonId(n.personId());
        switch (n.type()) {
            case EXPENSE -> txn.setCategoryId(category(n.categoryId(), Category.Kind.EXPENSE));
            case INCOME -> txn.setCategoryId(category(n.categoryId(), Category.Kind.INCOME));
            case REFUND -> {
                Txn purchase = n.refundOf() == null ? null : purchase(n.refundOf(), n.amount());
                txn.setRefundOf(n.refundOf());
                txn.setCategoryId(purchase != null && purchase.getCategoryId() != null
                        ? purchase.getCategoryId() : category(n.categoryId(), Category.Kind.EXPENSE));
            }
            case TRANSFER_OUT -> txn.setTransferGroup(UUID.randomUUID());
            case TRANSFER_IN -> throw ApiException.bad("INVALID", "Add a transfer from the account the money left.");
            default -> { }
        }
        txns.save(txn);
        if (n.type() == TxnType.TRANSFER_OUT) txns.save(otherHalf(txn, n.toAccountId()));
        sources.save(new TxnSource(txn.getId(), n.source() == null ? TxnSource.Source.MANUAL : n.source(), n.clientKey(), time.now()));
        return view(txn);
    }

    @Transactional
    public TxnView change(long id, Changes c) {
        Txn txn = find(id);
        boolean split = splits.existsByTxnId(id);
        if (c.amount() != null && c.amount() != txn.getAmount()) {
            if (split) throw ApiException.bad("SPLIT", "This is split into parts. Remove the split first, then change the amount.");
            if (txn.getType() == TxnType.REFUND && txn.getRefundOf() != null) checkRefund(txn.getRefundOf(), c.amount(), id);
            if (txn.getType() == TxnType.EXPENSE && txns.refundedApartFrom(id, 0) > c.amount()) {
                throw ApiException.bad("REFUNDED", "More than this was already refunded. Change the refund first.");
            }
            for (Txn t : wholeGroup(txn)) t.setAmount(c.amount());
        }
        if (c.date() != null && !c.date().equals(txn.getTxnDate())) {
            Instant at = at(c.date());
            for (Txn t : wholeGroup(txn)) t.setAt(at);
        }
        if (txn.getType().isTransfer()) {
            Txn out = half(txn, TxnType.TRANSFER_OUT), in = half(txn, TxnType.TRANSFER_IN);
            if (c.accountId() != null) out.setAccountId(account(c.accountId()).getId());
            if (c.toAccountId() != null) in.setAccountId(account(c.toAccountId()).getId());
            checkDifferent(out.getAccountId(), in.getAccountId());
        } else if (c.accountId() != null) {
            txn.setAccountId(account(c.accountId()).getId());
        }
        if (c.categoryId() != null && !split) {
            Long before = txn.getCategoryId();
            if (txn.getType() == TxnType.EXPENSE || txn.getType() == TxnType.REFUND) {
                txn.setCategoryId(category(c.categoryId(), Category.Kind.EXPENSE));
            } else if (txn.getType() == TxnType.INCOME) {
                txn.setCategoryId(category(c.categoryId(), Category.Kind.INCOME));
            }
            if (txn.getMerchantRaw() != null && !txn.getType().isTransfer() && !c.categoryId().equals(before)) {
                rules.chose(id, txn.getMerchantRaw(), txn.getAmount(), before, c.categoryId());
            }
            if (txn.getStatus() == TxnStatus.NEEDS_CHECK) txn.setStatus(TxnStatus.OK);
        }
        if (c.note() != null) for (Txn t : wholeGroup(txn)) t.setNote(clean(c.note()));
        txns.flush();
        return view(txn);
    }

    @Transactional
    public void delete(long id) {
        Instant now = time.now();
        for (Txn t : wholeGroup(find(id))) t.setDeletedAt(now);
    }

    @Transactional
    public void deleteIfThere(long id) {
        txns.findById(id).filter(t -> !t.isDeleted()).ifPresent(t -> delete(id));
    }

    /** Turns an expense or income into money between him and a friend. */
    @Transactional
    public void assignPerson(long id, long personId, String name, TxnType type) {
        Txn txn = find(id);
        if (txn.getType() != TxnType.EXPENSE && txn.getType() != TxnType.INCOME || type.isMoneyIn() != txn.getType().isMoneyIn()) {
            throw ApiException.bad("INVALID", "This entry cannot be changed to that.");
        }
        if (txns.refundedApartFrom(id, 0) > 0) throw ApiException.bad("REFUNDED", "This has a refund linked to it.");
        splits.removeAllOf(id);
        txn.setType(type);
        txn.setCategoryId(null);
        txn.setPersonId(personId);
        txn.setMerchant(name);
        txn.setStatus(TxnStatus.OK);
    }

    /** Money from a bank loan: he owes it, so it is not income. */
    @Transactional
    public void markAsBorrowed(long id, String from) {
        Txn txn = find(id);
        if (txn.getType() != TxnType.INCOME && txn.getType() != TxnType.BORROWED) throw ApiException.bad("INVALID", "Only money that came in can be a loan.");
        splits.removeAllOf(id);
        txn.setType(TxnType.BORROWED);
        txn.setCategoryId(null);
        txn.setMerchant(clean(from));
        txn.setStatus(TxnStatus.OK);
    }

    /** Takes back markAsBorrowed. He chooses again where the money came from. */
    @Transactional
    public void markAsIncome(long id) {
        txns.findById(id).filter(t -> !t.isDeleted() && t.getType() == TxnType.BORROWED && t.getPersonId() == null).ifPresent(t -> {
            t.setType(TxnType.INCOME);
            t.setStatus(TxnStatus.NEEDS_CHECK);
        });
    }

    @Transactional
    public TxnView restore(long id) {
        Txn txn = txns.findById(id).orElseThrow(() -> ApiException.notFound("entry"));
        if (txn.isDeleted() && txn.getRefundOf() != null
                && txns.findById(txn.getRefundOf()).filter(p -> !p.isDeleted()).isPresent()) {
            checkRefund(txn.getRefundOf(), txn.getAmount(), id);
        }
        for (Txn t : wholeGroup(txn)) t.setDeletedAt(null);
        return view(txn);
    }

    /** An empty list joins the parts back into one. */
    @Transactional
    public TxnView split(long id, List<PartView> parts) {
        Txn txn = find(id);
        if (txn.getType() != TxnType.EXPENSE) throw ApiException.bad("INVALID", "Only an expense can be split.");
        if (parts.isEmpty()) {
            var old = splits.findByTxnIdInOrderById(List.of(id));
            if (!old.isEmpty()) txn.setCategoryId(old.getFirst().getCategoryId());
            splits.removeAllOf(id);
            return view(txn);
        }
        if (parts.size() < 2) throw ApiException.bad("INVALID", "A split needs at least two parts.");
        if (parts.stream().anyMatch(p -> p.amountPaise() <= 0)
                || parts.stream().mapToLong(PartView::amountPaise).sum() != txn.getAmount()) {
            throw ApiException.bad("SPLIT_SUM", "The parts must add up to the full amount.");
        }
        splits.removeAllOf(id);
        for (PartView p : parts) splits.save(new TxnSplit(id, category(p.categoryId(), Category.Kind.EXPENSE), p.amountPaise()));
        txn.setCategoryId(null);
        txn.setStatus(TxnStatus.OK);
        splits.flush();
        return view(txn);
    }

    /** Two entries he already has: money out of one account and into another. */
    @Transactional
    public TxnView linkTransfer(long outId, long inId) {
        Txn out = find(outId), in = find(inId);
        if (out.getType() != TxnType.EXPENSE || in.getType() != TxnType.INCOME) {
            throw ApiException.bad("INVALID", "Choose one entry where money left and one where it arrived.");
        }
        if (out.getAmount() != in.getAmount()) throw ApiException.bad("AMOUNTS_DIFFER", "The two amounts must be the same.");
        checkDifferent(out.getAccountId(), in.getAccountId());
        UUID group = UUID.randomUUID();
        makeHalf(out, TxnType.TRANSFER_OUT, group);
        makeHalf(in, TxnType.TRANSFER_IN, group);
        return view(out);
    }

    /** One entry he has, and the account on the other side. */
    @Transactional
    public TxnView markAsTransfer(long id, long otherAccountId) {
        Txn txn = find(id);
        if (txn.getType() != TxnType.EXPENSE && txn.getType() != TxnType.INCOME) {
            throw ApiException.bad("INVALID", "Only an expense or income can become a transfer.");
        }
        boolean out = txn.getType() == TxnType.EXPENSE;
        makeHalf(txn, out ? TxnType.TRANSFER_OUT : TxnType.TRANSFER_IN, UUID.randomUUID());
        Txn other = txns.save(otherHalf(txn, otherAccountId));
        return view(out ? txn : other);
    }

    @Transactional(readOnly = true)
    public TxnView one(long id) {
        return view(find(id));
    }

    public TxnView view(Txn txn) {
        return views(List.of(txn)).getFirst();
    }

    public List<TxnView> views(List<Txn> list) {
        Map<Long, Account> account = accounts.findAll().stream().collect(Collectors.toMap(Account::getId, Function.identity()));
        Map<Long, Category> category = categories.findAll().stream().collect(Collectors.toMap(Category::getId, Function.identity()));
        Map<Long, List<PartView>> parts = splits.findByTxnIdInOrderById(list.stream().map(Txn::getId).toList()).stream()
                .collect(Collectors.groupingBy(TxnSplit::getTxnId, Collectors.mapping(
                        s -> new PartView(s.getCategoryId(), category.get(s.getCategoryId()).getName(), s.getAmount()), Collectors.toList())));
        var groups = list.stream().map(Txn::getTransferGroup).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, List<Txn>> halves = groups.isEmpty() ? Map.of() : txns.findByTransferGroupInAndDeletedAtIsNull(groups).stream()
                .collect(Collectors.groupingBy(Txn::getTransferGroup));
        return list.stream().map(t -> {
            Txn other = t.getTransferGroup() == null ? null : halves.getOrDefault(t.getTransferGroup(), List.of()).stream()
                    .filter(o -> !o.getId().equals(t.getId())).findFirst().orElse(null);
            Account from = account.get(t.getAccountId());
            Account to = other == null ? null : account.get(other.getAccountId());
            Category c = t.getCategoryId() == null ? null : category.get(t.getCategoryId());
            return new TxnView(t.getId(), t.getType(), t.getStatus(), name(t, c, to),
                    t.getType().isMoneyIn() ? t.getAmount() : -t.getAmount(), t.getTxnDate(), t.getTxnAt(),
                    t.getAccountId(), from.inSentence(), to == null ? null : to.getId(), to == null ? null : to.inSentence(),
                    t.getCategoryId(), c == null ? null : c.getName(), t.getMerchant(), t.getNote(), t.getRefundOf(),
                    parts.getOrDefault(t.getId(), List.of()));
        }).toList();
    }

    private static String name(Txn t, Category c, Account other) {
        if (t.getMerchant() != null) return t.getMerchant();
        if (t.getNote() != null) return t.getNote();
        return switch (t.getType()) {
            case TRANSFER_OUT -> other == null ? "Transfer" : "To " + other.inSentence();
            case TRANSFER_IN -> other == null ? "Transfer" : "From " + other.inSentence();
            case REFUND -> "Refund";
            case LENT -> "Lent";
            case BORROWED -> "Borrowed";
            case REPAYMENT_IN, REPAYMENT_OUT -> "Paid back";
            default -> c != null ? c.getName() : t.getType() == TxnType.INCOME ? "Money in" : "Expense";
        };
    }

    private Txn find(long id) {
        return txns.findById(id).filter(t -> !t.isDeleted()).orElseThrow(() -> ApiException.notFound("entry"));
    }

    private List<Txn> wholeGroup(Txn txn) {
        return txn.getTransferGroup() == null ? List.of(txn) : txns.findByTransferGroup(txn.getTransferGroup());
    }

    private Txn half(Txn txn, TxnType type) {
        return wholeGroup(txn).stream().filter(t -> t.getType() == type).findFirst().orElseThrow(() -> ApiException.notFound("transfer"));
    }

    private Txn otherHalf(Txn txn, Long otherAccountId) {
        if (otherAccountId == null) throw ApiException.bad("INVALID", "Choose the account on the other side.");
        checkDifferent(txn.getAccountId(), account(otherAccountId).getId());
        Txn other = new Txn(otherAccountId, txn.getType() == TxnType.TRANSFER_OUT ? TxnType.TRANSFER_IN : TxnType.TRANSFER_OUT,
                txn.getAmount(), txn.getTxnAt());
        other.setTransferGroup(txn.getTransferGroup());
        other.setNote(txn.getNote());
        return other;
    }

    private void makeHalf(Txn txn, TxnType type, UUID group) {
        if (txns.refundedApartFrom(txn.getId(), 0) > 0) {
            throw ApiException.bad("REFUNDED", "This has a refund linked to it, so it cannot be a transfer.");
        }
        splits.removeAllOf(txn.getId());
        txn.setType(type);
        txn.setCategoryId(null);
        txn.setStatus(TxnStatus.OK);
        txn.setTransferGroup(group);
    }

    private static void checkDifferent(long a, long b) {
        if (a == b) throw ApiException.bad("SAME_ACCOUNT", "Choose two different accounts.");
    }

    private Txn purchase(long id, long refund) {
        checkRefund(id, refund, 0);
        return find(id);
    }

    private void checkRefund(long purchaseId, long refund, long refundId) {
        Txn purchase = find(purchaseId);
        if (purchase.getType() != TxnType.EXPENSE) throw ApiException.bad("INVALID", "A refund can only be linked to an expense.");
        if (txns.refundedApartFrom(purchaseId, refundId) + refund > purchase.getAmount()) {
            throw ApiException.bad("TOO_MUCH", "A refund cannot be more than what you paid.");
        }
    }

    private Account account(long id) {
        return accounts.findById(id).orElseThrow(() -> ApiException.notFound("account"));
    }

    private long category(Long id, Category.Kind kind) {
        if (id == null) throw ApiException.bad("INVALID", kind == Category.Kind.EXPENSE ? "Choose a category." : "Choose where it came from.");
        return categories.findById(id).filter(c -> c.getKind() == kind).orElseThrow(() -> ApiException.notFound("category")).getId();
    }

    /** Today keeps the real time. Another day is saved at noon India time. */
    private Instant at(LocalDate date) {
        LocalDate today = time.today();
        if (date == null || date.equals(today)) return time.now();
        if (date.isAfter(today)) throw ApiException.bad("FUTURE", "This date has not come yet. Choose today or an earlier day.");
        return date.atTime(LocalTime.NOON).atZone(IndiaTime.ZONE).toInstant();
    }

    private static String clean(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
