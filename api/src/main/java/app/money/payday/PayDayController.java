package app.money.payday;

import app.money.common.Money;
import app.money.payday.Line.Kind;
import app.money.payday.PayDayService.Source;
import app.money.payday.SplitPlanner.Plan;
import app.money.payday.SplitRules.Rule;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payday")
class PayDayController {
    private final PayDayService service;

    PayDayController(PayDayService service) {
        this.service = service;
    }

    record Start(@NotNull Source source, Long txnId, @Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise, boolean nextDays) {}

    record PartBody(Long id, @NotNull Kind kind, Long ref, @Size(max = 40, message = "Use a shorter name.") String name,
                    @Min(value = 0, message = "A part cannot be below ₹0.") @Max(value = Money.MAX, message = Money.TOO_LARGE) Long amountPaise,
                    @Min(value = 0, message = "Type a percent from 0 to 100.") @Max(value = 100, message = "Type a percent from 0 to 100.") Integer percent) {}

    record Split(@NotNull @Size(max = 60) List<@Valid PartBody> parts) {}

    record Again(Boolean nextDays) {}

    @GetMapping
    PayDayService.View view() {
        return service.view();
    }

    @GetMapping("/split")
    Plan split() {
        return service.split();
    }

    @PutMapping("/split")
    void saveSplit(@Valid @RequestBody Split b) {
        service.saveSplit(b.parts().stream().map(p -> new Rule(p.id(), p.kind(), p.ref(), p.name(), p.amountPaise(), p.percent())).toList());
    }

    @GetMapping("/now")
    Plan now(@RequestParam long amountPaise) {
        return service.fromBalance(Math.clamp(amountPaise, 0, Money.MAX));
    }

    @GetMapping("/past")
    List<PayDayService.Review> past() {
        return service.past();
    }

    @PostMapping("/start")
    void start(@Valid @RequestBody Start b) {
        service.start(b.source(), b.txnId(), b.amountPaise(), b.nextDays());
    }

    @PostMapping("/undo")
    void undo() {
        service.undoStart();
    }

    @PostMapping("/again")
    void again(@RequestBody Again b) {
        service.planAgain(b.nextDays());
    }

    @PostMapping("/stop")
    void stop() {
        service.stop();
    }

    @PostMapping("/parts/{id}/done")
    void done(@PathVariable long id) {
        service.done(id);
    }

    @DeleteMapping("/parts/{id}/done")
    void notDone(@PathVariable long id) {
        service.notDone(id);
    }
}
