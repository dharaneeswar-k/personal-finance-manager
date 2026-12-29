package app.money.loan;

import app.money.common.Money;
import app.money.loan.LoanView.Item;
import app.money.loan.LoanView.Next;
import app.money.notice.NoticeSource;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Reminds him before an EMI leaves his bank, and warns when the bank has too little for it: a missed EMI costs a fee. */
@Component
class LoanNotices implements NoticeSource {
    private final Loans loans;
    private final LoanView view;

    LoanNotices(Loans loans, LoanView view) {
        this.loans = loans;
        this.view = view;
    }

    @Override
    public List<Draft> drafts(LocalDate today) {
        List<LoanState> states = loans.all();
        if (states.isEmpty()) return List.of();
        List<Draft> out = new ArrayList<>();
        for (Item i : view.all().open()) {
            int remind = states.stream().filter(l -> l.id() == i.id()).findFirst().orElseThrow().about().remindDays();
            Next n = i.next();
            if (n.inDays() > remind) continue;
            String when = n.inDays() < 0 ? "late" : n.inDays() == 0 ? "today" : "soon", key = "loan:%d:%d:".formatted(i.id(), n.number()), link = "/plan/loans/" + i.id();
            String title = n.inDays() < 0 ? "Did the EMI of " + i.name() + " go through?" : i.name() + ", EMI " + (n.inDays() == 0 ? "today" : n.inDays() == 1 ? "tomorrow" : "in " + n.inDays() + " days");
            out.add(new Draft(key + when, title, Money.rupees(n.amountPaise()) + (n.inDays() < 0 ? ". Tap to confirm it." : n.number() == i.total() ? " from " + i.account() + ". It is the last one." : " from " + i.account() + "."), link));
            if (n.missingPaise() != null) out.add(new Draft(key + "low", i.account() + " has too little for your EMI", Money.rupees(n.missingPaise()) + " is missing for " + i.name() + ". Banks take a fee when an EMI fails.", link));
        }
        return out;
    }
}
