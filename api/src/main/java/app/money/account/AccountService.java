package app.money.account;

import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.transaction.Ledger;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {
    private final Accounts accounts;
    private final Ledger ledger;
    private final IndiaTime time;

    AccountService(Accounts accounts, Ledger ledger, IndiaTime time) {
        this.accounts = accounts;
        this.ledger = ledger;
        this.time = time;
    }

    /** bankOffPaise: how much more the bank said he had than the app counted at that moment. Null when no message showed a balance. */
    public record AccountView(long id, String name, Account.Type type, long openingBalancePaise, long balancePaise, boolean active,
                              boolean bankSms, String lastDigits, Long bankOffPaise) {}

    /** Balance = opening balance plus all movements. A card's balance is negative when he owes money. */
    @Transactional(readOnly = true)
    public List<AccountView> list() {
        Map<Long, Long> moved = ledger.movedByAccount();
        return accounts.findAllByOrderBySortAscIdAsc().stream()
                .map(a -> new AccountView(a.getId(), a.getName(), a.getType(), a.getOpeningBalance(),
                        a.getOpeningBalance() + moved.getOrDefault(a.getId(), 0L), a.isActive(),
                        a.getBankCode() != null, a.getLast4(), bankOff(a)))
                .toList();
    }

    private Long bankOff(Account a) {
        if (a.getBankBalance() == null) return null;
        return a.getBankBalance() - a.getOpeningBalance() - ledger.movedUntil(a.getId(), a.getBankBalanceAt());
    }

    @Transactional
    public long add(String name, Account.Type type, long opening) {
        Account account = new Account(name.strip(), type, 100);
        account.setOpening(opening, time.today());
        return accounts.save(account).getId();
    }

    @Transactional
    public void change(long id, String name, Long opening, Boolean active, String lastDigits) {
        Account account = accounts.findById(id).orElseThrow(() -> ApiException.notFound("account"));
        if (name != null && !name.isBlank()) account.setName(name.strip());
        if (opening != null) account.setOpening(opening, time.today());
        if (active != null) account.setActive(active);
        if (lastDigits != null) account.setLast4(lastDigits.isBlank() ? null : lastDigits);
    }
}
