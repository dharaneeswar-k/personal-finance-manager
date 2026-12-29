package app.money.invest;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Made-up funds in the columns that AMFI writes in its history file. */
class OldPricesTest {
    private static final String FILE = """
            Scheme Code;Scheme Name;ISIN Div Payout/ISIN Growth;ISIN Div Reinvestment;Net Asset Value;Repurchase Price;Sale Price;Date

            Open Ended Schemes ( Equity Scheme - Index Funds )

            Madeup Mutual Fund
            900001;Madeup Index Fund - Direct Plan - Growth;INF000000001;;101.5000;;;28-Nov-2025
            900001;Madeup Index Fund - Direct Plan - Growth;INF000000001;;99.2500;;;27-Nov-2025
            900002;Madeup Gold; Fund;INF000000002;;20.1000;;;28-Nov-2025
            900003;Madeup Old Fund;INF000000003;;N.A.;;;28-Nov-2025
            900004;Madeup Other Fund;INF000000004;;55.0000;;;28-Nov-2025
            """;

    @Test
    void keepsTheLastPriceOfHisFundsOnly() throws IOException {
        var found = OldPrices.read(new StringReader(FILE), Set.of("900001", "900002", "900003"));
        LocalDate day = LocalDate.of(2025, 11, 28);
        assertThat(found.rows()).isEqualTo(5);
        assertThat(found.last()).containsOnly(java.util.Map.entry("900001", new OldPrices.Nav(new BigDecimal("101.5000"), day)), java.util.Map.entry("900002", new OldPrices.Nav(new BigDecimal("20.1000"), day)));
    }

    @Test
    void aPageThatIsNotTheFileHasNoRows() throws IOException {
        assertThat(OldPrices.read(new StringReader("<html>Try again later</html>"), Set.of("900001")).rows()).isZero();
    }
}
