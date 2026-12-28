package app.money.invest;

import app.money.account.AccountService;
import app.money.account.AccountService.AccountView;
import app.money.common.IndiaTime;
import app.money.common.Money;
import app.money.invest.Holdings.Fd;
import app.money.invest.Holdings.Holding;
import app.money.invest.Holdings.Type;
import app.money.notice.NoticeSource;
import app.money.rules.Lots;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Everything the Investments screens show. Reads only. */
@Service
public class InvestmentView implements NoticeSource {
    private static final int REMIND_DAYS = 7, SIP_DAYS = 2, GOLD_NEWS_DAYS = 3;
    private static final BigDecimal BIG_MOVE = BigDecimal.TWO; // percent in one market day
    private final Holdings holdings;
    private final PriceService prices;
    private final GoldView gold;
    private final InvestmentMoney money;
    private final AccountService accounts;
    private final JdbcClient db;
    private final IndiaTime time;

    InvestmentView(Holdings holdings, PriceService prices, GoldView gold, InvestmentMoney money, AccountService accounts, JdbcClient db, IndiaTime time) {
        this.holdings = holdings;
        this.prices = prices;
        this.gold = gold;
        this.money = money;
        this.accounts = accounts;
        this.db = db;
        this.time = time;
    }

    public record Group(String type, String icon, String label, long putInPaise, long valuePaise, int percent) {}
    public record Next(long id, String name, LocalDate date, long amountPaise, long inDays) {}
    public record FdView(long id, String name, long accountId, long amountPaise, BigDecimal rate, int months, LocalDate startDate, LocalDate maturityDate,
                         long valuePaise, long maturityPaise, int barPercent, Long bankMaturityPaise, boolean interestPaidOut, boolean remind, boolean matured) {}
    public record HoldingView(long id, String type, String name, String detail, long putInPaise, long valuePaise) {}
    public record Overview(long worthPaise, long putInPaise, long profitPaise, LocalDate pricesFrom, List<Group> groups, List<Next> comingUp,
                           List<FdView> fixedDeposits, List<HoldingView> holdings, long notPlacedPaise, List<PriceService.Jump> priceQuestions, List<GoldNow> gold) {}
    /** One gram of his gold. day: how it moved on the last market day, null while only one is known. */
    public record GoldNow(long id, int purity, long gramPaise, boolean follows, GoldView.Move day) {}

    public record LotView(LocalDate date, BigDecimal quantity, long costPaise) {}
    public record SaleView(LocalDate date, BigDecimal quantity, long receivedPaise, long profitPaise) {}
    public record SipView(long amountPaise, int day, long accountId, LocalDate nextDue, long inDays, BigDecimal unitsGuess) {}
    public record Detail(HoldingView holding, BigDecimal quantity, BigDecimal averagePrice, BigDecimal price, LocalDate priceDate, boolean priceTyped, boolean priceOld,
                         SipView sip, List<LotView> lots, List<SaleView> sales, GoldView.Gold gold) {}

    /** needsPaise: only when it comes within a week and the bank has too little. What it and the SIPs before it take from that bank. */
    public record SipLine(long id, String name, long amountPaise, int day, String account, long accountPaise, Long needsPaise, LocalDate nextDue, long inDays,
                          BigDecimal unitsGuess, long putInPaise, long valuePaise) {}
    public record Sips(long perMonthPaise, List<SipLine> items) {}

    @Transactional(readOnly = true)
    public Sips sips() {
        LocalDate today = time.today();
        var last = prices.latest();
        var banks = accounts.list().stream().collect(Collectors.toMap(AccountView::id, a -> a));
        Map<Long, Long> needed = new HashMap<>();
        List<SipLine> items = holdings.sips().stream().map(s -> {
            var sip = s.sip();
            var bank = banks.get(sip.accountId());
            long inDays = ChronoUnit.DAYS.between(today, sip.nextDue());
            Long needs = inDays < 0 || inDays > REMIND_DAYS ? null : needed.merge(bank.id(), sip.amount(), Long::sum);
            var price = last.get(s.code());
            HoldingView h = view(new Holding(s.id(), Type.FUND, s.name(), s.code(), null), price);
            return new SipLine(s.id(), s.name(), sip.amount(), sip.day(), bank.name(), bank.balancePaise(), needs != null && needs > bank.balancePaise() ? needs : null, sip.nextDue(), inDays, units(sip.amount(), price), h.putInPaise(), h.valuePaise());
        }).toList();
        return new Sips(items.stream().mapToLong(SipLine::amountPaise).sum(), items);
    }

    /** About how many units an amount buys at the last price. */
    private static BigDecimal units(long amount, PriceService.Price price) {
        return price == null ? null : BigDecimal.valueOf(amount).movePointLeft(2).divide(price.price(), 3, RoundingMode.HALF_UP);
    }

    @Transactional(readOnly = true)
    public Overview overview() {
        LocalDate today = time.today();
        List<FdView> fds = holdings.fds().stream().map(f -> fd(f, today)).toList();
        var last = prices.latest();
        List<Holding> owned = holdings.holdings();
        List<HoldingView> views = owned.stream().map(h -> view(h, last.get(h.code()))).toList();
        long[] in = new long[4], value = new long[4];
        fds.forEach(f -> {
            in[0] += f.amountPaise();
            value[0] += f.valuePaise();
        });
        views.forEach(h -> {
            int i = Type.valueOf(h.type()).ordinal();
            in[i] += h.putInPaise();
            value[i] += h.valuePaise();
        });
        int[] percent = Lots.percents(value);
        String[] icons = {"fixed-deposit", "stocks", "mutual-fund", "gold"}, labels = {"Fixed deposit", "Stocks", "Mutual fund", "Gold"};
        List<Group> groups = new ArrayList<>();
        long worth = 0, putIn = 0;
        for (int i = 0; i < 4; i++) {
            groups.add(new Group(Type.values()[i].name(), icons[i], labels[i], in[i], value[i], percent[i]));
            worth += value[i];
            putIn += in[i];
        }
        List<Next> next = new ArrayList<>();
        fds.forEach(f -> next.add(new Next(f.id(), f.name() + (f.matured() ? " matured" : " matures"), f.maturityDate(), f.maturityPaise(), ChronoUnit.DAYS.between(today, f.maturityDate()))));
        var sips = holdings.sips();
        sips.forEach(s -> next.add(new Next(s.id(), sips.size() == 1 ? "Monthly SIP" : "SIP, " + s.name(), s.sip().nextDue(), s.sip().amount(), ChronoUnit.DAYS.between(today, s.sip().nextDue()))));
        next.sort(Comparator.comparing(Next::date));
        LocalDate from = owned.stream().filter(h -> h.type() != Type.GOLD).map(h -> last.get(h.code())).filter(Objects::nonNull).map(PriceService.Price::date).min(LocalDate::compareTo)
                .or(() -> owned.stream().map(h -> last.get(h.code())).filter(Objects::nonNull).map(PriceService.Price::date).min(LocalDate::compareTo)).orElse(null);
        return new Overview(worth, putIn, worth - putIn, from, groups, next, fds, views, money.notPlaced(), prices.jumps(), goldNow(owned, last));
    }

    /** For net worth: what everything is worth now, and money he sent that is not placed yet. */
    @Transactional(readOnly = true)
    public long worth() {
        Overview o = overview();
        return o.worthPaise() + o.notPlacedPaise();
    }

    /** Stocks, funds and gold: the part whose price nobody knows in advance. */
    @Transactional(readOnly = true)
    public long priced() {
        return overview().holdings().stream().mapToLong(HoldingView::valuePaise).sum();
    }

    /** What his deposits earn from today up to a day. */
    @Transactional(readOnly = true)
    public long interestUntil(LocalDate day) {
        LocalDate today = time.today();
        return holdings.fds().stream().mapToLong(f -> f.interest(today, day)).sum();
    }

    /** How much everything had grown by a day, above what he put in. Something he sold counts from the day he sold it. */
    @Transactional(readOnly = true)
    public ToLongFunction<LocalDate> grownBy() {
        record Lot(long holding, String code, LocalDate bought, BigDecimal quantity, long cost) {}
        record Sale(LocalDate day, long profit) {}
        List<Fd> fds = holdings.fdsSoFar();
        var known = prices.history();
        var lots = db.sql("select i.id, i.code, l.bought_on, l.quantity, l.cost from investment_lot l join investment i on i.id = l.investment_id where i.active")
                .query((rs, n) -> new Lot(rs.getLong(1), rs.getString(2), rs.getObject(3, LocalDate.class), rs.getBigDecimal(4), rs.getLong(5))).list()
                .stream().collect(Collectors.groupingBy(Lot::holding)).values();
        List<Sale> sales = db.sql("select sold_on, profit from investment_sale").query((rs, n) -> new Sale(rs.getObject(1, LocalDate.class), rs.getLong(2))).list();
        return day -> fds.stream().mapToLong(f -> f.valueOn(day) - f.amount()).sum()
                + sales.stream().filter(s -> !s.day().isAfter(day)).mapToLong(Sale::profit).sum()
                + lots.stream().mapToLong(all -> {
                    var had = all.stream().filter(l -> !l.bought().isAfter(day)).toList();
                    var price = had.isEmpty() ? null : Lots.priceOn(day, known.get(had.getFirst().code()));
                    return price == null ? 0 : Lots.value(had.stream().map(Lot::quantity).reduce(BigDecimal.ZERO, BigDecimal::add), price) - had.stream().mapToLong(Lot::cost).sum();
                }).sum();
    }

    @Transactional(readOnly = true)
    public FdView fd(long id) {
        return fd(holdings.openFd(id), time.today());
    }

    @Transactional(readOnly = true)
    public Detail detail(long id) {
        Holding h = holdings.holding(id);
        var price = prices.latest().get(h.code());
        HoldingView view = view(h, price);
        BigDecimal quantity = Holdings.total(holdings.lots(id));
        var sip = holdings.sip(id);
        SipView sipView = sip == null ? null : new SipView(sip.amount(), sip.day(), sip.accountId(), sip.nextDue(), ChronoUnit.DAYS.between(time.today(), sip.nextDue()), units(sip.amount(), price));
        return new Detail(view, plain(quantity), average(view.putInPaise(), quantity), price == null ? null : plain(price.price()), price == null ? null : price.date(),
                price != null && "TYPED".equals(price.source()), (h.type() != Type.GOLD || price != null && !"TYPED".equals(price.source())) && price != null && prices.isOld(price.date()), sipView,
                db.sql("select bought_on, quantity, cost from investment_lot where investment_id = ? order by bought_on desc, id desc").param(id)
                        .query((rs, n) -> new LotView(rs.getObject(1, LocalDate.class), plain(rs.getBigDecimal(2)), rs.getLong(3))).list(),
                db.sql("select sold_on, quantity, received, profit from investment_sale where investment_id = ? order by sold_on desc, id desc").param(id)
                        .query((rs, n) -> new SaleView(rs.getObject(1, LocalDate.class), plain(rs.getBigDecimal(2)), rs.getLong(3), rs.getLong(4))).list(),
                h.type() == Type.GOLD ? gold.of(h, quantity) : null);
    }

    private List<GoldNow> goldNow(List<Holding> owned, Map<String, PriceService.Price> last) {
        List<GoldNow> out = new ArrayList<>();
        for (Holding h : owned) {
            var g = h.type() == Type.GOLD ? gold.of(h, Holdings.total(holdings.lots(h.id()))) : null;
            if (g == null) continue;
            var day = g.moves().stream().filter(m -> m.span() == GoldView.Span.DAY).findFirst().orElse(null);
            out.add(new GoldNow(h.id(), h.purity(), Lots.value(BigDecimal.ONE, last.get(h.code()).price()), g.follows(), day));
        }
        return out;
    }

    private FdView fd(Fd f, LocalDate today) {
        long all = ChronoUnit.DAYS.between(f.start(), f.end()), gone = Math.clamp(ChronoUnit.DAYS.between(f.start(), today), 0, all);
        return new FdView(f.id(), f.name(), f.accountId(), f.amount(), plain(f.rate()), f.months(), f.start(), f.end(), f.valueOn(today), f.maturity(),
                (int) (all == 0 ? 100 : gone * 100 / all), f.bankMaturity(), f.paidOut(), f.remind(), !today.isBefore(f.end()));
    }

    private HoldingView view(Holding h, PriceService.Price price) {
        var lots = holdings.lots(h.id());
        BigDecimal quantity = Holdings.total(lots);
        long cost = lots.stream().mapToLong(Lots.Lot::cost).sum();
        String count = plain(quantity).toPlainString();
        String detail = switch (h.type()) {
            case STOCK -> count + (quantity.compareTo(BigDecimal.ONE) == 0 ? " share" : " shares") + ", bought at " + rupees(average(cost, quantity));
            case FUND -> holdings.sip(h.id()) != null ? "Monthly SIP" : count + " units";
            case GOLD -> count + (quantity.compareTo(BigDecimal.ONE) == 0 ? " gram" : " grams") + (h.purity() == null || h.purity() == 24 ? "" : ", " + h.purity() + " carat");
            case FD -> "";
        };
        return new HoldingView(h.id(), h.type().name(), h.name(), detail, cost, price == null ? cost : Lots.value(quantity, price.price()));
    }

    private static BigDecimal average(long cost, BigDecimal quantity) {
        return quantity.signum() == 0 ? BigDecimal.ZERO : plain(BigDecimal.valueOf(cost).movePointLeft(2).divide(quantity, 2, RoundingMode.HALF_UP));
    }

    private static String rupees(BigDecimal price) {
        return Money.rupees(price.movePointRight(2).longValueExact());
    }

    private static BigDecimal plain(BigDecimal n) {
        BigDecimal s = n.stripTrailingZeros();
        return s.scale() < 0 ? s.setScale(0) : s;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Draft> drafts(LocalDate today) {
        List<Draft> out = new ArrayList<>();
        for (Fd f : holdings.fds()) {
            long days = ChronoUnit.DAYS.between(today, f.end());
            if (!f.remind() && days > 0 || days > REMIND_DAYS) continue;
            String link = "/investments/fd/" + f.id(), amount = Money.rupees(f.maturity());
            out.add(days > 0 ? new Draft("fd:" + f.id() + ":soon", f.name() + " matures in " + days + (days == 1 ? " day" : " days"), amount + " comes back.", link)
                    : new Draft("fd:" + f.id() + ":" + f.end(), f.name() + " has matured", "Did the money come back, or was it renewed?", link));
        }
        for (SipLine s : sips().items()) {
            String link = "/investments/" + s.id();
            if (s.inDays() <= 0) out.add(new Draft("sip:" + s.id() + ":" + s.nextDue(), "Did your SIP go through?", s.name() + ", " + Money.rupees(s.amountPaise()) + ".", link));
            else if (s.needsPaise() != null && s.inDays() <= SIP_DAYS) {
                out.add(new Draft("sip-low:" + s.id() + ":" + s.nextDue(), "Too little money for your SIP", s.account() + " has " + Money.rupees(s.accountPaise()) + ", and "
                        + Money.rupees(s.needsPaise()) + " is needed " + (s.inDays() == 1 ? "tomorrow." : "in " + s.inDays() + " days."), link));
            }
        }
        goldNews(today).ifPresent(out::add);
        for (var j : prices.jumps()) out.add(new Draft("price:" + j.id(), "Is this price right?", j.name() + " changed a lot in a day. It may be a split.", "/investments"));
        return out;
    }

    /** A big move on the last market day, told once. Only what happened: never what to do. */
    private Optional<Draft> goldNews(LocalDate today) {
        List<Holding> owned = holdings.holdings().stream().filter(h -> h.type() == Type.GOLD).toList();
        if (owned.isEmpty()) return Optional.empty();
        var last = prices.latest();
        var now = goldNow(owned, last).stream().filter(g -> g.day() != null && g.day().percent().abs().compareTo(BIG_MOVE) >= 0).toList();
        if (now.isEmpty()) return Optional.empty();
        GoldNow g = now.getFirst();
        LocalDate day = last.get(owned.stream().filter(h -> h.id() == g.id()).findFirst().orElseThrow().code()).date();
        if (day.isBefore(today.minusDays(GOLD_NEWS_DAYS))) return Optional.empty();
        boolean up = g.day().percent().signum() > 0;
        long worth = now.stream().mapToLong(n -> n.day().worthPaise()).sum();
        return Optional.of(new Draft("gold:" + day, "Gold went " + (up ? "up " : "down ") + plain(g.day().percent().abs()).toPlainString() + "% in a day",
                "1 gram is about " + whole(g.gramPaise()) + " now. Your gold is worth " + whole(Math.abs(worth)) + (up ? " more." : " less."), "/investments/" + g.id()));
    }

    private static String whole(long paise) {
        return Money.rupees(Math.round(paise / 100.0) * 100);
    }
}
