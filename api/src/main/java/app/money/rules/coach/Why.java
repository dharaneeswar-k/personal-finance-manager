package app.money.rules.coach;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Why he spent more or less than in the time before: more often, or more each time. The two always add up to the change. */
public final class Why {
    private Why() {}

    /** often: what more or fewer payments changed, at the old usual price. price: what dearer or cheaper ones changed. */
    public record Change<K>(K key, int timesBefore, int timesNow, long before, long now, long often, long price) {
        public long total() {
            return now - before;
        }
    }

    /** The largest change first, up or down. */
    public static <K> List<Change<K>> explain(List<Paid> before, List<Paid> now, Function<Paid, K> by) {
        List<Change<K>> out = new ArrayList<>();
        for (K key : Stream.concat(before.stream(), now.stream()).map(by).filter(Objects::nonNull).collect(Collectors.toCollection(java.util.LinkedHashSet::new))) {
            var a = before.stream().filter(p -> key.equals(by.apply(p))).toList();
            var b = now.stream().filter(p -> key.equals(by.apply(p))).toList();
            long was = a.stream().mapToLong(Paid::amount).sum(), is = b.stream().mapToLong(Paid::amount).sum();
            long often = a.isEmpty() ? is : Math.round((double) was * (b.size() - a.size()) / a.size());
            out.add(new Change<>(key, a.size(), b.size(), was, is, often, is - was - often));
        }
        out.sort(Comparator.comparing((Change<K> c) -> Math.abs(c.total())).reversed());
        return out;
    }
}
