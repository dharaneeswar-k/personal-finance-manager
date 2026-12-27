package app.money.invest;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.StringReader;
import org.junit.jupiter.api.Test;

/** Made-up rows in the layout written in docs/12-investments.md. The live file was not reachable from the build machine. */
class AmfiPricesTest {
    @Test
    void skipsEverythingThatIsNotAPrice() throws IOException {
        var quotes = AmfiPrices.read(new StringReader("""
                Scheme Code;ISIN Div Payout/ ISIN Growth;ISIN Div Reinvestment;Scheme Name;Net Asset Value;Date

                Open Ended Schemes(Other Scheme - Index Funds)

                Sample Mutual Fund
                100001;INF000000001;-;Sample Nifty Index Fund - Direct Plan - Growth;184.2563;24-Dec-2026
                100002;-;-;Sample Old Fund - Regular - IDCW;10.5;03-Jan-2011
                100003;INF000000003;INF000000004;Sample Fund Without Price;N.A.;24-Dec-2026
                100004;-;-;Sample; Odd Name - Growth;12.00;24-DEC-2026\r
                100005;-;-;Zero;0.0;24-Dec-2026
                100006;-;-;Bad date;5;yesterday
                <html>blocked</html>
                """));
        assertThat(quotes).extracting(PriceSource.Quote::code).containsExactly("100001", "100002", "100004");
        assertThat(quotes.get(0).price()).isEqualByComparingTo("184.2563");
        assertThat(quotes.get(0).date()).isEqualTo("2026-12-24");
        assertThat(quotes.get(2).name()).isEqualTo("Sample; Odd Name - Growth");
        assertThat(AmfiPrices.read(new StringReader(""))).isEmpty();
    }
}
