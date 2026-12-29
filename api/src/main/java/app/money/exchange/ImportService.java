package app.money.exchange;

import app.money.account.Account;
import app.money.account.Accounts;
import app.money.category.Categories;
import app.money.category.Category;
import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.common.Money;
import app.money.common.Sheets;
import app.money.exchange.SheetRows.Row;
import app.money.insight.Categoriser;
import app.money.people.PeopleService;
import app.money.rules.MoneyRules;
import app.money.rules.TxnStatus;
import app.money.rules.TxnType;
import app.money.sms.SmsService;
import app.money.transaction.Matches;
import app.money.transaction.TransactionService;
import app.money.transaction.Txn;
import app.money.transaction.TxnSource;
import app.money.transaction.TxnSources;
import app.money.transaction.TxnView;
import app.money.transaction.Txns;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bank statements, his own sheet, our own export, or the "Spends 2027" note. Always shown first, saved after he agrees.
 * The file is read again on save, so nothing waits on the server and the phone cannot change amounts.
 */
@Service
class ImportService {
    /** NEW is saved. SAME is already here. MAYBE looks like one he has: he decides. PROBLEM cannot be saved. */
    enum State { NEW, SAME, MAYBE, PROBLEM }

    record LineView(int row, LocalDate date, String name, long amountPaise, String account, String category, State state, String why) {}
    record Preview(String kind, boolean needsAccount, List<LineView> lines, long newInPaise, long newOutPaise) {}
    record Saved(int saved, int toCheck, List<Long> ids) {}

    private record Part(long categoryId, long amount) {}

    private record Line(int row, LocalDate date, LocalTime time, TxnType type, long amount, Account account, Account to, Category category, String wrongCategory,
                        List<Part> parts, String shop, String note, String reference, String person, TxnStatus status, String id, String refundOf,
                        String key, State state, String why, Long sameAs) {}

    private record Have(long id, long account, TxnType type, long amount, LocalDate date, String reference, boolean deleted) {}

    private final Accounts accounts;
    private final Categories categories;
    private final Categoriser categoriser;
    private final Txns txns;
    private final TxnSources sources;
    private final Matches matches;
    private final TransactionService transactions;
    private final PeopleService people;
    private final SmsService sms;
    private final JdbcClient db;
    private final IndiaTime time;

    ImportService(Accounts accounts, Categories categories, Categoriser categoriser, Txns txns, TxnSources sources, Matches matches,
                  TransactionService transactions, PeopleService people, SmsService sms, JdbcClient db, IndiaTime time) {
        this.accounts = accounts;
        this.categories = categories;
        this.categoriser = categoriser;
        this.txns = txns;
        this.sources = sources;
        this.matches = matches;
        this.transactions = transactions;
        this.people = people;
        this.sms = sms;
        this.db = db;
        this.time = time;
    }

    @Transactional(readOnly = true)
    public Preview preview(byte[] file, Long accountId) {
        Read read = read(file);
        boolean needsAccount = !read.note() && accountId == null && read.rows().stream().anyMatch(r -> r.account() == null);
        List<Line> lines = lines(read, accountId);
        long in = 0, out = 0;
        for (Line l : lines) {
            if (l.state() != State.NEW) continue;
            if (l.type().isMoneyIn()) in += l.amount(); else out += l.amount();
        }
        return new Preview(read.note() ? "NOTE" : "SHEET", needsAccount, lines.stream().map(ImportService::view).toList(), in, out);
    }

    private static LineView view(Line l) {
        String name = l.shop() != null ? l.shop() : l.note() != null ? l.note() : l.to() != null ? "To " + l.to().inSentence()
                : l.person() != null ? l.person() : l.category() != null ? l.category().getName() : l.type() != null && l.type().isMoneyIn() ? "Money in" : "Money out";
        String category = !l.parts().isEmpty() ? "Split" : l.category() != null ? l.category().getName() : null;
        return new LineView(l.row(), l.date(), name, l.type() != null && l.type().isMoneyIn() ? l.amount() : -l.amount(),
                l.account() == null ? null : l.account().getName(), category, l.state(), l.why());
    }

    /** Saves the new rows without the ones he left out, and the "maybe" rows he ticked. Adding the same file again adds nothing. */
    @Transactional
    public Saved save(byte[] file, Long accountId, Set<Integer> leaveOut, Set<Integer> alsoTake) {
        db.sql("select pg_advisory_xact_lock(7302)").query(rs -> { });
        List<Long> ids = new ArrayList<>();
        Map<String, Long> byFileId = new HashMap<>();
        int toCheck = 0;
        for (Line l : lines(read(file), accountId)) {
            if (l.sameAs() != null && l.id() != null) byFileId.put(l.id(), l.sameAs());
            boolean take = l.state() == State.NEW && !leaveOut.contains(l.row()) || l.state() == State.MAYBE && alsoTake.contains(l.row());
            if (!take) continue;
            Txn txn = save(l, byFileId);
            ids.add(txn.getId());
            if (l.id() != null) byFileId.put(l.id(), txn.getId());
            if (txn.getStatus() == TxnStatus.NEEDS_CHECK) toCheck++;
        }
        return new Saved(ids.size(), toCheck, ids);
    }

    private Txn save(Line l, Map<String, Long> byFileId) {
        Instant at = l.date().atTime(l.time() == null ? LocalTime.NOON : l.time()).atZone(IndiaTime.ZONE).toInstant();
        if (at.isAfter(time.now())) at = time.now();
        Txn txn = new Txn(l.account().getId(), l.type(), l.amount(), at);
        txn.setMerchantRaw(l.shop());
        txn.setMerchant(l.shop());
        txn.setNote(l.note());
        txn.setRefNo(l.reference());
        txn.setStatus(l.status());
        boolean sure = true;
        switch (l.type()) {
            case EXPENSE, INCOME -> {
                if (l.category() != null) txn.setCategoryId(l.category().getId());
                else if (l.parts().isEmpty()) sure = guess(txn, l.account());
            }
            case REFUND -> {
                Long purchase = l.refundOf() == null ? null : byFileId.get(l.refundOf());
                txn.setRefundOf(purchase);
                if (l.category() != null) txn.setCategoryId(l.category().getId());
                else if (purchase != null) txn.setCategoryId(txns.findById(purchase).orElseThrow().getCategoryId());
                else sure = false;
            }
            case TRANSFER_OUT -> txn.setTransferGroup(UUID.randomUUID());
            default -> txn.setPersonId(people.idOf(l.person()));
        }
        keepBalance(l.account(), l.date(), txn, 1);
        txns.saveAndFlush(txn);
        if (!l.parts().isEmpty()) transactions.split(txn.getId(), l.parts().stream().map(p -> new TxnView.PartView(p.categoryId(), null, p.amount())).toList());
        sources.save(new TxnSource(txn.getId(), TxnSource.Source.IMPORT, l.key(), time.now()));
        if (l.type() == TxnType.TRANSFER_OUT) {
            Txn in = new Txn(l.to().getId(), TxnType.TRANSFER_IN, l.amount(), at);
            in.setTransferGroup(txn.getTransferGroup());
            in.setNote(l.note());
            in.setStatus(l.status());
            keepBalance(l.to(), l.date(), in, 1);
            txns.save(in);
        } else if (l.id() == null && l.status() == TxnStatus.OK) {
            // The other side may be in another bank's statement.
            Optional<Txn> other = matches.transfer(txn);
            if (other.isPresent() && l.reference() != null && l.reference().equals(other.get().getRefNo())) {
                boolean in = l.type().isMoneyIn();
                transactions.linkTransfer(in ? other.get().getId() : txn.getId(), in ? txn.getId() : other.get().getId());
                return txn;
            }
            // A line he typed in his own sheet with a category is already decided.
            if (!sure || l.wrongCategory() != null || other.isPresent() && l.category() == null) txn.setStatus(TxnStatus.NEEDS_CHECK);
        }
        return txn;
    }

    private boolean guess(Txn txn, Account account) {
        var guess = categoriser.guess(txn.getMerchantRaw(), txn.getType() == TxnType.INCOME ? Category.Kind.INCOME : Category.Kind.EXPENSE, txn.getAmount(), txn.getTxnAt(), account.getName());
        guess.ifPresent(g -> {
            txn.setCategoryId(g.categoryId());
            txn.setMerchant(g.merchant());
        });
        return guess.isPresent();
    }

    /** He typed the balance on a day. Older entries were already in it, so they must not change it. */
    private static void keepBalance(Account account, LocalDate day, Txn txn, int direction) {
        if (account.getOpeningDate() == null || !day.isBefore(account.getOpeningDate())) return;
        long effect = MoneyRules.balanceEffect(txn.getType(), txn.getStatus(), txn.getAmount());
        account.setOpening(account.getOpeningBalance() - direction * effect, account.getOpeningDate());
    }

    /** Takes back one import, right after it. The rows can then be imported again. */
    @Transactional
    public int undo(List<Long> ids) {
        int done = 0;
        for (Txn txn : txns.findAllById(ids)) {
            List<TxnSource> from = sources.findByTxnId(txn.getId());
            if (txn.isDeleted() || from.stream().noneMatch(s -> s.getSource() == TxnSource.Source.IMPORT)) continue;
            for (Txn t : txn.getTransferGroup() == null ? List.of(txn) : txns.findByTransferGroup(txn.getTransferGroup())) {
                boolean imported = t.getId().equals(txn.getId()) || sources.findByTxnId(t.getId()).isEmpty();
                if (!imported) continue; // the other half came by SMS: keep it
                keepBalance(accounts.findById(t.getAccountId()).orElseThrow(), t.getTxnDate(), t, -1);
                t.setRefNo(null);
                t.setDeletedAt(time.now());
            }
            if (txn.getTransferGroup() != null) {
                txns.findByTransferGroup(txn.getTransferGroup()).stream().filter(t -> !t.isDeleted()).forEach(t -> {
                    t.setTransferGroup(null);
                    t.setType(t.getType().isMoneyIn() ? TxnType.INCOME : TxnType.EXPENSE);
                    t.setStatus(TxnStatus.NEEDS_CHECK);
                });
            }
            sources.deleteAll(from);
            done++;
        }
        return done;
    }

    private record Read(boolean note, List<Row> rows, Map<Integer, Long> noteAccounts) {}

    private Read read(byte[] file) {
        if (file.length == 0) throw ApiException.bad("EMPTY", "Choose a file, or paste your note.");
        if (Sheets.isOther(file)) {
            throw ApiException.bad("UNREADABLE", "I can read CSV and .xlsx. Download the statement as one of these, without a password, or open it in Excel and save it again.");
        }
        if (Sheets.isExcel(file)) {
            return new Read(false, SheetRows.read(Sheets.excel(file)).orElseThrow(ImportService::noHeadings), Map.of());
        }
        String text = Sheets.text(file);
        Optional<List<Row>> sheet = SheetRows.read(Sheets.csv(text));
        return sheet.map(rows -> new Read(false, rows, Map.of())).orElseGet(() -> note(text));
    }

    private static ApiException noHeadings() {
        return ApiException.bad("NO_HEADINGS", "I could not find a row of headings with a date and an amount. Name the columns Date and Amount.");
    }

    /** The note holds one bank message on each line. */
    private Read note(String text) {
        List<Row> rows = new ArrayList<>();
        Map<Integer, Long> account = new HashMap<>();
        int n = 0;
        for (String line : text.lines().toList()) {
            n++;
            if (line.length() > 2000) continue;
            var seen = sms.look(line);
            if (seen.isEmpty()) continue;
            var s = seen.get().sms();
            if (s == null) {
                rows.add(new Row(n, null, null, null, false, 0, null, null, null, "Line " + n, null, null, null, null, null, null, "I cannot read this message yet. Add it by hand"));
            } else {
                account.put(n, seen.get().accountId());
                rows.add(new Row(n, s.at().toLocalDate(), s.at().toLocalTime(), null, s.moneyIn(), s.amount(), null, null, null, s.party(), null, s.refNo(), null, null, null, null, null));
            }
            if (rows.size() > Sheets.MAX_ROWS) throw ApiException.bad("TOO_LARGE", "This note is too long. Paste half of it at a time.");
        }
        if (rows.isEmpty()) throw noHeadings();
        return new Read(true, rows, account);
    }

    private List<Line> lines(Read read, Long accountId) {
        List<Account> all = accounts.findAllByOrderBySortAscIdAsc();
        Map<Long, Account> byId = all.stream().collect(Collectors.toMap(Account::getId, a -> a));
        if (accountId != null && !byId.containsKey(accountId)) throw ApiException.notFound("account");
        List<Category> kinds = categories.findAll();
        LocalDate first = read.rows().stream().map(Row::date).filter(Objects::nonNull).min(LocalDate::compareTo).orElse(time.today());
        LocalDate last = read.rows().stream().map(Row::date).filter(Objects::nonNull).max(LocalDate::compareTo).orElse(time.today());
        List<Have> have = db.sql("select id, account_id, type, amount, txn_date, ref_no, deleted_at is not null from txn where txn_date between ? and ?")
                .param(first.minusDays(1)).param(last.plusDays(1))
                .query((rs, n) -> new Have(rs.getLong(1), rs.getLong(2), TxnType.valueOf(rs.getString(3)), rs.getLong(4), rs.getObject(5, LocalDate.class), rs.getString(6), rs.getBoolean(7))).list();
        Map<String, Long> keys = new HashMap<>();
        db.sql("select external_key, txn_id from txn_source where source = 'IMPORT' and external_key is not null").query(rs -> {
            keys.put(rs.getString(1), rs.getLong(2));
        });
        Map<String, Integer> times = new HashMap<>();
        Set<String> references = new HashSet<>();
        Set<Long> used = new HashSet<>();
        List<Line> clear = read.rows().stream()
                .map(r -> line(r, read.note() ? byId.get(read.noteAccounts().get(r.number())) : r.account() == null && accountId != null ? byId.get(accountId) : named(all, r.account()), all, kinds, times, references, have))
                .map(l -> l.state() == State.PROBLEM ? l : sameAs(l, keys, have, used)).toList();
        return clear.stream().map(l -> l.state() == State.NEW ? maybe(l, have, used) : l).toList();
    }

    private Line line(Row r, Account account, List<Account> all, List<Category> kinds, Map<String, Integer> times, Set<String> references, List<Have> have) {
        String problem = r.problem();
        TxnType type = r.type() != null ? r.type() : r.moneyIn() ? TxnType.INCOME : TxnType.EXPENSE;
        // In his own sheet "Salary" or "Interest" says it is income.
        if (r.type() == null && r.category() != null && named(kinds, r.category(), Category.Kind.EXPENSE) == null
                && named(kinds, r.category(), Category.Kind.INCOME) != null) type = TxnType.INCOME;
        Category.Kind kind = type == TxnType.INCOME ? Category.Kind.INCOME : Category.Kind.EXPENSE;
        Category category = r.category() == null ? null : named(kinds, r.category(), kind);
        List<Part> parts = r.category() != null && r.category().contains("=") ? parts(r.category(), kinds, kind) : List.of();
        Account to = named(all, r.toAccount());

        if (problem == null && r.amount() > Money.MAX) problem = Money.TOO_LARGE;
        if (problem == null && r.date().isAfter(time.today())) problem = "This date has not come yet";
        if (problem == null && account == null) problem = r.account() == null ? "Choose the account" : "\"" + r.account() + "\" is not one of your accounts. Add it in Settings first";
        if (problem == null && type == TxnType.TRANSFER_OUT && (to == null || to == account)) problem = "I do not know where this transfer went";
        if (problem == null && r.person() == null && Set.of(TxnType.LENT, TxnType.BORROWED, TxnType.REPAYMENT_IN, TxnType.REPAYMENT_OUT).contains(type)) problem = "There is no name";
        if (problem == null && !parts.isEmpty() && parts.stream().mapToLong(Part::amount).sum() != r.amount()) problem = "The parts do not add up to the amount";

        String wrong = r.category() != null && category == null && parts.isEmpty() ? r.category() : null;
        TxnStatus status = "To check".equalsIgnoreCase(r.status()) ? TxnStatus.NEEDS_CHECK : "Reversed".equalsIgnoreCase(r.status()) ? TxnStatus.REVERSED : TxnStatus.OK;
        // A bank can give a payment and its charge the same number. Only the first keeps it.
        String reference = r.reference();
        final TxnType kindOf = type;
        if (reference != null && account != null) {
            boolean taken = have.stream().anyMatch(h -> h.account() == account.getId() && h.type() == kindOf && reference.equals(h.reference()) && h.amount() != r.amount());
            if (taken || !references.add(account.getId() + "|" + type + "|" + reference)) return finish(r, type, account, to, category, wrong, parts, null, status, times, problem);
        }
        return finish(r, type, account, to, category, wrong, parts, reference, status, times, problem);
    }

    private Line finish(Row r, TxnType type, Account account, Account to, Category category, String wrong, List<Part> parts, String reference, TxnStatus status,
                        Map<String, Integer> times, String problem) {
        String text = String.join("|", String.valueOf(account == null ? null : account.getId()), String.valueOf(r.date()), String.valueOf(r.time()), type.name(), Long.toString(r.amount()),
                String.valueOf(r.shop()), String.valueOf(r.note()), String.valueOf(r.reference()));
        // Two teas on one day are two rows: the second one gets #2.
        String key = hash(text) + "#" + times.merge(text, 1, Integer::sum);
        String why = problem != null ? problem : wrong != null ? "\"" + wrong + "\" is not one of your categories. You can choose one after" : null;
        return new Line(r.number(), r.date(), r.time(), type, r.amount(), account, to, category, wrong, parts, r.shop(), r.note(), reference, r.person(), status, r.id(), r.refundOf(),
                key, problem != null ? State.PROBLEM : State.NEW, why, null);
    }

    /** Certain: the same row of an earlier import, the same reference number, or the same entry of our own export. */
    private static Line sameAs(Line l, Map<String, Long> keys, List<Have> have, Set<Long> used) {
        Long same = keys.get(l.key());
        if (same == null) {
            same = have.stream().filter(h -> h.account() == l.account().getId() && h.amount() == l.amount() && !used.contains(h.id()))
                    .filter(h -> l.reference() != null && l.reference().equals(h.reference()) && h.type().isMoneyIn() == l.type().isMoneyIn()
                            || l.id() != null && l.id().equals(Long.toString(h.id())) && h.type() == l.type() && h.date().equals(l.date()))
                    .map(Have::id).findFirst().orElse(null);
        }
        if (same == null) return l;
        used.add(same);
        return with(l, State.SAME, "Already here", same);
    }

    /** Same account, amount and direction, at most a day apart. It may be the same payment, or a second tea. */
    private static Line maybe(Line l, List<Have> have, Set<Long> used) {
        Optional<Have> found = have.stream().filter(h -> !h.deleted() && !used.contains(h.id()) && h.account() == l.account().getId() && h.amount() == l.amount()
                        && h.type().isMoneyIn() == l.type().isMoneyIn() && Math.abs(h.date().toEpochDay() - l.date().toEpochDay()) <= 1
                        && (h.reference() == null || l.reference() == null))
                .min(java.util.Comparator.comparingLong(h -> Math.abs(h.date().toEpochDay() - l.date().toEpochDay())));
        if (found.isEmpty()) return l;
        used.add(found.get().id());
        return with(l, State.MAYBE, "Looks like one you already have", null);
    }

    private static Line with(Line l, State state, String why, Long sameAs) {
        return new Line(l.row(), l.date(), l.time(), l.type(), l.amount(), l.account(), l.to(), l.category(), l.wrongCategory(), l.parts(), l.shop(), l.note(), l.reference(), l.person(),
                l.status(), l.id(), l.refundOf(), l.key(), state, why, sameAs);
    }

    private static List<Part> parts(String text, List<Category> kinds, Category.Kind kind) {
        List<Part> out = new ArrayList<>();
        for (String piece : text.split(";")) {
            int at = piece.lastIndexOf('=');
            Category c = at < 0 ? null : named(kinds, piece.substring(0, at), kind);
            Long amount = at < 0 ? null : SheetRows.paise(piece.substring(at + 1));
            if (c == null || amount == null || amount <= 0) return List.of();
            out.add(new Part(c.getId(), amount));
        }
        return out;
    }

    private static Category named(List<Category> all, String name, Category.Kind kind) {
        return all.stream().filter(c -> c.getKind() == kind && c.getName().equalsIgnoreCase(name.strip())).findFirst().orElse(null);
    }

    /** "ICICI", "icici bank" and "Union" all find their account. */
    private static Account named(List<Account> all, String name) {
        if (name == null) return null;
        String wanted = plain(name);
        return all.stream().filter(a -> a.getName().equalsIgnoreCase(name.strip())).findFirst()
                .or(() -> all.stream().filter(a -> plain(a.getName()).equals(wanted)).findFirst()).orElse(null);
    }

    private static String plain(String name) {
        return name.toLowerCase(Locale.ENGLISH).replaceAll("\\b(small finance )?bank( of india)?\\b", " ").replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
    }

    private static String hash(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
