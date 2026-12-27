package app.money.notice;

import java.time.LocalDate;
import java.util.List;

/** Anything that may have something to tell him. The same key is told only once. */
public interface NoticeSource {
    record Draft(String key, String title, String body, String link) {}

    List<Draft> drafts(LocalDate today);
}
