package app.money.rules.coach;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Which few things to say first. Danger always comes first. The rest by how many rupees it is worth, how sure it is, and what he used before. */
public final class Tips {
    private static final int LOUD = 1_000;

    private Tips() {}

    /**
     * kind: tips of one kind learn together. perMonth: what it is worth to him in a month, or what can go wrong.
     * sure: 0 to 100. danger: a bill or his next days are not safe.
     */
    public record Tip(String kind, long perMonth, int sure, boolean danger) {}
    /** How often he used and how often he hid tips of one kind. */
    public record Answers(int used, int hidden) {}

    /** 1 at the start. Up to 2 for a kind he uses, near 0 for a kind he always hides. */
    static double taste(Answers a) {
        return a == null ? 1 : 2.0 * (a.used() + 1) / (a.used() + a.hidden() + 2);
    }

    static double score(Tip t, Answers answers) {
        double worth = Math.log1p(Math.max(0, t.perMonth()) / 100.0) * t.sure() / 100;
        return t.danger() ? LOUD + worth : worth * taste(answers);
    }

    /** At most one of each kind, so the page never says the same thing three times. */
    public static <T> List<T> first(List<T> all, Function<T, Tip> tip, Map<String, Answers> answers, int most) {
        Set<String> kinds = new HashSet<>();
        return all.stream().sorted(Comparator.comparingDouble((T t) -> score(tip.apply(t), answers.get(tip.apply(t).kind()))).reversed())
                .filter(t -> kinds.add(tip.apply(t).kind())).limit(most).toList();
    }
}
