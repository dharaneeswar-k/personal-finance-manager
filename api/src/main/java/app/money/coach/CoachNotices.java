package app.money.coach;

import static app.money.coach.Talk.rupees;

import app.money.notice.NoticeSource;
import app.money.rules.coach.Challenge.State;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Only what cannot wait, the week that is over, and a finished challenge. Everything else waits until he opens the coach. */
@Component
class CoachNotices implements NoticeSource {
    private final Looker looker;
    private final Tipster tips;
    private final Weeks weeks;
    private final Challenges challenges;

    CoachNotices(Looker looker, Tipster tips, Weeks weeks, Challenges challenges) {
        this.looker = looker;
        this.tips = tips;
        this.weeks = weeks;
        this.challenges = challenges;
    }

    @Override
    public List<Draft> drafts(LocalDate today) {
        List<Draft> out = new ArrayList<>();
        Look look = looker.look();
        // Late payments have their own notices already.
        tips.tips(look, 5).stream().filter(t -> t.rank().kind().equals("SHORT")).findFirst().ifPresent(t -> out.add(new Draft("coach:" + t.key(), t.title(), t.text(), "/coach")));
        if (today.getDayOfWeek() == DayOfWeek.MONDAY && !look.story().first().isAfter(today.minusDays(7))) {
            var w = weeks.view(look.story(), 1);
            String more = w.beforePaise() == null || w.beforePaise() == w.spentPaise() ? "" : " " + rupees(Math.abs(w.spentPaise() - w.beforePaise())) + (w.spentPaise() < w.beforePaise() ? " less" : " more") + " than the week before.";
            out.add(new Draft("coach:WEEK:" + w.from(), "Your week is ready", "You spent " + rupees(w.spentPaise()) + "." + more, "/coach/week?ago=1"));
        }
        challenges.view(look).past().stream().findFirst().filter(c -> c.ends().equals(today.minusDays(1))).ifPresent(c -> out.add(new Draft("coach:CHALLENGE:" + c.id(), c.state() == State.WON ? "Challenge won" : "Challenge over", c.title() + ". " + c.text() + ".", "/coach/challenge")));
        return out;
    }
}
