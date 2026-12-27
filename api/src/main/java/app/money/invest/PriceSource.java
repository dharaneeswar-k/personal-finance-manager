package app.money.invest;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Where prices come from. One interface, so a source can be replaced or switched off. */
interface PriceSource {
    record Quote(String code, String name, BigDecimal price, LocalDate date) {}

    /** The whole file every time: which holdings he has is never sent to anyone. */
    List<Quote> fetch() throws IOException;
}
