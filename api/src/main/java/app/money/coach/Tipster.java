package app.money.coach;

import static app.money.coach.Talk.about;
import static app.money.coach.Talk.rupees;

import app.money.card.CardService;
import app.money.coach.Talk.Line;
import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.loan.LoanPlanner;
import app.money.plan.GoalService;
import app.money.rules.TxnStatus;
import app.money.rules.coach.Challenge;
import app.money.rules.coach.Repeats;
import app.money.rules.coach.Tips;
import app.money.rules.coach.Tips.Answers;
import app.money.transaction.Txns;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Looks for things worth telling him, each with its sum and one button. The buttons do nothing by themselves: he decides. */
@Component
class Tipster {
    private static final int SAFE = 80, SOON = 45, CARD_SOON = 10, MONTHS = 3, LATER_DAYS = 14, USED_DAYS = 30, WRONG_DAYS = 365;
    private static final long IDLE = 10_000_00, ROUND = 100_00;
    /** Big days when many people spend more, from the list of the Government of Tamil Nadu. Deepavali moves every year, so add the next one when it is known. */
    private static final Map<LocalDate, String> BIG_DAYS = Map.of(LocalDate.of(2027, 1, 15), "Pongal", LocalDate.of(2027, 10, 28), "Deepavali", LocalDate.of(2028, 1, 15), "Pongal");

    /** OPEN goes to a page. LIMIT changes his daily limit to paise. CHALLENGE starts one with a category and paise. */
    enum Do { OPEN, LIMIT, CHALLENGE }
    record Act(Do type, String label, String to, Long paise, Long categoryId) {}
    record Tip(String key, String icon, String title, String text, List<Line> sum, Act act, boolean danger, Tips.Tip rank) {}
    enum Said { USED, LATER, WRONG }

    private final CardService cards;
    private final LoanPlanner loans;
    private final GoalService goals;
    private final Txns txns;
    private final OutsideNumbers outside;
    private final app.money.plan.BillService bills;
    private final app.money.dues.DueService dues;
    private final JdbcClient db;
    private final IndiaTime time;

    Tipster(CardService cards, LoanPlanner loans, GoalService goals, Txns txns, OutsideNumbers outside, app.money.plan.BillService bills, app.money.dues.DueService dues, JdbcClient db, IndiaTime time) {
        this.cards = cards;
        this.loans = loans;
        this.goals = goals;
        this.txns = txns;
        this.outside = outside;
        this.bills = bills;
        this.dues = dues;
        this.db = db;
        this.time = time;
    }

    private record Answer(String key, String kind, Said said, LocalDate day) {}

    /** The best ones first. What he hid stays away for some time, a danger only until the next day. */
    List<Tip> tips(Look look, int most) {
        LocalDate today = look.story().today();
        List<Answer> said = db.sql("select tip_key, kind, answer, day from coach_answer where day > ? order by day").param(today.minusYears(1))
                .query((rs, n) -> new Answer(rs.getString(1), rs.getString(2), Said.valueOf(rs.getString(3)), rs.getObject(4, LocalDate.class))).list();
        Set<String> hidden = new HashSet<>(), justNow = new HashSet<>();
        Map<String, Answers> taste = new HashMap<>();
        for (Answer a : said) {
            int days = switch (a.said()) {
                case USED -> USED_DAYS;
                case LATER -> LATER_DAYS;
                case WRONG -> WRONG_DAYS;
            };
            if (a.day().plusDays(days).isAfter(today)) hidden.add(a.key());
            if (a.day().equals(today)) justNow.add(a.key());
            taste.merge(a.kind(), new Answers(a.said() == Said.USED ? 1 : 0, a.said() == Said.USED ? 0 : a.said() == Said.WRONG ? 2 : 1), (x, y) -> new Answers(x.used() + y.used(), x.hidden() + y.hidden()));
        }
        return Tips.first(all(look).stream().filter(t -> !(t.danger() ? justNow : hidden).contains(t.key())).toList(), Tip::rank, taste, most);
    }

    @Transactional
    public void answer(String key, Said said) {
        if (key == null || !key.matches("[A-Z_]+(:.{1,120})?")) throw ApiException.bad("INVALID", "This tip is gone.");
        db.sql("insert into coach_answer (tip_key, kind, answer, day) values (?, ?, ?, ?)").param(key).param(key.split(":")[0]).param(said.name()).param(time.today()).update();
    }

    /** Takes the last answer back: Undo. */
    @Transactional
    public void takeBack(String key) {
        db.sql("delete from coach_answer where id = (select max(id) from coach_answer where tip_key = ?)").param(key).update();
    }

    List<Tip> all(Look look) {
        List<Tip> out = new ArrayList<>();
        missing(out, look);
        late(out, look);
        ahead(out, look);
        card(out, look);
        cheaper(out, look);
        repeats(out, look);
        twice(out, look);
        loan(out, look);
        badDays(out, look);
        idle(out, look);
        goals(out, look);
        bigDay(out, look);
        toCheck(out);
        return out;
    }

    private static Tip tip(String kind, Object about, String icon, String title, String text, List<Line> sum, Act act, long perMonth, int sure, boolean danger) {
        return new Tip(about == null ? kind : kind + ":" + about, icon, title, text, sum, act, danger, new Tips.Tip(kind, perMonth, sure, danger));
    }

    private static Act open(String label, String to) {
        return new Act(Do.OPEN, label, to, null, null);
    }

    static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    /** Without these two, everything else is a guess. */
    private void missing(List<Tip> out, Look look) {
        if (!bills.hasRegularIncome()) out.add(tip("SALARY", null, "income", "When does your salary come?", "With your pay day I can look ahead until the next one.", List.of(), open("Add your salary", "/plan/bills/new?salary"), 50_000_00, 100, false));
        if (look.month().havePaise() <= 0) out.add(tip("BALANCE", null, "bank", "Your balances are not real yet", "All your accounts together have " + rupees(look.month().havePaise()) + ". Set what is really there, then my sums are right.",
                List.of(Line.of("All your accounts", look.month().havePaise())), open("Set my balances", "/settings/accounts"), 50_000_00, 95, false));
    }

    private void late(List<Tip> out, Look look) {
        LocalDate today = look.story().today();
        dues.until(today.minusDays(1)).stream().limit(3).forEach(d -> out.add(tip("LATE", d.kind() + "-" + d.id() + "-" + d.date(), d.icon(), d.name() + " is late by " + Talk.days(-d.inDays()), "Pay " + rupees(d.amountPaise()) + ", or mark it paid if you did.",
                List.of(Line.of("Due on " + Talk.day(d.date(), today), d.amountPaise())), open("Open it", switch (d.kind()) {
                    case BILL -> "/plan/bills?open=" + d.id();
                    case EMI -> "/plan/loans/" + d.id();
                    case CARD -> "/plan/cards/" + d.id();
                    case SIP -> "/investments/" + d.id();
                }), d.amountPaise(), 90, true)));
    }

    /** Is there enough for everything until the salary? If not: the first payment that is not safe, and an amount a day that makes it safe. */
    private void ahead(List<Tip> out, Look look) {
        var m = look.month();
        LocalDate today = look.story().today();
        long safe = m.aDayPaise();
        Act act = safe >= 10_00 && safe != m.limitPaise() ? new Act(Do.LIMIT, "Use " + rupees(safe) + " a day", null, safe, null) : open("See the days", "/coach/ahead");
        Outlook.Sure risk = m.goes().stream().filter(g -> g.chance() != null && g.chance() < SAFE).findFirst().orElse(null);
        List<Line> sum = new ArrayList<>(List.of(Line.of("In your accounts", m.havePaise())));
        long comes = m.comes().stream().mapToLong(Outlook.Sure::amountPaise).sum(), goes = m.goes().stream().mapToLong(Outlook.Sure::amountPaise).sum();
        if (comes > 0) sum.add(Line.of("Comes until " + Talk.day(m.until(), today), comes));
        if (goes > 0) sum.add(Line.of("Bills, EMIs and more until then", -goes));
        sum.add(Line.of("Left for " + Talk.days(m.days()), m.havePaise() + comes - goes));
        if (m.havePaise() <= 0) return; // then the balance is wrong, and that comes first
        if (safe < 0) {
            out.add(tip("SHORT", "MONEY-" + m.until(), "bills", "Your bills are more than your money", "Until " + Talk.day(m.until(), today) + " some day is short, even if you spend nothing. Move a payment, or bring money in.", sum, open("See what comes", "/plan"), goes, 95, true));
        } else if (risk != null) {
            sum.add(Line.of("Every day, to be safe", rupees(safe)));
            out.add(tip("SHORT", risk.kind() + "-" + risk.id() + "-" + risk.date(), risk.icon(), risk.name() + " is not safe yet", "On " + Talk.day(risk.date(), today) + " you need " + rupees(risk.amountPaise()) + ". If you go on like now, there is enough in " + Talk.chance(risk.chance()) + " cases.",
                    sum, act, risk.amountPaise(), 100 - risk.chance() / 2, true));
        } else if (m.limitPaise() > 0 && m.limitPaise() > safe) {
            sum.add(Line.of("For every day", "%s ÷ %d = %s".formatted(about(m.havePaise() + comes - goes), m.days(), rupees(safe))));
            out.add(tip("PACE", m.until(), "undiyal", "Your daily limit is more than you have", rupees(m.limitPaise()) + " a day does not last until " + Talk.day(m.until(), today) + ". " + rupees(safe) + " a day does.", sum, act, (m.limitPaise() - safe) * 30, 90, m.from() == Outlook.From.LIMIT));
        } else if (m.limitPaise() == 0 && safe >= 10_00) {
            sum.add(Line.of("For every day", "%s ÷ %d = %s".formatted(about(m.havePaise() + comes - goes), m.days(), rupees(safe))));
            out.add(tip("LIMIT", null, "undiyal", "You have no daily limit yet", "After your bills, " + rupees(safe) + " a day is the most that lasts until " + Talk.day(m.until(), today) + ".", sum, act, safe * 3, 80, false));
        }
    }

    private void card(List<Tip> out, Look look) {
        LocalDate today = look.story().today();
        for (var c : cards.list()) {
            if (c.details() == null || c.details().bill() == null || c.details().bill().openPaise() <= 0) continue;
            var b = c.details().bill();
            if (b.inDays() < 0 || b.inDays() > CARD_SOON) continue;
            out.add(tip("CARD", c.id() + "-" + b.dueDate(), "credit-card", "Pay the full bill of " + c.name(), rupees(b.openPaise()) + " by " + Talk.day(b.dueDate(), today) + ". If you pay only a part, the bank takes interest on it.",
                    List.of(Line.of("Open on the bill", b.openPaise()), Line.of("In your accounts", look.month().havePaise())), open("Open the card", "/plan/cards/" + c.id()), b.openPaise() / 20, 95, false));
        }
    }

    private void cheaper(List<Tip> out, Look look) {
        for (var c : look.cheaper()) {
            long target = Challenge.target(look.story().weeks(p -> Long.valueOf(c.categoryId()).equals(p.category()) && !p.bill(), app.money.rules.coach.Better.WEEKS), 0);
            String shop = c.shop() == null ? "" : " Most of it is " + c.shop() + ".";
            out.add(tip("CUT", c.categoryId(), c.icon(), c.name() + ": you can keep " + about(c.weeks().perMonth()) + " a month", "If every week was like your own cheaper weeks." + shop,
                    List.of(Line.near("Your usual week", c.weeks().usual()), Line.near("Your cheaper weeks", c.weeks().better()), Line.of("In a month", c.weeks().perMonth()), Line.of("Weeks counted", Integer.toString(c.weeks().of()))),
                    target > 0 ? new Act(Do.CHALLENGE, "Try " + rupees(target) + " this week", null, target, c.categoryId()) : open("See more", "/coach/save"), c.weeks().perMonth(), 70, false));
        }
    }

    private void repeats(List<Tip> out, Look look) {
        LocalDate today = look.story().today();
        for (var r : look.repeats()) {
            Repeats.Found f = r.found();
            String every = f.every() == Repeats.Every.WEEK ? "every week" : f.every() == Repeats.Every.MONTH ? "every month" : "every year";
            if (f.before() != null && f.amount() > f.before()) {
                long more = (f.amount() - f.before()) * Learned.perMonth(f) / f.amount();
                out.add(tip("DEARER", f.shop().toLowerCase(java.util.Locale.ENGLISH) + "-" + f.amount(), look.story().icon(f.category()), f.shop() + " costs more now", "It was " + rupees(f.before()) + ", now it is " + rupees(f.amount()) + " " + every + ". Do you still use it?",
                        List.of(Line.of("Before", f.before()), Line.of("Now", f.amount()), Line.of("More in a year", more * 12)), open("See the payments", "/history?q=" + encode(f.shop())), Learned.perMonth(f), 75, false));
            } else if (!r.known() && f.every() != Repeats.Every.WEEK) {
                out.add(tip("REPEAT", f.shop().toLowerCase(java.util.Locale.ENGLISH), look.story().icon(f.category()), f.shop() + " comes " + every, rupees(f.amount()) + ", next around " + Talk.day(f.next(), today) + ". As a bill, it is counted before it comes.",
                        List.of(Line.of("Paid", Talk.times(f.times())), Line.of("Last time, " + Talk.day(f.last(), today), f.amount())),
                        open("Add it as a bill", "/plan/bills/new?name=" + encode(f.shop()) + "&amount=" + f.amount() + "&due=" + f.next() + "&repeats=" + (f.every() == Repeats.Every.MONTH ? "MONTHLY" : "YEARLY") + (f.category() == null ? "" : "&category=" + f.category())),
                        Learned.perMonth(f), 80, false));
            }
        }
    }

    private void twice(List<Tip> out, Look look) {
        LocalDate today = look.story().today();
        Repeats.twice(look.story().spent(today.minusDays(3), today)).stream().limit(2).forEach(t -> out.add(tip("TWICE", t.second().id(), "other", "Did you pay " + (t.second().shop() == null ? "this" : t.second().shop()) + " twice?",
                "The same " + rupees(t.second().amount()) + " is there two times on " + Talk.day(t.second().date(), today) + ".", List.of(Line.of("First", t.first().at().toString().substring(0, 5)), Line.of("Second", t.second().at().toString().substring(0, 5))),
                open("Open the second", "/entry/" + t.second().id()), t.second().amount(), 80, false)));
    }

    /** A bit more on his EMIs every month, only when he has that much left over. */
    private void loan(List<Tip> out, Look look) {
        Long left = Facts.saved(look.months());
        if (look.reach().emis() == 0 || left == null || left < 5 * ROUND) return;
        long extra = Math.max(5 * ROUND, Math.min(left / 4, look.reach().emis() / 4) / ROUND * ROUND);
        var order = loans.order(extra);
        if (order.loans() == 0) return;
        long saves = order.now().interestPaise() - order.rate().interestPaise();
        int sooner = order.now().months() - order.rate().months();
        if (saves < 5 * ROUND || sooner <= 0) return;
        out.add(tip("LOAN", null, "loan", rupees(extra) + " more on your loan saves " + about(saves), "Every month " + rupees(extra) + " extra, and you are free " + (sooner == 1 ? "1 month" : sooner + " months") + " earlier. Ask your bank first if it takes a charge.",
                List.of(Line.near("Left over in a month", left), Line.near("Interest as it is now", order.now().interestPaise()), Line.near("Interest with " + rupees(extra) + " more", order.rate().interestPaise())),
                open("See the order", "/plan/loans/order?extra=" + extra), saves / order.now().months(), 80, false));
    }

    private void badDays(List<Tip> out, Look look) {
        var r = look.reach();
        if (r.tenths() == null || r.tenths() >= MONTHS * 10L || look.month().havePaise() <= 0 || goals.goals().stream().anyMatch(GoalService.GoalView::emergency)) return;
        long want = Math.ceilDiv(r.needs() * MONTHS, ROUND) * ROUND;
        out.add(tip("EMERGENCY", null, "safe", "Keep some money for bad days", "Without a salary your money lasts " + Talk.tenths(r.tenths()) + " months. A fund of " + rupees(want) + " is " + MONTHS + " months.",
                List.of(Line.near("What you need in a month", r.needs()), Line.of("Your money now", r.total())), open("Start a fund", "/plan/goals/new?emergency=" + want), want / 12, 60, false));
    }

    /** Only what the money loses. Where to put it is his choice, and this app never says it. */
    private void idle(List<Tip> out, Look look) {
        var r = look.reach();
        var rise = outside.rise().orElse(null);
        if (rise == null || r.tenths() == null) return;
        long free = r.accounts() - r.cards() - r.needs() * MONTHS;
        if (free < IDLE) return;
        long lost = rise.lost(free);
        out.add(tip("IDLE", null, "bank", about(free) + " is lying in your accounts", "That is more than " + MONTHS + " months of money. If prices rise " + rise.text() + " like in " + rise.year() + ", it can buy " + about(lost) + " less after one year.",
                List.of(Line.of("In your accounts", r.accounts() - r.cards()), Line.near(MONTHS + " months of money", r.needs() * MONTHS), Line.near("Lying there", free), Line.of("Price rise in " + rise.year() + ", World Bank", rise.text())), open("See my net worth", "/worth"), lost / 12, 60, false));
    }

    private void goals(List<Tip> out, Look look) {
        LocalDate today = look.story().today();
        for (var g : goals.goals()) {
            if (g.savedPaise() >= g.targetPaise()) continue;
            var pace = Paces.of(g, today);
            if (pace.on() != null && !pace.on().isAfter(g.targetDate())) continue;
            if (pace.days() < 30 && g.targetDate().isAfter(today)) continue; // too early to say
            String text = g.targetDate().isBefore(today) ? "The day is over and " + rupees(g.targetPaise() - g.savedPaise()) + " is missing." : pace.perMonthPaise() <= 0 ? "Nothing went in for a while. It needs " + rupees(g.perMonthPaise()) + " a month."
                    : "At your speed you have it on " + Talk.day(pace.on(), today) + ". You wanted it on " + Talk.day(g.targetDate(), today) + ".";
            out.add(tip("GOAL", g.id(), "trip", g.name() + " comes later than you want", text, List.of(Line.of("Still missing", g.targetPaise() - g.savedPaise()), Line.near("You put in, in a month", pace.perMonthPaise()), Line.near("It needs, in a month", g.perMonthPaise())),
                    open("Open the goal", "/plan/goals/" + g.id()), Math.max(0, g.perMonthPaise() - pace.perMonthPaise()), 70, false));
        }
    }

    private void bigDay(List<Tip> out, Look look) {
        LocalDate today = look.story().today();
        BIG_DAYS.entrySet().stream().filter(d -> d.getKey().isAfter(today) && !d.getKey().isAfter(today.plusDays(SOON))).forEach(d -> {
            String name = d.getValue();
            if (goals.year().costs().stream().anyMatch(c -> !c.done() && c.name().toLowerCase(java.util.Locale.ENGLISH).contains(name.toLowerCase(java.util.Locale.ENGLISH)))) return;
            long in = ChronoUnit.DAYS.between(today, d.getKey());
            out.add(tip("BIG_DAY", d.getKey(), "gift", name + " is in " + Talk.days(in), "Clothes, gifts and travel cost more then. Plan an amount now, and it is counted.", List.of(Line.of(name, Talk.day(d.getKey(), today))), open("Plan it", "/plan/year"), 1_000_00, 60, false));
        });
    }

    private void toCheck(List<Tip> out) {
        long n = txns.countByStatusAndDeletedAtIsNull(TxnStatus.NEEDS_CHECK);
        if (n >= 3) out.add(tip("CHECK", null, "other", n + " payments need a look", "Without a category I cannot learn from them.", List.of(), open("Check them", "/check"), n * 50_00, 70, false));
    }
}
