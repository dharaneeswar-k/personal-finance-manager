package app.money.coach;

import static app.money.coach.Talk.about;
import static app.money.coach.Talk.rupees;

import app.money.account.Account;
import app.money.account.AccountService;
import app.money.card.CardService;
import app.money.coach.Talk.Go;
import app.money.coach.Talk.Line;
import app.money.common.ApiException;
import app.money.common.DataReplaced;
import app.money.common.IndiaTime;
import app.money.dues.DueService;
import app.money.invest.InvestmentView;
import app.money.loan.LoanPlanner;
import app.money.people.PeopleService;
import app.money.plan.BillService;
import app.money.plan.GoalService;
import app.money.report.NetWorth;
import app.money.rules.coach.Paid;
import app.money.rules.coach.Question;
import app.money.rules.coach.Question.Days;
import app.money.rules.coach.Question.Kind;
import app.money.rules.coach.Question.Read;
import app.money.rules.coach.Question.Thing;
import app.money.rules.coach.Replay;
import app.money.rules.coach.Replay.Flow;
import app.money.rules.coach.Topics;
import app.money.rules.coach.Words;
import app.money.undiyal.UndiyalService;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Answers his questions from his own entries. It works inside this app: no question and no number goes to anyone. */
@Component
class Asker {
    private static final int LONGEST = 200, SHOWN = 5, CHOICES = 3, EMI_MOST = 40;

    record Choice(String topic, String question) {}
    /** topic is null when it did not understand; then others holds what he may mean. */
    record Answer(String topic, String title, String text, List<Line> sum, List<Go> links, List<Choice> others) {}
    private record Asked(Look look, Read q) {
        LocalDate today() {
            return look.story().today();
        }
    }

    private final Looker looker;
    private final Facts facts;
    private final Health health;
    private final Learned learned;
    private final Reasons reasons;
    private final Weeks weeks;
    private final Challenges challenges;
    private final OutsideNumbers outside;
    private final AccountService accounts;
    private final CardService cards;
    private final DueService dues;
    private final InvestmentView investments;
    private final LoanPlanner loans;
    private final PeopleService people;
    private final BillService bills;
    private final GoalService goals;
    private final NetWorth worth;
    private final UndiyalService undiyal;
    private final JdbcClient db;
    private final IndiaTime time;
    private final Map<String, List<String>> examples;
    private volatile Words words;

    Asker(Looker looker, Facts facts, Health health, Learned learned, Reasons reasons, Weeks weeks, Challenges challenges, OutsideNumbers outside, AccountService accounts, CardService cards, DueService dues,
          InvestmentView investments, LoanPlanner loans, PeopleService people, BillService bills, GoalService goals, NetWorth worth, UndiyalService undiyal, JdbcClient db, IndiaTime time) {
        this.looker = looker;
        this.facts = facts;
        this.health = health;
        this.learned = learned;
        this.reasons = reasons;
        this.weeks = weeks;
        this.challenges = challenges;
        this.outside = outside;
        this.accounts = accounts;
        this.cards = cards;
        this.dues = dues;
        this.investments = investments;
        this.loans = loans;
        this.people = people;
        this.bills = bills;
        this.goals = goals;
        this.worth = worth;
        this.undiyal = undiyal;
        this.db = db;
        this.time = time;
        try (InputStream in = Asker.class.getClassLoader().getResourceAsStream("coach/questions.txt")) {
            examples = Topics.read(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The examples, and every way of asking that he taught it. */
    private Words words() {
        Words now = words;
        if (now != null) return now;
        Map<String, List<String>> all = new java.util.LinkedHashMap<>();
        examples.forEach((topic, list) -> all.put(topic, new ArrayList<>(list)));
        db.sql("select phrase, topic from coach_phrase").query((rs, n) -> Map.entry(rs.getString(1), rs.getString(2))).list().forEach(p -> all.computeIfAbsent(p.getValue(), k -> new ArrayList<>()).add(p.getKey()));
        return words = new Words(all);
    }

    @EventListener(DataReplaced.class)
    void forget() {
        words = null;
    }

    Answer ask(String text) {
        Read q = read(text);
        var near = words().match(q.rest());
        if (near.getFirst().like() >= Topics.SURE) return answer(Topic.valueOf(near.getFirst().topic()), q);
        // Only a shop or a category, such as "swiggy": what he spent there.
        if (q.thing() != null && q.rest().equals("thing")) return answer(Topic.SPENT, q);
        List<Choice> others = near.stream().limit(CHOICES).map(m -> new Choice(m.topic(), Topic.valueOf(m.topic()).question)).toList();
        return new Answer(null, "I am not sure what you mean", "Tap what is near. Then I know it the next time.", List.of(), List.of(), others);
    }

    /** He tapped what he meant. The question without its numbers and names is kept, so the same words work next time. */
    @Transactional
    public Answer picked(String text, String topic) {
        Topic t = topic(topic);
        Read q = read(text);
        if (!q.rest().isBlank()) {
            db.sql("insert into coach_phrase (phrase, topic, day) values (?, ?, ?) on conflict (phrase) do update set topic = excluded.topic, day = excluded.day").param(q.rest()).param(t.name()).param(time.today()).update();
            words = null;
        }
        return answer(t, q);
    }

    private static Topic topic(String name) {
        try {
            return Topic.valueOf(name);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw ApiException.bad("INVALID", "Choose one of the questions.");
        }
    }

    private Read read(String text) {
        if (text == null || text.isBlank()) throw ApiException.bad("INVALID", "Type a question first.");
        if (text.length() > LONGEST) throw ApiException.bad("INVALID", "Make the question shorter.");
        LocalDate today = time.today();
        List<Thing> things = new ArrayList<>(db.sql("select id, name from category where active and kind = 'EXPENSE'").query((rs, n) -> new Thing(Kind.CATEGORY, rs.getLong(1), rs.getString(2))).list());
        Set<String> names = things.stream().map(t -> t.name().toLowerCase(Locale.ENGLISH)).collect(Collectors.toCollection(HashSet::new));
        db.sql("select merchant from txn where deleted_at is null and type = 'EXPENSE' and length(merchant) >= 3 group by merchant order by max(txn_date) desc limit 400").query(String.class).list()
                .stream().filter(m -> names.add(m.toLowerCase(Locale.ENGLISH))).forEach(m -> things.add(new Thing(Kind.SHOP, null, m)));
        LocalDate salary = db.sql("select max(t.txn_date) from txn t join category c on c.id = t.category_id where t.deleted_at is null and t.type = 'INCOME' and lower(c.name) = 'salary' and t.txn_date <= ?").param(today).query(LocalDate.class).optional().orElse(null);
        return Question.read(text, today, facts.thisMonth().from(), salary, things, words().known());
    }

    private Answer answer(Topic topic, Read q) {
        Asked a = new Asked(looker.look(), q);
        return switch (topic) {
            case SPENT -> spent(a);
            case OFTEN -> often(a);
            case BIGGEST -> biggest(a);
            case WHY -> why(a);
            case AFFORD -> afford(a);
            case TODAY -> today(a);
            case LAST -> last(a);
            case BILLS -> bills(a);
            case WORTH -> worth();
            case BALANCE -> balance();
            case SAVE -> save(a);
            case SAVED -> saved(a);
            case GOAL -> goal(a);
            case NOSALARY -> noSalary(a);
            case HEALTH -> health(a);
            case EARNED -> earned(a);
            case LOAN -> loan(a);
            case EMI -> emi(a);
            case HABITS -> habits(a);
            case REPEATS -> repeats(a);
            case SIP -> sip(a);
            case GOLD -> gold();
            case PRICES -> prices(a);
            case PICK -> say(Topic.PICK, "I never say what to buy", "I count, I do not give tips on stocks, funds or gold. I can show what a SIP can become, and what your money does now.", List.of(),
                    new Go("SIP calculator", "/investments/sip-calculator"), new Go("Your investments", "/investments"));
            case CARD -> card(a);
            case LENT -> lent();
            case WEEK -> week(a);
            case CHALLENGE -> challenge(a);
            case HELP -> new Answer(Topic.HELP.name(), "Ask me about your money", "Type it like you talk. Small mistakes are fine. Nothing you type leaves this app.", List.of(), List.of(),
                    List.of(Topic.SPENT, Topic.AFFORD, Topic.LAST, Topic.SAVE, Topic.WHY, Topic.NOSALARY).stream().map(t -> new Choice(t.name(), t.question)).toList());
        };
    }

    private static Answer say(Topic topic, String title, String text, List<Line> sum, Go... links) {
        return new Answer(topic.name(), title, text, sum, List.of(links), List.of());
    }

    private Days days(Asked a) {
        return a.q().days() != null ? a.q().days() : new Days(facts.thisMonth().from(), a.today(), "this month");
    }

    /** What he asks about: a shop, a category, or everything. Bills are in it, like on Home. */
    private static List<Paid> paidFor(Asked a, Days days) {
        Thing t = a.q().thing();
        return a.look().story().all(days.from(), days.to()).stream().filter(p -> t == null || (t.kind() == Kind.CATEGORY ? t.id().equals(p.category()) : t.name().equalsIgnoreCase(p.shop()))).toList();
    }

    private static Go history(Asked a, Days d) {
        Thing t = a.q().thing();
        String what = t == null ? "" : t.kind() == Kind.CATEGORY ? "&category=" + t.id() : "&q=" + Tipster.encode(t.name());
        return new Go("See the entries", "/history?when=choose&from=" + d.from() + "&to=" + d.to() + what);
    }

    private static String on(Asked a) {
        Thing t = a.q().thing();
        return t == null ? "" : t.kind() == Kind.CATEGORY ? " on " + t.name() : " at " + t.name();
    }

    private Answer spent(Asked a) {
        Days d = days(a), b = Question.before(d);
        var now = paidFor(a, d);
        long total = Story.sum(now), before = Story.sum(paidFor(a, b));
        boolean known = !a.look().story().first().isAfter(b.from());
        String more = now.isEmpty() ? "No entry " + d.said() + "." : Talk.times(now.size()).equals("once") ? "One payment." : now.size() + " payments, " + about(total / now.size()) + " each.";
        if (known && total != before) more += " " + rupees(Math.abs(total - before)) + (total > before ? " more" : " less") + " than " + b.said() + ".";
        return say(Topic.SPENT, rupees(total) + on(a) + " " + d.said(), more, parts(a, now), history(a, d), new Go("Why did it change?", "/coach/why"));
    }

    /** The largest parts: categories for everything, shops inside one category, days for one shop. */
    private static List<Line> parts(Asked a, List<Paid> paid) {
        Story s = a.look().story();
        Thing t = a.q().thing();
        if (paid.size() < 2) return List.of();
        if (t != null && t.kind() == Kind.SHOP) return paid.reversed().stream().limit(SHOWN).map(p -> Line.of(Talk.day(p.date(), s.today()), p.amount())).toList();
        return paid.stream().collect(Collectors.groupingBy(p -> t == null ? s.category(p.category()) : p.shop() == null ? "Without a name" : p.shop(), Collectors.summingLong(Paid::amount))).entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey())).limit(SHOWN).map(e -> Line.of(e.getKey(), e.getValue())).toList();
    }

    private Answer often(Asked a) {
        Days d = days(a);
        var paid = paidFor(a, d);
        long total = Story.sum(paid);
        return say(Topic.OFTEN, Talk.times(paid.size()).equals("once") ? "Once " + d.said() : paid.size() + " times " + d.said(), paid.isEmpty() ? "There is no payment" + on(a) + "." : rupees(total) + on(a) + ", " + about(total / paid.size()) + " each time.",
                parts(a, paid), history(a, d));
    }

    private Answer biggest(Asked a) {
        Days d = days(a);
        Story s = a.look().story();
        var paid = paidFor(a, d).stream().sorted(Comparator.comparing(Paid::amount).reversed()).toList();
        if (paid.isEmpty()) return say(Topic.BIGGEST, "No payments " + d.said(), "Then there is nothing to compare.", List.of(), history(a, d));
        long all = Story.sum(paid);
        var top = paid.stream().collect(Collectors.groupingBy(p -> s.category(p.category()), Collectors.summingLong(Paid::amount))).entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow();
        return say(Topic.BIGGEST, "Most went to " + top.getKey(), "%s of %s %s, that is %d%%. Below are the largest payments.".formatted(rupees(top.getValue()), rupees(all), d.said(), top.getValue() * 100 / all),
                paid.stream().limit(SHOWN).map(p -> Line.of((p.shop() == null ? s.category(p.category()) : p.shop()) + ", " + Talk.day(p.date(), s.today()), p.amount())).toList(), history(a, d), new Go("See the report", "/reports"));
    }

    private Answer why(Asked a) {
        var r = reasons.view(a.look().story());
        Go more = new Go("See the reasons", "/coach/why");
        if (r.days() == 0) return say(Topic.WHY, "I cannot compare yet", "I need 2 weeks of entries to compare.", List.of(), more);
        long change = r.nowPaise() - r.beforePaise();
        if (r.changes().isEmpty() || change == 0) return say(Topic.WHY, "Nothing changed much", "In " + r.days() + " days you spent " + rupees(r.nowPaise()) + ", like before.", List.of(), more);
        var top = r.changes().stream().filter(c -> c.nowPaise() > c.beforePaise() == change > 0).findFirst().orElse(r.changes().getFirst());
        long part = top.nowPaise() - top.beforePaise();
        String because = Math.abs(top.oftenPaise()) >= Math.abs(top.pricePaise()) ? "you paid there %s, before %s".formatted(Talk.times(top.timesNow()), Talk.times(top.timesBefore())) : "one payment was " + (part > 0 ? "larger" : "smaller") + " than before";
        return say(Topic.WHY, rupees(Math.abs(change)) + (change > 0 ? " more" : " less") + " than the " + r.days() + " days before", "Mostly " + top.name() + ": " + because + ". Bills are not in this.",
                r.changes().stream().limit(SHOWN).map(c -> Line.of(c.name(), c.nowPaise() - c.beforePaise())).toList(), more);
    }

    private Answer afford(Asked a) {
        Long price = a.q().amount();
        if (price == null) return say(Topic.AFFORD, "How much does it cost?", "Ask with the price, like \"Can I buy a phone for 15000?\"", List.of(), new Go("What is free to spend", "/plan/afford"));
        var m = a.look().month();
        Story s = a.look().story();
        LocalDate today = a.today();
        List<Flow> flows = new ArrayList<>(Outlook.flows(today, m.comes(), m.goes()));
        long goes = m.goes().stream().mapToLong(Outlook.Sure::amountPaise).sum(), comes = m.comes().stream().mapToLong(Outlook.Sure::amountPaise).sum();
        List<Line> sum = new ArrayList<>(List.of(Line.of("In your accounts", m.havePaise())));
        if (comes > 0) sum.add(Line.of("Comes until " + Talk.day(m.until(), today), comes));
        sum.add(Line.of("Bills, EMIs and more until then", -goes));
        flows.add(new Flow(0, -price));
        long aDay = Replay.safeADay(m.havePaise(), s.spentToday(), flows, m.days());
        Go[] links = {new Go("What is free to spend", "/plan/afford"), new Go("See one year with it", "/coach/what-if?buy=" + price)};
        String title;
        if (m.from() == Outlook.From.DAYS) {
            var road = Replay.road(s.past(), s.fit(), m.havePaise(), s.spentToday(), flows, m.days(), s.sinceSalary(), s.seed());
            var end = road.days().getLast();
            sum.add(Line.of("Your usual spending until then", -m.spends().middlePaise()));
            sum.add(Line.of("This", -price));
            sum.add(Line.of("Left on " + Talk.day(m.until(), today), end.middle()));
            title = road.safe() >= 90 ? "Yes, it fits" : road.safe() >= 60 ? "It fits, but it is tight" : "Not before " + Talk.day(m.until().plusDays(1), today);
            String text = "Without it your money lasts in %s cases, with it in %s.".formatted(Talk.chance(m.safe()), Talk.chance(road.safe()));
            if (road.safe() < 90 && aDay >= 10_00) text += " With " + rupees(aDay) + " a day it does last.";
            return say(Topic.AFFORD, title, text, sum, links);
        }
        long limit = m.limitPaise(), end = limit == 0 ? m.havePaise() + comes - goes - price : m.limitEndPaise() - price;
        if (limit > 0) sum.add(Line.of("Your daily limit until then", m.limitEndPaise() - m.havePaise() - comes + goes));
        sum.add(Line.of("This", -price));
        sum.add(Line.of("Left on " + Talk.day(m.until(), today), end));
        title = end >= 0 && aDay >= 0 ? "Yes, it fits" : aDay >= 10_00 ? "Only if you spend less" : "Not before " + Talk.day(m.until().plusDays(1), today);
        return say(Topic.AFFORD, title, end >= 0 && aDay >= 0 ? "After your bills" + (limit > 0 ? " and your daily limit" : "") + " there is still " + rupees(end) + "." : aDay >= 10_00 ? "Then " + rupees(aDay) + " a day is the most until " + Talk.day(m.until(), today) + "."
                : "It would take money that your bills need.", sum, links);
    }

    private Answer today(Asked a) {
        var t = undiyal.view().today();
        var m = a.look().month();
        String until = Talk.day(m.until(), a.today());
        List<Line> sum = new ArrayList<>(List.of(Line.of("Your daily limit", t.limitPaise()), Line.of("Spent today", t.spentPaise())));
        if (t.limitPaise() == 0) return say(Topic.TODAY, m.aDayPaise() > 0 ? rupees(m.aDayPaise()) + " a day" : "Nothing is free now", "You have no daily limit yet. After your bills, this much a day lasts until " + until + ".",
                List.of(Line.of("In your accounts", m.havePaise()), Line.of("Days", Integer.toString(m.days())), Line.of("For every day", m.aDayPaise())), new Go("Set a daily limit", "/undiyal"));
        long left = t.limitPaise() - t.spentPaise();
        String text = m.aDayPaise() < 0 ? "But your bills need more than you have until " + until + "." : m.aDayPaise() < t.limitPaise() ? "But only " + rupees(m.aDayPaise()) + " a day lasts until " + until + "." : "Your money can hold up to " + rupees(m.aDayPaise()) + " a day until " + until + ".";
        sum.add(Line.of("What lasts, for every day", m.aDayPaise()));
        return say(Topic.TODAY, left >= 0 ? rupees(left) + " left today" : rupees(-left) + " over today", text, sum, new Go("See the days", "/coach/ahead"));
    }

    private Answer last(Asked a) {
        var m = a.look().month();
        String until = Talk.day(m.until(), a.today());
        Go more = new Go("See the days", "/coach/ahead");
        if (m.ends() == null) return say(Topic.LAST, "I need one thing first", "Set a daily limit, then I can count until " + until + ".", List.of(), new Go("Set a daily limit", "/undiyal"));
        List<Line> sum = List.of(Line.of("In your accounts", m.havePaise()), Line.of("Comes until then", m.comes().stream().mapToLong(Outlook.Sure::amountPaise).sum()), Line.of("Bills, EMIs and more", -m.goes().stream().mapToLong(Outlook.Sure::amountPaise).sum()),
                Line.of(m.from() == Outlook.From.DAYS ? "Your usual spending" : "Your daily limit on every day", -m.spends().middlePaise()));
        if (m.from() == Outlook.From.LIMIT) return say(Topic.LAST, m.emptyOn() == null ? "Yes, about " + about(m.ends().middlePaise()) + " is left" : "No, only until " + Talk.day(m.emptyOn(), a.today()), "This counts with your daily limit until " + until + ". After 4 weeks of entries I count with your real days.", sum, more);
        String title = m.safe() >= 90 ? "Yes, it lasts" : m.safe() >= 60 ? "Most likely, but it is tight" : "Not if you go on like this";
        return say(Topic.LAST, title, "Until " + until + " it lasts in " + Talk.chance(m.safe()) + " cases. Then about " + about(m.ends().middlePaise()) + " is left, between " + about(m.ends().lowPaise()) + " and " + about(m.ends().highPaise()) + ".", sum, more);
    }

    private Answer bills(Asked a) {
        var next = dues.next30Days();
        if (next.isEmpty()) return say(Topic.BILLS, "Nothing to pay in the next 30 days", "Add your rent, recharge and EMIs, then I remind you.", List.of(), new Go("Add a bill", "/plan/bills/new"));
        var first = next.getFirst();
        String when = first.inDays() < 0 ? "is late by " + Talk.days(-first.inDays()) : first.inDays() == 0 ? "is today" : "is in " + Talk.days(first.inDays());
        return say(Topic.BILLS, first.name() + " " + when, next.size() == 1 ? rupees(first.amountPaise()) + "." : next.size() + " payments in 30 days, all together " + rupees(next.stream().mapToLong(DueService.Due::amountPaise).sum()) + ".",
                next.stream().limit(SHOWN).map(d -> Line.of(d.name() + ", " + Talk.day(d.date(), a.today()), d.amountPaise())).toList(), new Go("See all", "/plan"));
    }

    private Answer worth() {
        var w = worth.view();
        List<Line> sum = new ArrayList<>(List.of(Line.of("Accounts", w.accountsPaise()), Line.of("Investments", w.investmentsPaise())));
        if (w.owedToMePaise() > 0) sum.add(Line.of("Friends owe you", w.owedToMePaise()));
        if (w.iOwePaise() > 0) sum.add(Line.of("You owe friends", -w.iOwePaise()));
        if (w.loansPaise() > 0) sum.add(Line.of("Loans", -w.loansPaise()));
        return say(Topic.WORTH, rupees(w.totalPaise()), (w.monthPaise() >= 0 ? rupees(w.monthPaise()) + " more" : rupees(-w.monthPaise()) + " less") + " than at the start of this month.", sum, new Go("See your net worth", "/worth"));
    }

    private Answer balance() {
        var all = accounts.list().stream().filter(x -> x.active() && x.type() != Account.Type.INVESTMENT && x.type() != Account.Type.CARD).toList();
        return say(Topic.BALANCE, rupees(all.stream().mapToLong(AccountService.AccountView::balancePaise).sum()), "In your banks, wallets and cash.", all.stream().map(x -> Line.of(x.name(), x.balancePaise())).toList(), new Go("Correct a balance", "/settings/accounts"));
    }

    private Answer save(Asked a) {
        var c = a.look().cheaper();
        Go more = new Go("See where", "/coach/save");
        if (c.isEmpty()) return say(Topic.SAVE, a.look().story().weeks() < 4 ? "I need 4 weeks of entries first" : "Your weeks are very even", a.look().story().weeks() < 4 ? "Then I compare your weeks with your own cheaper weeks." : "I found no category that jumps up and down. Look at the payments that come every month.", List.of(),
                new Go("See regular payments", "/coach/learned"));
        long all = c.stream().mapToLong(x -> x.weeks().perMonth()).sum();
        return say(Topic.SAVE, "Up to " + rupees(all) + " a month", "If every week was like your own cheaper weeks. The most is in " + c.getFirst().name() + ".", c.stream().limit(SHOWN).map(x -> Line.of(x.name(), x.weeks().perMonth())).toList(), more, new Go("Start a challenge", "/coach/challenge"));
    }

    private Answer saved(Asked a) {
        Days d = days(a);
        var m = facts.between(d.from(), d.to());
        return say(Topic.SAVED, m.saved() >= 0 ? rupees(m.saved()) + " left over " + d.said() : rupees(-m.saved()) + " more went out than came in", m.in() > 0 ? "That is " + Math.floorDiv(m.saved() * 100, m.in()) + "% of what came in." : "No money came in " + d.said() + ".",
                List.of(Line.of("Came in", m.in()), Line.of("Spent", -m.out())), new Go("See your months", "/reports"), new Go("Where can I save?", "/coach/save"));
    }

    private Answer goal(Asked a) {
        Long want = a.q().amount(), left = Facts.saved(a.look().months());
        if (want != null && a.q().months() != null && a.q().months() > 0) {
            long month = Math.ceilDiv(want, a.q().months() * 100L) * 100;
            return say(Topic.GOAL, rupees(month) + " a month", "%s in %d months.".formatted(rupees(want), a.q().months()) + (left == null ? "" : " You have about " + about(left) + " left over in a month."), List.of(Line.of("The sum", "%s ÷ %d".formatted(rupees(want), a.q().months()))), new Go("Add this goal", "/plan/goals/new"));
        }
        if (want != null) {
            if (left == null || left <= 0) return say(Topic.GOAL, "I cannot say when yet", left == null ? "I need one whole month of entries with your salary, to see what is left over." : "In your last months nothing was left over.", List.of(), new Go("Where can I save?", "/coach/save"));
            long months = Math.ceilDiv(want, left);
            return say(Topic.GOAL, "In about " + (months == 1 ? "1 month" : months + " months"), "If all that is left over goes into it.", List.of(Line.of("It costs", want), Line.near("Left over in a month", left)), new Go("Add this goal", "/plan/goals/new"));
        }
        var open = goals.goals().stream().filter(g -> g.savedPaise() < g.targetPaise()).toList();
        if (open.isEmpty()) return say(Topic.GOAL, "You have no open goal", "Add one with an amount and a day. Then I tell you if you are on time.", List.of(), new Go("Add a goal", "/plan/goals/new"));
        var g = open.stream().filter(x -> a.q().rest().contains(x.name().toLowerCase(Locale.ENGLISH))).findFirst().orElse(open.getFirst());
        var pace = Paces.of(g, a.today());
        return say(Topic.GOAL, pace.on() == null ? g.name() + " does not move" : g.name() + ": " + Talk.day(pace.on(), a.today()), pace.on() == null ? "Nothing went in for a while." : "At your speed. You wanted it on " + Talk.day(g.targetDate(), a.today()) + ".",
                List.of(Line.of("Still missing", g.targetPaise() - g.savedPaise()), Line.near("You put in, in a month", pace.perMonthPaise()), Line.near("It needs, in a month", g.perMonthPaise())), new Go("See all goals", "/coach/goals"));
    }

    private Answer noSalary(Asked a) {
        var r = a.look().reach();
        if (r.tenths() == null) return say(Topic.NOSALARY, "I need one thing first", "Set a daily limit, then I know what you need in a month.", List.of(), new Go("Set a daily limit", "/undiyal"));
        List<Line> sum = new ArrayList<>(List.of(Line.of("In your accounts", r.accounts())));
        if (r.deposits() > 0) sum.add(Line.of("Fixed deposits", r.deposits()));
        if (r.cards() > 0) sum.add(Line.of("Owed on cards", -r.cards()));
        sum.add(Line.near("You need in a month", r.needs()));
        return say(Topic.NOSALARY, "Your money lasts " + Talk.tenths(r.tenths()) + " months", "With your bills, EMIs and usual spending, and no salary. Funds and shares are not counted, because their price can fall.", sum, new Go("See it on a line", "/coach/what-if?salary=0"));
    }

    private Answer health(Asked a) {
        var h = health.view(a.look());
        var first = h.checks().stream().filter(c -> c.state() == Health.State.LOOK).findFirst();
        return say(Topic.HEALTH, h.known() == 0 ? "I need more entries first" : h.good() + " of " + h.known() + " are good", first.map(c -> "Look first at: " + c.name().toLowerCase(Locale.ENGLISH) + ".").orElse(h.known() == 0 ? "Add your salary and a daily limit." : "Nothing needs you now."),
                h.checks().stream().filter(c -> c.state() != Health.State.UNKNOWN).map(c -> Line.of(c.name(), c.value())).toList(), new Go("See every check", "/coach/health"));
    }

    private Answer earned(Asked a) {
        Days d = days(a);
        long in = facts.between(d.from(), d.to()).in();
        var salary = bills.salary().orElse(null);
        String next = salary == null ? "Add your salary, then I know when the next one comes." : "Next: " + salary.name() + ", " + rupees(salary.amountPaise()) + " on " + Talk.day(salary.next(), a.today()) + ".";
        return say(Topic.EARNED, rupees(in) + " came in " + d.said(), next, List.of(), salary == null ? new Go("Add your salary", "/plan/bills/new?salary") : new Go("Open pay day", "/payday"));
    }

    private Answer loan(Asked a) {
        long extra = a.q().amount() == null ? 1_000_00 : a.q().amount();
        var o = loans.order(extra);
        if (o.loans() == 0) return say(Topic.LOAN, "You have no open loan here", "Add it, then I count its interest and its last day.", List.of(), new Go("Add a loan", "/plan/loans/new"));
        long saves = o.now().interestPaise() - o.rate().interestPaise();
        String name = o.rate().ends().getFirst().name();
        return say(Topic.LOAN, o.loans() == 1 ? rupees(extra) + " more a month saves " + about(saves) : "The highest interest first saves the most", (o.loans() == 1 ? "" : "With " + rupees(extra) + " more a month, " + name + " is over first. ") + "Now you are free on " + Talk.day(o.now().freeOn(), a.today()) + ", then on " + Talk.day(o.rate().freeOn(), a.today()) + ".",
                List.of(Line.near("Interest as it is now", o.now().interestPaise()), Line.near("With " + rupees(extra) + " more", o.rate().interestPaise()), Line.near("You save", saves)), new Go("See both ways", "/plan/loans/order?extra=" + extra));
    }

    private Answer emi(Asked a) {
        Long in = facts.income(a.look().months());
        long now = a.look().reach().emis();
        Go check = new Go("Check the real rate", "/plan/loans/check");
        if (in == null) return say(Topic.EMI, "I need your salary first", "Many banks want all EMIs together under " + EMI_MOST + "% of it.", List.of(), new Go("Add your salary", "/plan/bills/new?salary"), check);
        long room = in * EMI_MOST / 100 - now, asked = a.q().amount() == null ? 0 : a.q().amount();
        List<Line> sum = new ArrayList<>(List.of(Line.of("Comes in a month", in), Line.of(EMI_MOST + "% of it", in * EMI_MOST / 100), Line.of("EMIs you have", -now)));
        if (asked == 0 || asked > in) return say(Topic.EMI, room > 0 ? "Up to " + rupees(room) + " a month" : "There is no room now", "Then all EMIs together stay under " + EMI_MOST + "% of what comes in." + (asked > in ? " For a loan of " + rupees(asked) + ", check its EMI first." : ""), sum, check);
        sum.add(Line.of("The new one", -asked));
        return say(Topic.EMI, asked <= room ? "It stays under " + EMI_MOST + "%" : "It is too much", "All EMIs together would be " + Math.ceilDiv((now + asked) * 100, in) + "% of what comes in.", sum, new Go("See one year with it", "/coach/what-if?emi=" + asked), check);
    }

    private Answer habits(Asked a) {
        var l = learned.view(a.look());
        if (l.habits().isEmpty()) return say(Topic.HABITS, "I am still learning", "I have " + (l.weeks() == 1 ? "1 week" : l.weeks() + " weeks") + " of your entries. The first habits show after 2 to 4 weeks.", List.of(), new Go("What I learn", "/coach/learned"));
        var first = l.habits().getFirst();
        return say(Topic.HABITS, first.title(), first.text(), l.habits().stream().skip(1).limit(SHOWN).map(h -> Line.of(h.title(), "")).toList(), new Go("See all habits", "/coach/learned"));
    }

    private Answer repeats(Asked a) {
        var l = learned.view(a.look());
        var known = bills.list().stream().filter(b -> !b.moneyIn()).toList();
        var fresh = l.repeats().stream().filter(r -> !r.known()).toList();
        long all = bills.perMonth(false) + a.look().reach().emis() + a.look().repeats().stream().filter(r -> !r.known()).mapToLong(r -> Learned.perMonth(r.found())).sum();
        List<Line> sum = new ArrayList<>(known.stream().map(b -> Line.of(b.name(), b.amountPaise())).toList());
        if (a.look().reach().emis() > 0) sum.add(Line.of("EMIs", a.look().reach().emis()));
        fresh.forEach(r -> sum.add(Line.of(r.shop() + ", found by me", r.amountPaise())));
        if (sum.isEmpty()) return say(Topic.REPEATS, "Nothing regular yet", "I find a payment that comes back after 3 times.", List.of(), new Go("Add a bill", "/plan/bills/new"));
        return say(Topic.REPEATS, "About " + about(all) + " a month", "Your bills, EMIs and payments that come back.", sum, new Go("See them", "/coach/learned"));
    }

    private Answer sip(Asked a) {
        if (a.q().amount() != null) return say(Topic.SIP, "Look at it on the line", "The calculator shows what " + rupees(a.q().amount()) + " a month can become. You choose the return, nobody knows it before.", List.of(), new Go("Open the calculator", "/investments/sip-calculator?amount=" + a.q().amount() / 100));
        var o = investments.overview();
        if (o.worthPaise() == 0) return say(Topic.SIP, "You have no investments here", "Add your FD, fund, stock or gold, then I follow it.", List.of(), new Go("Add one", "/investments/add"));
        return say(Topic.SIP, rupees(o.worthPaise()) + " now", (o.profitPaise() >= 0 ? rupees(o.profitPaise()) + " more" : rupees(-o.profitPaise()) + " less") + " than you put in.", o.groups().stream().map(g -> Line.of(g.label(), g.valuePaise())).toList(), new Go("See them", "/investments"));
    }

    private Answer gold() {
        var o = investments.overview();
        var his = o.holdings().stream().filter(h -> h.type().equals("GOLD")).toList();
        if (his.isEmpty()) return say(Topic.GOLD, "You have no gold here", "Add it with its weight, then its price moves with the gold funds.", List.of(), new Go("Add gold", "/investments/add/gold"));
        return say(Topic.GOLD, rupees(his.stream().mapToLong(InvestmentView.HoldingView::valuePaise).sum()), "Your gold at the last price I know.", his.stream().map(h -> Line.of(h.name(), h.valuePaise())).toList(), new Go("See the price", "/investments/" + his.getFirst().id()));
    }

    private Answer prices(Asked a) {
        var all = outside.rises();
        if (all.isEmpty()) return say(Topic.PRICES, "I have no number yet", "It comes from the World Bank, once a month.", List.of());
        var r = all.getFirst();
        long have = Math.max(0, a.look().month().havePaise());
        return say(Topic.PRICES, r.text() + " in " + r.year(), "That is the last full year I know, for India. " + rupees(have) + " that only lies there can buy " + about(r.lost(have)) + " less after such a year.",
                all.stream().limit(SHOWN).map(x -> Line.of("In " + x.year(), x.text())).toList(), new Go("See one year with it", "/coach/what-if?prices=" + r.percent().setScale(0, java.math.RoundingMode.HALF_UP)));
    }

    private Answer card(Asked a) {
        var his = cards.list().stream().filter(c -> c.details() != null).toList();
        if (his.isEmpty()) return say(Topic.CARD, "You have no card here", "Add it with its limit and dates, then I watch the bill.", List.of(), new Go("Add a card", "/plan/cards/new"));
        var c = his.getFirst();
        var b = c.details().bill();
        String bill = b == null || b.openPaise() <= 0 ? "No bill is open." : rupees(b.openPaise()) + " by " + Talk.day(b.dueDate(), a.today()) + ". Pay it in full, then it costs no interest.";
        return say(Topic.CARD, rupees(Math.max(0, c.owedPaise())) + " used on " + c.name(), bill, List.of(Line.of("Limit", c.details().limitPaise()), Line.of("Left to use", c.details().leftPaise())), new Go("Open the card", "/plan/cards/" + c.id()));
    }

    private Answer lent() {
        var all = people.all();
        if (all.owedToMePaise() == 0 && all.iOwePaise() == 0) return say(Topic.LENT, "Nobody owes anything", "Not to you, and you owe nobody.", List.of(), new Go("People", "/plan/people"));
        return say(Topic.LENT, rupees(all.owedToMePaise()) + " comes back to you", all.iOwePaise() > 0 ? "You owe " + rupees(all.iOwePaise()) + "." : "You owe nobody.",
                all.people().stream().filter(p -> p.balancePaise() != 0).limit(SHOWN).map(p -> Line.of(p.name(), p.balancePaise())).toList(), new Go("People", "/plan/people"));
    }

    private Answer week(Asked a) {
        Story s = a.look().story();
        // "How was my week" on a Monday means the one that is over.
        boolean last = a.q().days() != null && a.q().days().said().equals("last week") || s.today().equals(Weeks.monday(s.today()));
        var w = weeks.view(s, last ? 1 : 0);
        String text = w.beforePaise() == null ? "Next week I can compare." : w.spentPaise() == w.beforePaise() ? "The same as the week before." : rupees(Math.abs(w.spentPaise() - w.beforePaise())) + (w.spentPaise() < w.beforePaise() ? " less" : " more") + (w.over() ? " than the week before." : " than on the same days last week.");
        return say(Topic.WEEK, rupees(w.spentPaise()) + (w.over() ? " last week" : " this week"), text, w.biggest().stream().map(b -> Line.of(b.name(), b.amountPaise())).toList(), new Go("See the week", "/coach/week" + (last ? "?ago=1" : "")));
    }

    private Answer challenge(Asked a) {
        var v = challenges.view(a.look());
        if (v.now() != null) return say(Topic.CHALLENGE, v.now().title(), v.now().text() + ".", List.of(), new Go("Open it", "/coach/challenge"));
        return say(Topic.CHALLENGE, v.ideas().isEmpty() ? "I need 2 weeks of entries first" : v.ideas().getFirst().title(), v.ideas().isEmpty() ? "Then the goal comes from your own weeks." : v.ideas().getFirst().text(), v.ideas().stream().skip(1).map(i -> Line.of(i.title(), "")).toList(), new Go("Choose one", "/coach/challenge"));
    }
}
