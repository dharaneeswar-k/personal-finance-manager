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

    /** The layout since 2026, with Plan and Option as their own columns. His screenshot showed "Axis Gold ETF;;" before this. */
    @Test
    void readsPlanAndOption() throws IOException {
        var quotes = AmfiPrices.read(new StringReader("""
                Scheme Code;ISIN Div Payout/ ISIN Growth;ISIN Div Reinvestment;Scheme Name;Plan;Option;Net Asset Value;Date

                Sample Mutual Fund
                100001;INF000000001;-;Sample Gold ETF;;;103.2127;28-Dec-2026
                100002;INF000000002;-;Sample Growth Fund;Direct Plan;Growth;50;28-Dec-2026
                100003;INF000000003;-;Sample Growth Fund;Regular Plan;IDCW;40;28-Dec-2026
                100004;-;-;Sample Debt Fund - Direct Plan - Growth;Direct Plan;Growth;12;28-Dec-2026
                100005;-;-;Sample; Odd Name;-;N.A.;7;28-Dec-2026
                100006;-;-;Short row;8;28-Dec-2026
                """));
        assertThat(quotes).extracting(PriceSource.Quote::name).containsExactly("Sample Gold ETF", "Sample Growth Fund - Direct Plan - Growth",
                "Sample Growth Fund - Regular Plan - IDCW", "Sample Debt Fund - Direct Plan - Growth", "Sample; Odd Name", "Short row");
        assertThat(quotes.getFirst().price()).isEqualByComparingTo("103.2127");
        assertThat(AmfiPrices.read(new StringReader("100001;-;-;Sample Gold ETF;;;103.2127;28-Dec-2026\n")).getFirst().name()).as("without the first line").isEqualTo("Sample Gold ETF");
    }
}
