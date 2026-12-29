package app.money.coach;

import app.money.rules.coach.Better.Weeks;
import app.money.rules.coach.Repeats;
import java.util.List;

/** Everything that one page or one answer needs, worked out once. */
record Look(Story story, Outlook.Month month, Facts.Reach reach, List<Facts.Month> months, List<Regular> repeats, List<Cheaper> cheaper) {
    /** A payment that comes back. known: it is one of his bills or loans. */
    record Regular(Repeats.Found found, boolean known) {}

    /** What he would save if every week was like his own cheaper weeks. shop: where most of it goes, or null. */
    record Cheaper(long categoryId, String name, String icon, Weeks weeks, String shop) {}
}
