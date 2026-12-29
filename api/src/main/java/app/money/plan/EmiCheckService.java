package app.money.plan;

import app.money.account.Account;
import app.money.account.AccountService;
import app.money.common.IndiaTime;
import app.money.invest.Holdings;
import app.money.loan.LoanBook;
import app.money.undiyal.UndiyalService;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** "Can I take this EMI?" from docs/04-money-rules.md: his real month, with the new EMI in it. A calculation with its parts, not advice. */
@Service
class EmiCheckService {
    /** Tight from here on: all EMIs together, or less than this left at the end of the month. In percent of his income. */
    static final int MOST_EMIS = 40, LEAST_LEFT = 10, MOST_SAVING = 120;
    private static final int YEAR = 365;

    enum Answer { FITS, TIGHT, TOO_MUCH, UNKNOWN }

    /**
     * All for one month. savingPaise: his goals and the big costs of the year. weeks: how many weeks of entries spendingPaise comes from, null for his daily limit.
     * mostPaise: the biggest new EMI that is not tight. havePaise: in his banks, wallets and cash.
     * saveMonths: how long until he has the amount without a loan, if he keeps all that is left each month. Null: nothing is left, or it takes more than ten years.
     */
    record View(Answer answer, boolean needsSalary, boolean needsLimit, long incomePaise, long billsPaise, long emisPaise, long sipsPaise, long savingPaise, long spendingPaise, Integer weeks,
                long newEmiPaise, long leftPaise, int emiPercent, long mostPaise, long havePaise, Integer saveMonths) {}

    private final BillService bills;
    private final LoanBook loans;
    private final Holdings holdings;
    private final GoalService goals;
    private final UndiyalService undiyal;
    private final UsualSpending spending;
    private final AccountService accounts;
    private final IndiaTime time;

    EmiCheckService(BillService bills, LoanBook loans, Holdings holdings, GoalService goals, UndiyalService undiyal, UsualSpending spending, AccountService accounts, IndiaTime time) {
        this.bills = bills;
        this.loans = loans;
        this.holdings = holdings;
        this.goals = goals;
        this.undiyal = undiyal;
        this.spending = spending;
        this.accounts = accounts;
        this.time = time;
    }

    @Transactional(readOnly = true)
    public View check(long newEmi, long amount) {
        LocalDate today = time.today();
        long income = bills.perMonth(true), toPay = bills.perMonth(false), emis = loans.perMonth(), sips = holdings.sips().stream().mapToLong(s -> s.sip().amount()).sum();
        long saving = goals.goals().stream().mapToLong(GoalService.GoalView::perMonthPaise).sum() + goals.year().perMonthPaise();
        var usual = spending.of(today, undiyal.view().today().limitPaise());
        long spent = usual == null ? 0 : usual.spending().in(YEAR) / 12;
        long left = income - toPay - emis - sips - saving - spent - newEmi;
        long have = accounts.list().stream().filter(a -> a.active() && a.type() != Account.Type.CARD && a.type() != Account.Type.INVESTMENT).mapToLong(AccountService.AccountView::balancePaise).sum();
        boolean known = income > 0 && usual != null;
        int percent = income == 0 ? 0 : (int) Math.min(999, Math.ceilDiv((emis + newEmi) * 100, income));
        // Whole rupees, down: one rupee more would be tight.
        long most = Math.max(0, Math.min(income * MOST_EMIS / 100 - emis, left + newEmi - income * LEAST_LEFT / 100)) / 100 * 100;
        Answer answer = !known ? Answer.UNKNOWN : left < 0 ? Answer.TOO_MUCH : newEmi > most ? Answer.TIGHT : Answer.FITS;
        return new View(answer, income == 0, usual == null, income, toPay, emis, sips, saving, spent, usual == null ? null : usual.weeks(), newEmi, left, percent, known ? most : 0, have, known && amount > 0 ? monthsToSave(amount, left + newEmi) : null);
    }

    private static Integer monthsToSave(long amount, long aMonth) {
        if (aMonth <= 0) return null;
        long months = Math.ceilDiv(amount, aMonth);
        return months > MOST_SAVING ? null : (int) months;
    }
}
