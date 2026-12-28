package app.money.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class GoldMarketTest {
    private static final LocalDate D = LocalDate.of(2027, 1, 4); // a Monday

    /** Each row is a fund, each number its price on the next day. Null: no price that day. */
    private static GoldMarket market(String[]... funds) {
        List<NavigableMap<LocalDate, BigDecimal>> all = new ArrayList<>();
        for (String[] f : funds) {
            var one = new TreeMap<LocalDate, BigDecimal>();
            for (int i = 0; i < f.length; i++) if (f[i] != null) one.put(D.plusDays(i), new BigDecimal(f[i]));
            all.add(one);
        }
        return new GoldMarket(all);
    }

    private static String[] fund(String... prices) {
        return prices;
    }

    @Test
    void movesHisPriceByTheMiddleChange() {
        // Up 2%, up 2.1%, up 1.9%, and one fund that was split in ten
        var m = market(fund("100", "102"), fund("50", "51.05"), fund("80", "81.52"), fund("1000", "102"));
        var change = m.change(D, D.plusDays(1));
        assertThat(change.funds()).isEqualTo(4);
        assertThat(change.percent()).isEqualByComparingTo("1.95"); // the middle two are 1.9 and 2
        assertThat(m.price(new BigDecimal("10000"), D, D.plusDays(1))).isEqualTo(new GoldMarket.Priced(new BigDecimal("10195.00"), D.plusDays(1), true));
    }

    @Test
    void aTypedPriceStaysUntilTheNextMarketDay() {
        var m = market(fund("10", "11", "12"), fund("20", "22", "24"), fund("30", "33", "36"));
        BigDecimal typed = new BigDecimal("9000");
        assertThat(m.price(typed, D.plusDays(1), D.plusDays(1))).isEqualTo(new GoldMarket.Priced(typed, D.plusDays(1), false));
        assertThat(m.price(typed, D.plusDays(1), D.plusDays(2)).price()).isEqualByComparingTo("9818.18"); // 9000 x 12 / 11, not 12 / 10
        assertThat(m.price(typed, D.plusDays(5), D.plusDays(6)).moved()).as("typed after the last market day").isFalse();
        assertThat(m.price(typed, D, D.plusDays(30)).date()).as("no new prices for a month: the last one stays, with its date").isEqualTo(D.plusDays(2));
    }

    @Test
    void neverGuesses() {
        BigDecimal typed = new BigDecimal("6000");
        assertThat(market().days()).isEmpty();
        assertThat(market().price(typed, D, D)).isEqualTo(new GoldMarket.Priced(typed, D, false));
        var two = market(fund("10", "11"), fund("20", "22"));
        assertThat(two.change(D, D.plusDays(1))).as("two funds prove nothing").isNull();
        assertThat(two.price(typed, D, D.plusDays(1)).price()).isEqualTo(typed);
        var m = market(fund("10", "11"), fund("20", "22"), fund("30", "33"));
        assertThat(m.price(typed, D.minusYears(3), D.plusDays(1))).as("bought long before the funds were followed").isEqualTo(new GoldMarket.Priced(typed, D.minusYears(3), false));
    }

    @Test
    void aDayWithFewPricesDoesNotCount() {
        // On the second day the file came too early: one of four funds had a new price
        var m = market(fund("10", "10.5", "11"), fund("20", null, "22"), fund("30", null, "33"), fund("40", null, "44"));
        assertThat(m.days()).containsExactly(D, D.plusDays(2));
        assertThat(m.change(D, D.plusDays(2)).percent()).isEqualByComparingTo("10");
        assertThat(m.price(new BigDecimal("100"), D, D.plusDays(1)).moved()).isFalse();
    }
}
