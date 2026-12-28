package app.money.wake;

import app.money.common.IndiaTime;
import app.money.invest.PriceService;
import app.money.report.NetWorth;
import app.money.sms.SmsInbox;
import app.money.undiyal.UndiyalService;
import java.time.DayOfWeek;
import java.time.LocalDate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** A free server sleeps at night. The nightly jobs it missed run when it wakes up. */
@Component
@ConditionalOnProperty("app.sleeps")
class WakeUp {
    private final SmsInbox inbox;
    private final UndiyalService undiyal;
    private final NetWorth worth;
    private final PriceService prices;
    private final IndiaTime time;

    WakeUp(SmsInbox inbox, UndiyalService undiyal, NetWorth worth, PriceService prices, IndiaTime time) {
        this.inbox = inbox;
        this.undiyal = undiyal;
        this.worth = worth;
        this.prices = prices;
        this.time = time;
    }

    /** Once, a little later, so that the first screen comes first. */
    @Scheduled(initialDelay = 20_000)
    void catchUp() {
        inbox.forgetOldText();
        undiyal.saveDays();
        if (prices.olderThan(lastWorkingDay(time.today()))) prices.refresh();
        worth.saveToday();
    }

    /** Funds have no new price on a Saturday or Sunday. */
    static LocalDate lastWorkingDay(LocalDate today) {
        LocalDate day = today.minusDays(1);
        while (day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY) day = day.minusDays(1);
        return day;
    }
}
