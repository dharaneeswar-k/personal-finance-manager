package app.money.invest;

import app.money.common.IndiaTime;
import app.money.invest.Holdings.Holding;
import app.money.rules.GoldMarket;
import app.money.rules.Lots;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** How the gold price moved, and how it was worked out. */
@Component
class GoldView {
    private static final int LINE_DAYS = 90, TYPE_AGAIN_DAYS = 90;
    private final GoldPrices gold;
    private final PriceService prices;
    private final IndiaTime time;

    GoldView(GoldPrices gold, PriceService prices, IndiaTime time) {
        this.gold = gold;
        this.prices = prices;
        this.time = time;
    }

    enum Span { DAY, WEEK, MONTH }
    /** gramPaise: what one gram gained since that day. worthPaise: the same for all he has. */
    record Move(Span span, LocalDate from, BigDecimal percent, long gramPaise, long worthPaise) {}
    record Point(LocalDate date, long amountPaise) {}
    /** follows: false when his price is from before the funds were followed, so he must type today's one once. percent and funds: since he typed it. */
    record Gold(boolean follows, BigDecimal typed, LocalDate typedOn, BigDecimal percent, int funds, LocalDate day, boolean typeAgain, List<Move> moves, List<Point> line) {}

    /** Null without a price of his, or before any gold fund is known. */
    Gold of(Holding h, BigDecimal quantity) {
        GoldMarket market = gold.market();
        var typed = prices.typed(h.code());
        if (typed == null || market.days().isEmpty()) return null;
        LocalDate day = market.days().last();
        var since = market.change(typed.date(), day);
        boolean follows = !day.isAfter(typed.date()) || since != null;
        BigDecimal now = market.price(typed.price(), typed.date(), time.today()).price();
        List<Move> moves = new ArrayList<>();
        List<Point> line = new ArrayList<>();
        if (follows) {
            add(moves, Span.DAY, market, now, quantity, market.days().lower(day));
            add(moves, Span.WEEK, market, now, quantity, market.days().floor(day.minusDays(7)));
            add(moves, Span.MONTH, market, now, quantity, market.days().floor(day.minusMonths(1)));
            for (LocalDate d : market.days().tailSet(day.minusDays(LINE_DAYS))) {
                var change = market.change(d, day);
                if (change != null) line.add(new Point(d, paise(before(now, change))));
            }
        }
        boolean moved = follows && day.isAfter(typed.date());
        return new Gold(follows, typed.price().stripTrailingZeros(), typed.date(), moved ? since.percent() : null, moved ? since.funds() : 0, day,
                follows && typed.date().isBefore(time.today().minusDays(TYPE_AGAIN_DAYS)), moves, line);
    }

    /** Older than a month and a half is not "in a month" any more: the app was asleep, or had just begun. */
    private static void add(List<Move> moves, Span span, GoldMarket market, BigDecimal now, BigDecimal quantity, LocalDate from) {
        LocalDate day = market.days().last();
        if (from == null || from.isBefore(day.minusDays(span == Span.DAY ? 10 : span == Span.WEEK ? 17 : 45))) return;
        var change = market.change(from, day);
        if (change == null) return;
        BigDecimal gained = now.subtract(before(now, change));
        moves.add(new Move(span, from, change.percent(), paise(gained), Lots.value(quantity, gained)));
    }

    private static BigDecimal before(BigDecimal now, GoldMarket.Change change) {
        return now.divide(change.times(), 6, RoundingMode.HALF_UP);
    }

    private static long paise(BigDecimal rupees) {
        return rupees.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }
}
