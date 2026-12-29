package app.money.rules.coach;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads the file with example questions. */
public final class Topics {
    /** Less alike than this: it says that it does not know, and shows the nearest ones. */
    public static final double SURE = 0.45;

    private Topics() {}

    public static Map<String, List<String>> read(String text) {
        Map<String, List<String>> out = new LinkedHashMap<>();
        List<String> now = null;
        for (String line : text.lines().map(String::strip).toList()) {
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.startsWith("> ")) out.put(line.substring(2), now = new ArrayList<>());
            else if (now != null) now.add(line);
        }
        return out;
    }
}
