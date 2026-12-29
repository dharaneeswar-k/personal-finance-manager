package app.money.rules.coach;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds out what is asked, by comparing with example questions. Whole words count, and pieces of three letters, so a wrong letter does not matter much.
 * Rare words such as "salary" count more than "how". Small and on his own server: his questions go nowhere.
 */
public final class Words {
    private static final double PIECE = 0.45;

    /** like: 0 nothing in common, 1 the same question. */
    public record Match(String topic, double like) {}
    private record Example(String topic, Map<String, Double> parts) {}

    private final List<Example> examples = new ArrayList<>();
    private final Map<String, Double> rare = new HashMap<>();
    private final Set<String> known = new HashSet<>();

    /** Topic to example questions. */
    public Words(Map<String, List<String>> topics) {
        Map<String, Integer> seen = new HashMap<>();
        int all = 0;
        for (List<String> questions : topics.values()) {
            for (String q : questions) {
                all++;
                known.addAll(List.of(q.split(" ")));
                parts(q).keySet().forEach(p -> seen.merge(p, 1, Integer::sum));
            }
        }
        int count = all;
        seen.forEach((part, n) -> rare.put(part, Math.log((count + 1.0) / (n + 0.5))));
        topics.forEach((topic, questions) -> questions.forEach(q -> examples.add(new Example(topic, weighted(q)))));
    }

    public Set<String> known() {
        return known;
    }

    /** Every topic once, the nearest first. */
    public List<Match> match(String question) {
        Map<String, Double> asked = weighted(question), best = new LinkedHashMap<>();
        for (Example e : examples) best.merge(e.topic(), like(asked, e.parts()), Math::max);
        return best.entrySet().stream().map(b -> new Match(b.getKey(), b.getValue())).sorted(Comparator.comparingDouble(Match::like).reversed()).toList();
    }

    private Map<String, Double> weighted(String q) {
        Map<String, Double> out = parts(q);
        out.replaceAll((part, n) -> n * rare.getOrDefault(part, Math.log(examples.size() + 2.0)));
        double length = Math.sqrt(out.values().stream().mapToDouble(v -> v * v).sum());
        if (length > 0) out.replaceAll((part, v) -> v / length);
        return out;
    }

    private static Map<String, Double> parts(String q) {
        Map<String, Double> out = new HashMap<>();
        for (String word : q.split(" ")) {
            if (word.isEmpty()) continue;
            out.merge("=" + word, 1.0, Double::max);
            String edged = "<" + word + ">";
            for (int i = 0; i + 3 <= edged.length(); i++) out.merge(edged.substring(i, i + 3), PIECE, Double::max);
        }
        return out;
    }

    private static double like(Map<String, Double> a, Map<String, Double> b) {
        double sum = 0;
        for (var e : a.entrySet()) sum += e.getValue() * b.getOrDefault(e.getKey(), 0.0);
        return sum;
    }
}
