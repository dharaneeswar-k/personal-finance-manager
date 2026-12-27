package app.money.settings;

import app.money.auth.AppUser;
import app.money.auth.AppUsers;
import app.money.common.IndiaTime;
import app.money.rules.Undiyal;
import app.money.undiyal.DailyLimits;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings")
class SettingsController {
    private final AppUsers users;
    private final DailyLimits limits;
    private final IndiaTime time;

    SettingsController(AppUsers users, DailyLimits limits, IndiaTime time) {
        this.users = users;
        this.limits = limits;
        this.time = time;
    }

    record View(int monthStartDay, boolean overspendUsesUndiyal, Long dailyLimitPaise) {}

    record Change(@Min(value = 1, message = "Choose a day from 1 to 31.") @Max(value = 31, message = "Choose a day from 1 to 31.") Integer monthStartDay,
                  Boolean overspendUsesUndiyal) {}

    @GetMapping
    View view() {
        AppUser user = users.theUser();
        var all = limits.all();
        return new View(user.getMonthStartDay(), user.isOverspendUsesUndiyal(), all.isEmpty() ? null : Undiyal.limitOn(all, time.today()));
    }

    @PatchMapping
    View change(@Valid @RequestBody Change b) {
        AppUser user = users.theUser();
        if (b.monthStartDay() != null) user.setMonthStartDay(b.monthStartDay());
        if (b.overspendUsesUndiyal() != null) user.setOverspendUsesUndiyal(b.overspendUsesUndiyal());
        users.save(user);
        return view();
    }
}
