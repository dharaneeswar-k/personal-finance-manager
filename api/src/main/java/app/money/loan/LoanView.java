package app.money.loan;

import app.money.account.Account;
import app.money.account.AccountService;
import app.money.account.AccountService.AccountView;
import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.loan.Loans.Change;
import app.money.loan.Loans.Kind;
import app.money.rules.LoanPlan;
import app.money.rules.LoanPlan.Month;
import app.money.rules.LoanPlan.Now;
import app.money.rules.NoCostEmi;
import app.money.transaction.TransactionService;
import app.money.transaction.TxnView;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The loan screens in one call each: all loans, and one loan with its table and history. */
@Service
class LoanView {
    private static final int SOON = 7;

    private final Loans loans;
    private final AccountService accounts;
    private final TransactionService transactions;
    private final IndiaTime time;

    LoanView(Loans loans, AccountService accounts, TransactionService transactions, IndiaTime time) {
        this.loans = loans;
        this.accounts = accounts;
        this.transactions = transactions;
        this.time = time;
    }

    /** The next EMI. late: how many are past their day. missingPaise: only when it is within a week and the bank has too little for it and the other EMIs before it. maybePaid: an entry that looks like it. */
    record Next(int number, LocalDate due, long inDays, long amountPaise, long interestPaise, long principalPaise, int late, Long missingPaise, TxnView maybePaid) {}

    /** next is null and overOn is set when the loan is over. total: how many EMIs it has now, so it goes down when he pays early. */
    record Item(long id, String name, Kind kind, String icon, long accountId, String account, boolean onCard, long amountPaise, BigDecimal rate, boolean floating,
                int paid, int total, long leftPaise, int barPercent, long interestLeftPaise, LocalDate endsOn, Next next, LocalDate overOn) {}

    /** freeOn: the day of the very last EMI. */
    record All(long perMonthPaise, long leftPaise, long interestLeftPaise, LocalDate freeOn, List<Item> open, List<Item> over) {}

    /** A new rate: rate. A part paid early: how much interest it saves and how many EMIs fewer. */
    record Event(long id, LoanPlan.Kind kind, LocalDate date, long amountPaise, BigDecimal rate, LoanPlan.Keep keep, long chargePaise, long savedPaise, int fewer) {}
    record PaidEmi(int number, LocalDate due, LocalDate paidOn, long amountPaise) {}

    /** What closing it today costs. chargeKnown: false when he has not told the closing charge, then it is not in the sum. savesPaise: interest he does not have to pay, less the charge. */
    record Close(long leftPaise, long interestPaise, boolean chargeKnown, long chargePaise, long gstPaise, long totalPaise, long savesPaise) {}

    /** April to March, as banks count it for tax. principal has the parts he paid early in it. */
    record TaxYear(int from, long interestPaise, long principalPaise, long leftPaise) {}

    record Detail(Item loan, LocalDate firstDue, int months, long emiPaise, int paidBefore, long feePaise, BigDecimal closeCharge, int remindDays, long interestPaidPaise, long interestPaise,
                  List<Month> table, List<TaxYear> years, List<PaidEmi> payments, List<Event> events, Close close) {}

    @Transactional(readOnly = true)
    public All all() {
        LocalDate today = time.today();
        Map<Long, AccountView> banks = banks();
        List<LoanState> states = loans.all();
        List<Item> items = states.stream().map(l -> item(l, states, banks, today)).toList();
        List<Item> open = items.stream().filter(i -> i.next() != null).sorted(Comparator.comparing((Item i) -> i.next().due()).thenComparing(Item::id)).toList();
        return new All(open.stream().mapToLong(i -> i.next().amountPaise()).sum(), open.stream().mapToLong(Item::leftPaise).sum(), open.stream().mapToLong(Item::interestLeftPaise).sum(),
                open.stream().map(Item::endsOn).max(Comparator.naturalOrder()).orElse(null), open,
                items.stream().filter(i -> i.next() == null).sorted(Comparator.comparing(Item::overOn).reversed()).toList());
    }

    @Transactional(readOnly = true)
    public Detail one(long id) {
        LocalDate today = time.today();
        List<LoanState> states = loans.all();
        LoanState l = states.stream().filter(s -> s.id() == id).findFirst().orElseThrow(() -> ApiException.notFound("loan"));
        var about = l.about();
        List<PaidEmi> payments = l.payments().stream().map(p -> new PaidEmi(p.number(), LoanPlan.due(about.terms(), p.number()), p.paidOn(), p.amount())).toList();
        return new Detail(item(l, states, banks(), today), about.firstDue(), about.months(), about.emi(), about.paidBefore(), about.fee(), about.closeCharge(), about.remindDays(),
                l.interestPaid(), LoanPlan.interest(l.table()), l.table(), years(l), payments.reversed(), events(l).reversed(), l.over() ? null : close(l, today));
    }

    private Map<Long, AccountView> banks() {
        return accounts.list().stream().collect(Collectors.toMap(AccountView::id, Function.identity()));
    }

    private Item item(LoanState l, List<LoanState> all, Map<Long, AccountView> banks, LocalDate today) {
        var about = l.about();
        AccountView bank = banks.get(about.accountId());
        boolean card = bank.type() == Account.Type.CARD;
        List<Month> open = l.open();
        long left = l.on(today).left();
        Next next = null;
        if (!open.isEmpty()) {
            Month m = open.getFirst();
            long inDays = ChronoUnit.DAYS.between(today, m.due());
            LocalDate until = m.due().isAfter(today) ? m.due() : today;
            long missing = all.stream().filter(o -> o.about().accountId() == about.accountId()).flatMap(o -> o.open().stream()).filter(o -> !o.due().isAfter(until)).mapToLong(Month::pay).sum() - bank.balancePaise();
            Long entry = loans.maybePaid(l, m);
            next = new Next(m.number(), m.due(), inDays, m.pay(), m.interest(), m.principal(), (int) open.stream().filter(o -> o.due().isBefore(today)).count(),
                    !card && inDays <= SOON && missing > 0 && entry == null ? missing : null, entry == null ? null : transactions.one(entry));
        }
        return new Item(l.id(), about.name(), about.kind(), about.kind().icon, about.accountId(), bank.name(), card, about.amount(), l.rateOn(today), about.floating(),
                l.paid(), l.table().size(), left, l.over() ? 100 : Math.clamp((about.amount() - left) * 100 / about.amount(), 0, 99), LoanPlan.interest(open),
                l.over() ? l.overOn() : open.getLast().due(), next, l.overOn());
    }

    /** What it costs to pay all of it on a day. */
    static Close close(LoanState l, LocalDate day) {
        Now now = l.on(day);
        BigDecimal percent = l.about().closeCharge();
        long charge = percent == null ? 0 : NoCostEmi.percent(now.left(), percent), gst = NoCostEmi.percent(charge, NoCostEmi.GST);
        return new Close(now.left(), now.interest(), percent != null, charge, gst, now.left() + now.interest() + charge + gst, LoanPlan.interest(l.open()) - now.interest() - charge - gst);
    }

    /** For each change, the table with it is compared to the table right before it. */
    private static List<Event> events(LoanState l) {
        List<Event> out = new ArrayList<>();
        List<LoanPlan.Change> plan = LoanState.plan(l.changes());
        for (int i = 0; i < plan.size(); i++) {
            Change c = l.changes().get(i);
            long saved = 0;
            int fewer = 0;
            if (c.what().kind() == LoanPlan.Kind.PART || c.what().kind() == LoanPlan.Kind.EMI) {
                List<Month> before = LoanPlan.table(l.about().terms(), plan.subList(0, i)), after = LoanPlan.table(l.about().terms(), plan.subList(0, i + 1));
                saved = LoanPlan.interest(before) - LoanPlan.interest(after) - c.charge();
                fewer = before.size() - after.size();
            }
            out.add(new Event(c.id(), c.what().kind(), c.what().date(), c.what().amount(), c.what().rate(), c.what().keep(), c.charge(), saved, fewer));
        }
        return out;
    }

    private static List<TaxYear> years(LoanState l) {
        Map<Integer, List<Month>> months = l.table().stream().collect(Collectors.groupingBy(m -> taxYear(m.due())));
        return months.keySet().stream().sorted().map(year -> {
            List<Month> in = months.get(year);
            long early = l.changes().stream().map(Change::what).filter(c -> c.kind() == LoanPlan.Kind.PART && taxYear(c.date()) == year).mapToLong(LoanPlan.Change::amount).sum();
            return new TaxYear(year, LoanPlan.interest(in), in.stream().mapToLong(Month::principal).sum() + early, in.getLast().left());
        }).toList();
    }

    private static int taxYear(LocalDate day) {
        return day.getMonthValue() >= 4 ? day.getYear() : day.getYear() - 1;
    }

    /** The table as rows for a sheet. */
    @Transactional(readOnly = true)
    public List<List<Object>> rows(long id) {
        LoanState l = loans.one(id);
        List<List<Object>> out = new ArrayList<>(List.of(List.of("EMI", "Date", "To pay", "Interest", "Pays back", "Left", "Rate", "Paid")));
        for (Month m : l.table()) out.add(List.of(m.number(), m.due(), rupees(m.pay()), rupees(m.interest()), rupees(m.principal()), rupees(m.left()), m.rate(), m.number() <= l.paid() ? "Yes" : "No"));
        return out;
    }

    private static BigDecimal rupees(long paise) {
        return BigDecimal.valueOf(paise, 2);
    }
}
