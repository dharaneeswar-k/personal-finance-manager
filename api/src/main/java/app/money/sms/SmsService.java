package app.money.sms;

import app.money.account.Account;
import app.money.account.Accounts;
import app.money.category.Category;
import app.money.common.IndiaTime;
import app.money.insight.Categoriser;
import app.money.rules.TxnStatus;
import app.money.rules.TxnType;
import app.money.transaction.Matches;
import app.money.transaction.TransactionService;
import app.money.transaction.Txn;
import app.money.transaction.TxnSource;
import app.money.transaction.TxnSources;
import app.money.transaction.Txns;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** One bank message in, one entry out. Follows the steps in docs/06-banks-and-sms.md. Never logs the text. */
@Service
public class SmsService {
    public enum Result {
        SAVED("saved"), DUPLICATE("duplicate"), IGNORED("ignored"), TO_CHECK("to-check");

        public final String word;

        Result(String word) {
            this.word = word;
        }
    }

    private record Read(BankParser parser, ParsedSms sms) {}
    /** One line of his "Spends 2027" note. sms is null when it looks like a payment but could not be read. */
    public record NoteLine(ParsedSms sms, Long accountId) {}

    private final List<BankParser> parsers;
    private final SmsInbox inbox;
    private final Accounts accounts;
    private final Txns txns;
    private final TxnSources sources;
    private final TransactionService transactions;
    private final Categoriser categoriser;
    private final Matches matches;
    private final IndiaTime time;

    SmsService(List<BankParser> parsers, SmsInbox inbox, Accounts accounts, Txns txns, TxnSources sources,
               TransactionService transactions, Categoriser categoriser, Matches matches, IndiaTime time) {
        this.parsers = parsers;
        this.inbox = inbox;
        this.accounts = accounts;
        this.txns = txns;
        this.sources = sources;
        this.transactions = transactions;
        this.categoriser = categoriser;
        this.matches = matches;
        this.time = time;
    }

    @Transactional
    public Result receive(String raw) {
        return receive(raw, null);
    }

    /** arrived: when the bank's message came, if the sender knows. Used only for a bank that names no time. */
    @Transactional
    public Result receive(String raw, Instant arrived) {
        String text = SmsText.tidy(raw);
        if (SmsText.hasOtp(text)) return Result.IGNORED;
        inbox.lock();
        String hash = IngestTokens.hash(text);
        if (inbox.seenInLastTwoMinutes(hash)) return Result.DUPLICATE;

        List<BankParser> banks = banks(text);
        List<Read> read = read(banks, text);
        boolean notFinished = SmsText.notFinished(text);
        if (read.size() == 1 && !notFinished) {
            Read r = withTime(read.getFirst(), arrived);
            Optional<Account> account = account(r.parser().bankCode(), r.sms().accountDigits(), true);
            boolean dateMakesSense = instant(r.sms()).isBefore(time.now().plus(Duration.ofDays(1)));
            if (account.isPresent() && dateMakesSense) return save(r, account.get(), hash);
        } else if (read.isEmpty() && !SmsText.looksLikePayment(text, !banks.isEmpty())) {
            return Result.IGNORED;
        }
        BankParser bank = !read.isEmpty() ? read.getFirst().parser() : banks.isEmpty() ? null : banks.getFirst();
        inbox.unread(hash, bank == null ? "OTHER" : bank.bankCode(), bank == null ? 0 : bank.version(), text);
        return Result.TO_CHECK;
    }

    /** Reads one message without saving anything. Empty for an OTP, an advert or any other text. */
    public Optional<NoteLine> look(String raw) {
        String text = SmsText.tidy(raw);
        if (text.length() < 10 || SmsText.hasOtp(text)) return Optional.empty();
        List<BankParser> banks = banks(text);
        List<Read> read = read(banks, text);
        if (read.size() == 1 && !SmsText.notFinished(text)) {
            Read r = read.getFirst();
            Optional<Account> account = account(r.parser().bankCode(), r.sms().accountDigits(), false);
            if (account.isPresent()) return Optional.of(new NoteLine(r.sms(), account.get().getId()));
        }
        return !read.isEmpty() || SmsText.looksLikePayment(text, !banks.isEmpty()) ? Optional.of(new NoteLine(null, null)) : Optional.empty();
    }

    private List<BankParser> banks(String text) {
        return parsers.stream().filter(p -> p.isFrom(text)).toList();
    }

    private static List<Read> read(List<BankParser> banks, String text) {
        return banks.stream().flatMap(p -> p.parse(text).map(s -> new Read(p, s)).stream()).toList();
    }

    /** The arrival time counts only when it is on the day the bank named. Otherwise it stays noon. */
    private Read withTime(Read read, Instant arrived) {
        if (read.parser().hasTime()) return read;
        ParsedSms s = read.sms();
        LocalDateTime at = LocalDateTime.ofInstant(arrived == null ? time.now() : arrived, IndiaTime.ZONE);
        if (!at.toLocalDate().equals(s.at().toLocalDate())) return read;
        return new Read(read.parser(), new ParsedSms(s.moneyIn(), s.amount(), s.accountDigits(), at, s.party(), s.refNo(), s.balance()));
    }

    private Result save(Read read, Account account, String hash) {
        ParsedSms sms = read.sms();
        String bank = read.parser().bankCode();
        String key = String.join(":", bank, sms.accountDigits(), sms.moneyIn() ? "in" : "out",
                sms.refNo() == null ? hash + ":" + time.now().toEpochMilli() : sms.refNo());
        if (sources.findBySourceAndExternalKey(TxnSource.Source.SMS, key).isPresent()) return Result.DUPLICATE;

        account.bankSays(sms.balance(), instant(sms));
        Txn txn = new Txn(account.getId(), sms.moneyIn() ? TxnType.INCOME : TxnType.EXPENSE, sms.amount(), instant(sms));
        txn.setMerchantRaw(sms.party());
        txn.setMerchant(sms.party());
        txn.setRefNo(sms.refNo());

        // He already said "this was a transfer" when the other bank's message came: this is that same money.
        Optional<Txn> waiting = matches.waitingHalf(txn);
        if (waiting.isPresent()) {
            waiting.get().setRefNo(sms.refNo());
            txns.flush();
            sources.save(new TxnSource(waiting.get().getId(), TxnSource.Source.SMS, key, time.now()));
            inbox.parsed(hash, bank, read.parser().version(), waiting.get().getId());
            return Result.SAVED;
        }

        var guess = categoriser.guess(sms.party(), sms.moneyIn() ? Category.Kind.INCOME : Category.Kind.EXPENSE, sms.amount(), instant(sms), account.getName());
        guess.ifPresent(g -> {
            txn.setCategoryId(g.categoryId());
            txn.setMerchant(g.merchant());
        });
        txns.saveAndFlush(txn);
        sources.save(new TxnSource(txn.getId(), TxnSource.Source.SMS, key, time.now()));
        inbox.parsed(hash, bank, read.parser().version(), txn.getId());

        Optional<Txn> otherSide = matches.transfer(txn);
        if (otherSide.isPresent() && sms.refNo() != null && sms.refNo().equals(otherSide.get().getRefNo())) {
            Txn other = otherSide.get();
            transactions.linkTransfer(sms.moneyIn() ? other.getId() : txn.getId(), sms.moneyIn() ? txn.getId() : other.getId());
            return Result.SAVED;
        }
        if (guess.isPresent() && otherSide.isEmpty() && matches.typedByHand(txn).isEmpty()) return Result.SAVED;
        txn.setStatus(TxnStatus.NEEDS_CHECK);
        return Result.TO_CHECK;
    }

    /** The first message from a bank teaches the account's last digits. Other digits are another account: do not guess. */
    private Optional<Account> account(String bank, String digits, boolean learn) {
        List<Account> ofBank = accounts.findAllByOrderBySortAscIdAsc().stream().filter(a -> bank.equals(a.getBankCode())).toList();
        Optional<Account> known = ofBank.stream()
                .filter(a -> a.getLast4() != null && (a.getLast4().endsWith(digits) || digits.endsWith(a.getLast4()))).findFirst();
        if (known.isPresent()) return known;
        Optional<Account> fresh = ofBank.stream().filter(a -> a.getLast4() == null).findFirst();
        if (learn) fresh.ifPresent(a -> a.setLast4(digits));
        return fresh;
    }

    private static Instant instant(ParsedSms sms) {
        return sms.at().atZone(IndiaTime.ZONE).toInstant();
    }
}
