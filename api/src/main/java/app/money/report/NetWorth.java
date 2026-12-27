package app.money.report;

import app.money.account.Account;
import app.money.account.AccountService;
import app.money.auth.AppUsers;
import app.money.common.IndiaTime;
import app.money.invest.InvestmentView;
import app.money.people.PeopleService;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What he owns minus what he owes. Card debt is a negative balance, so it is already taken away. */
@Service
public class NetWorth {
    public record Point(LocalDate date, long amountPaise) {}
    public record View(long totalPaise, long accountsPaise, long investmentsPaise, long owedToMePaise, long iOwePaise, List<Point> line) {}

    private final AccountService accounts;
    private final InvestmentView investments;
    private final PeopleService people;
    private final AppUsers users;
    private final JdbcClient db;
    private final IndiaTime time;

    NetWorth(AccountService accounts, InvestmentView investments, PeopleService people, AppUsers users, JdbcClient db, IndiaTime time) {
        this.accounts = accounts;
        this.investments = investments;
        this.people = people;
        this.users = users;
        this.db = db;
        this.time = time;
    }

    /** The line has one point a month: the last day the app counted in it, and today. */
    @Transactional(readOnly = true)
    public View view() {
        long inAccounts = accounts.list().stream().filter(a -> a.active() && a.type() != Account.Type.INVESTMENT).mapToLong(a -> a.balancePaise()).sum();
        long invested = investments.worth();
        var friends = people.all();
        long total = inAccounts + invested + friends.owedToMePaise() - friends.iOwePaise();
        LocalDate today = time.today();
        List<Point> line = new java.util.ArrayList<>(db.sql("""
                        select distinct on (date_trunc('month', day)) day, amount from net_worth
                        where day < :today and day >= :from order by date_trunc('month', day), day desc""")
                .param("today", today).param("from", today.minusMonths(12).withDayOfMonth(1))
                .query((rs, n) -> new Point(rs.getObject(1, LocalDate.class), rs.getLong(2))).list());
        line.removeIf(p -> p.date().getYear() == today.getYear() && p.date().getMonth() == today.getMonth());
        line.add(new Point(today, total));
        return new View(total, inAccounts, invested, friends.owedToMePaise(), friends.iOwePaise(), line);
    }

    @Scheduled(cron = "0 55 23 * * *", zone = "Asia/Kolkata")
    @Transactional
    public void saveToday() {
        if (users.count() == 0) return;
        db.sql("insert into net_worth (day, amount) values (?, ?) on conflict (day) do update set amount = excluded.amount")
                .param(time.today()).param(view().totalPaise()).update();
    }
}
