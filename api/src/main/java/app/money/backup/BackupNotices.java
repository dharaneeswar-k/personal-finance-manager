package app.money.backup;

import app.money.common.IndiaTime;
import app.money.notice.NoticeSource;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** His data can only be lost in silence. So this speaks up: a free database that will be deleted, a nightly backup that stopped, or no backup at all. */
@Component
class BackupNotices implements NoticeSource {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH);
    private static final List<Integer> DAYS_BEFORE = List.of(0, 1, 3, 7, 14, 21);
    private static final int WORTH_KEEPING = 20, OLD_AFTER_DAYS = 30, NIGHTLY_LATE_DAYS = 3;
    private static final String LINK = "/settings/backup";
    private final BackupService backups;

    BackupNotices(BackupService backups) {
        this.backups = backups;
    }

    @Override
    public List<Draft> drafts(LocalDate today) {
        BackupService.View v = backups.view();
        List<Draft> out = new ArrayList<>();
        LocalDate ends = v.databaseEndsOn();
        if (ends != null && !today.isAfter(ends)) {
            long left = ChronoUnit.DAYS.between(today, ends);
            DAYS_BEFORE.stream().filter(d -> left <= d).findFirst().ifPresent(d -> out.add(new Draft("db-end:" + ends + ":" + d,
                    left == 0 ? "Your free database is deleted today" : "Your free database is deleted on " + ends.format(DAY),
                    "Make a backup and move to a database that stays. It takes about 10 minutes.", "/settings/backup/move")));
        }
        if (v.nightlySince() != null) {
            Instant last = v.lastNightly() == null || v.lastNightly().at().isBefore(v.nightlySince()) ? v.nightlySince() : v.lastNightly().at();
            LocalDate day = IndiaTime.dayOf(last);
            if (ChronoUnit.DAYS.between(day, today) >= NIGHTLY_LATE_DAYS) {
                out.add(new Draft("backup-late:" + day, "The nightly backup stopped", "The last one came on " + day.format(DAY) + ". Look at the script in your Google account.", LINK));
            }
        } else if (v.entries() >= WORTH_KEEPING && (v.last() == null || ChronoUnit.DAYS.between(IndiaTime.dayOf(v.last().at()), today) >= OLD_AFTER_DAYS)) {
            out.add(new Draft("backup-old:" + YearMonth.from(today), v.last() == null ? "You have no backup yet" : "Your last backup is a month old",
                    "Save one now. It takes a minute, and brings everything back if the server is lost.", LINK));
        }
        return out;
    }
}
