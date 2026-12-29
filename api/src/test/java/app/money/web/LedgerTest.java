package app.money.web;

import static org.assertj.core.api.Assertions.assertThat;

import app.money.rules.MoneyRules.Spend;
import app.money.transaction.Ledger;
import java.time.LocalDate;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class LedgerTest extends ApiTest {
    @Autowired Ledger ledger;

    /** The quick sum of the database and the money rules, entry by entry, on a mix of everything: splits, refunds, taken back, deleted, no category. */
    @Test
    void theQuickSumForEachDayIsTheSameAsTheRules() {
        db.sql("""
                insert into txn (account_id, type, amount, txn_at, txn_date, category_id, status, deleted_at)
                select 1, (array['EXPENSE','EXPENSE','EXPENSE','INCOME','TRANSFER_OUT','LENT','REFUND'])[1 + n % 7], 100 + (n * 7919) % 90000, d, d::date,
                       case when n % 11 = 0 then null else 1 + n % 9 end, case when n % 13 = 0 then 'REVERSED' when n % 17 = 0 then 'NEEDS_CHECK' else 'OK' end, case when n % 19 = 0 then now() end
                from (select n, timestamptz '2026-11-01 04:00Z' + make_interval(days => n % 60) as d from generate_series(1, 900) n) x""").update();
        db.sql("insert into txn_split (txn_id, category_id, amount) select id, c, case c when 1 then amount - amount / 3 else amount / 3 end from txn, (values (1), (4)) v(c) where type = 'EXPENSE' and id % 5 = 0").update();
        // Refunds of plain, split, deleted and taken back purchases, on another day and in another category.
        db.sql("""
                insert into txn (account_id, type, amount, txn_at, txn_date, category_id, refund_of)
                select 1, 'REFUND', 50, txn_at + interval '9 days', txn_date + 9, case when id % 2 = 0 then 4 else 2 end, id from txn where type = 'EXPENSE' and id % 6 = 0""").update();
        assertThat(db.sql("select count(*) from category where not counts_in_daily_limit and id <= 9").query(Long.class).single()).isPositive();

        for (LocalDate[] days : new LocalDate[][] {{LocalDate.of(2026, 10, 1), LocalDate.of(2027, 2, 1)}, {LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 25)}, {LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 5)}}) {
            var leftOut = db.sql("select id from category where not counts_in_daily_limit").query(Long.class).set();
            Map<LocalDate, Long> rules = Ledger.spending(ledger.movements(days[0], days[1])).stream().filter(s -> s.categoryId() == null || !leftOut.contains(s.categoryId()))
                    .collect(Collectors.groupingBy(Spend::date, Collectors.summingLong(Spend::amount)));
            assertThat(rules).isNotEmpty();
            assertThat(ledger.dailySpending(days[0], days[1])).isEqualTo(rules);
        }
    }
}
