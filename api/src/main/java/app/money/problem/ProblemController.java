package app.money.problem;

import app.money.common.IndiaTime;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** A screen that broke on his phone tells it here, so that it can be found in the log. Only the kind, the page and the place in the code: never a message, which could hold an amount. */
@RestController
class ProblemController {
    private static final Logger log = LoggerFactory.getLogger(ProblemController.class);
    private static final int PER_HOUR = 30;
    private final IndiaTime time;
    private final Deque<Instant> told = new ArrayDeque<>();

    ProblemController(IndiaTime time) {
        this.time = time;
    }

    record Problem(String kind, String page, String at) {}

    @PostMapping("/api/problems")
    void problem(@RequestBody Problem p) {
        if (allowed()) log.error("A screen broke: {} on {} at {}", clean(p.kind()), clean(p.page()).replaceAll("\\d+", "N"), clean(p.at()));
    }

    /** One short word-like piece: no spaces and no line breaks, so nothing he typed and no false log line gets in. */
    static String clean(String text) {
        String t = text == null ? "" : text.replaceAll("[^A-Za-z0-9/._:-]", "");
        return t.isEmpty() ? "?" : t.substring(0, Math.min(120, t.length()));
    }

    private synchronized boolean allowed() {
        Instant now = time.now();
        while (!told.isEmpty() && !told.peekFirst().isAfter(now.minusSeconds(3600))) told.removeFirst();
        if (told.size() >= PER_HOUR) return false;
        told.addLast(now);
        return true;
    }
}
