package app.money.testing;

import app.money.push.PushService;
import app.money.undiyal.UndiyalService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Browser tests only: set the time, run the midnight job, start clean. Exists only with the e2e profile. */
@RestController
@Profile("e2e")
@RequestMapping("/api/test")
class TestController {
    private final TestClock clock;
    private final UndiyalService undiyal;
    private final PushService push;
    private final JdbcClient db;

    TestController(TestClock clock, UndiyalService undiyal, PushService push, JdbcClient db) {
        this.clock = clock;
        this.undiyal = undiyal;
        this.push = push;
        this.db = db;
    }

    record SetClock(Instant now) {}

    @PostMapping("/clock")
    void clock(@RequestBody SetClock body) {
        clock.set(body.now());
    }

    @PostMapping("/midnight")
    void midnight() {
        undiyal.saveDays();
    }

    @PostMapping("/push")
    void push() {
        push.sendNew();
    }

    /** What three made-up gold funds cost on some days. */
    @PostMapping("/gold")
    void gold(@RequestBody Map<LocalDate, BigDecimal> days) {
        days.forEach((day, nav) -> {
            for (int fund = 1; fund <= 3; fund++) {
                db.sql("insert into gold_fund (code, nav_date, nav) values (?, ?, ?)").param("G" + fund).param(day).param(nav.multiply(BigDecimal.valueOf(fund))).update();
            }
        });
    }

    @PostMapping("/reset")
    void reset() {
        db.sql("truncate coach_answer, coach_phrase, challenge, fund_month, split_part, pay_month, pay_month_part, daily_pool, loan, loan_payment, loan_change, credit_card, investment, investment_lot, investment_sale, fixed_deposit, sip, price, fund_scheme, gold_fund, net_worth, txn, txn_split, txn_source, sms_inbox, ingest_token, category_feedback, bill, bill_payment, goal, goal_entry, planned_cost, person, notice, push_device, backup_log, backup_token, setup_skip, user_credentials, user_entities, spring_session, daily_limit, undiyal_move, undiyal_day, budget cascade").update();
        db.sql("update account set opening_balance = 0, opening_date = null, last4 = null, bank_balance = null, bank_balance_at = null").update();
        db.sql("update app_user set undiyal_start = null, month_start_day = 1, overspend_uses_undiyal = true").update();
        db.sql("delete from merchant_rule where source = 'USER'").update();
        db.sql("delete from category where sort = 100").update();
        db.sql("update category set active = true").update();
        db.sql("delete from favourite where name <> 'Tea'").update();
        db.sql("delete from account where type = 'CARD' or sort = 100").update();
    }
}
