package app.money.coach;

import app.money.coach.Challenges.Kind;
import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.plan.GoalService;
import app.money.rules.coach.Replay;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The money coach. It counts, shows the sum and offers one button. It changes nothing by itself. */
@RestController
@RequestMapping("/api/coach")
class CoachController {
    private static final int FIRST = 3, ALL = 20, FAR = 52;
    private static final long MOST = 1_00_00_00_000_00L;

    private final Looker looker;
    private final Tipster tips;
    private final Health health;
    private final Learned learned;
    private final Reasons reasons;
    private final Weeks weeks;
    private final WhatIf whatIf;
    private final Challenges challenges;
    private final Asker asker;
    private final OutsideNumbers outside;
    private final GoalService goals;
    private final Stories stories;
    private final IndiaTime time;

    CoachController(Looker looker, Tipster tips, Health health, Learned learned, Reasons reasons, Weeks weeks, WhatIf whatIf, Challenges challenges, Asker asker, OutsideNumbers outside, GoalService goals, Stories stories, IndiaTime time) {
        this.looker = looker;
        this.tips = tips;
        this.health = health;
        this.learned = learned;
        this.reasons = reasons;
        this.weeks = weeks;
        this.whatIf = whatIf;
        this.challenges = challenges;
        this.asker = asker;
        this.outside = outside;
        this.goals = goals;
        this.stories = stories;
        this.time = time;
    }

    /** One old guess and what really happened. */
    record Guess(LocalDate from, LocalDate to, long lowPaise, long middlePaise, long highPaise, long realPaise, boolean right) {}
    record Week(long spentPaise, Long beforePaise) {}
    record Page(Outlook.Month month, List<Tipster.Tip> tips, int moreTips, Health.View health, int weeks, List<Learned.Habit> habits, Week week, Challenges.Running challenge, int won) {}

    @GetMapping
    @Transactional(readOnly = true)
    Page page() {
        Look look = looker.look();
        var all = tips.tips(look, ALL);
        var week = weeks.view(look.story(), 0);
        var games = challenges.view(look);
        return new Page(look.month(), all.stream().limit(FIRST).toList(), Math.max(0, all.size() - FIRST), health.view(look), look.story().weeks(), learned.view(look).habits().stream().limit(2).toList(), new Week(week.spentPaise(), week.beforePaise()), games.now(), games.won());
    }

    record Ahead(Outlook.Month month, List<Guess> guesses) {}

    @GetMapping("/ahead")
    @Transactional(readOnly = true)
    Ahead ahead() {
        Look look = looker.look();
        LocalDate today = look.story().today();
        return new Ahead(look.month(), look.story().fit().checks().stream().map((Replay.Check c) -> {
            LocalDate from = today.minusWeeks(c.weeksAgo());
            return new Guess(from, from.plusWeeks(c.weeks()).minusDays(1), c.low(), c.middle(), c.high(), c.real(), c.right());
        }).toList());
    }

    @GetMapping("/tips")
    @Transactional(readOnly = true)
    List<Tipster.Tip> tips() {
        return tips.tips(looker.look(), ALL);
    }

    record TipAnswer(String key, Tipster.Said answer) {}

    @PostMapping("/tips/answer")
    void answer(@RequestBody TipAnswer body) {
        if (body.answer() == null) throw ApiException.bad("INVALID", "Choose an answer.");
        tips.answer(body.key(), body.answer());
    }

    @PostMapping("/tips/undo")
    void takeBack(@RequestBody TipAnswer body) {
        tips.takeBack(body.key());
    }

    @GetMapping("/health")
    @Transactional(readOnly = true)
    Health.View health() {
        return health.view(looker.look());
    }

    @GetMapping("/learned")
    @Transactional(readOnly = true)
    Learned.View learned() {
        return learned.view(looker.look());
    }

    @GetMapping("/why")
    @Transactional(readOnly = true)
    Reasons.View why() {
        return reasons.view(stories.read());
    }

    record Save(int weeks, List<Look.Cheaper> items, long perMonthPaise) {}

    @GetMapping("/save")
    @Transactional(readOnly = true)
    Save save() {
        Look look = looker.look();
        return new Save(look.story().weeks(), look.cheaper(), look.cheaper().stream().mapToLong(c -> c.weeks().perMonth()).sum());
    }

    @GetMapping("/week")
    @Transactional(readOnly = true)
    Weeks.View week(@RequestParam(defaultValue = "0") int ago) {
        if (ago < 0 || ago > FAR) throw ApiException.bad("INVALID", "Choose a week of the last year.");
        return weeks.view(stories.read(), ago);
    }

    @GetMapping("/what-if")
    @Transactional(readOnly = true)
    WhatIf.View whatIf(@RequestParam(required = false) Integer salary, @RequestParam(required = false) Integer spend, @RequestParam(required = false) Integer prices,
                       @RequestParam(required = false) Long emiPaise, @RequestParam(required = false) Integer months, @RequestParam(required = false) Long buyPaise) {
        for (Long amount : new Long[] {emiPaise, buyPaise}) if (amount != null && (amount < 0 || amount > MOST)) throw ApiException.bad("INVALID", "This amount is too large.");
        if (months != null && (months < 1 || months > 600)) throw ApiException.bad("INVALID", "Type the months between 1 and 600.");
        return whatIf.view(stories.read(), new WhatIf.Ask(salary, spend, prices, emiPaise, months, buyPaise));
    }

    record PriceRise(int year, BigDecimal percent) {}

    @GetMapping("/prices")
    List<PriceRise> prices() {
        return outside.rises().stream().map(r -> new PriceRise(r.year(), r.percent())).toList();
    }

    record GoalPace(long id, String name, long targetPaise, long savedPaise, LocalDate wanted, long perMonthPaise, long needsPaise, LocalDate on, boolean late) {}
    /** leftOverPaise: what is left over in one of his months, null before the first whole one. */
    record GoalPaces(List<GoalPace> goals, Long leftOverPaise) {}

    @GetMapping("/goals")
    @Transactional(readOnly = true)
    GoalPaces goals() {
        LocalDate today = time.today();
        return new GoalPaces(goals.goals().stream().map(g -> {
            var p = Paces.of(g, today);
            return new GoalPace(g.id(), g.name(), g.targetPaise(), g.savedPaise(), g.targetDate(), p.perMonthPaise(), g.perMonthPaise(), p.on(), p.on() == null || p.on().isAfter(g.targetDate()));
        }).toList(), Facts.saved(looker.look().months()));
    }

    @GetMapping("/challenges")
    @Transactional(readOnly = true)
    Challenges.View challenges() {
        return challenges.view(looker.look());
    }

    record Start(Kind kind, Long categoryId, String shop, long target) {}
    record Started(long id) {}

    @PostMapping("/challenges")
    Started start(@RequestBody Start body) {
        if (body.kind() == null) throw ApiException.bad("INVALID", "Choose one of the challenges.");
        return new Started(challenges.start(body.kind(), body.categoryId(), body.shop(), body.target()));
    }

    @DeleteMapping("/challenges/{id}")
    void stop(@PathVariable long id) {
        challenges.stop(id);
    }

    record Ask(String text, String topic) {}

    /** topic: what he tapped when it was not sure. */
    @PostMapping("/ask")
    @Transactional
    public Asker.Answer ask(@RequestBody Ask body) {
        return body.topic() == null ? asker.ask(body.text()) : asker.picked(body.text(), body.topic());
    }
}
