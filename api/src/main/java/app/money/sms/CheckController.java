package app.money.sms;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CheckController {
    private final CheckService checks;
    private final SmsInbox inbox;

    CheckController(CheckService checks, SmsInbox inbox) {
        this.checks = checks;
        this.inbox = inbox;
    }

    record Answer(@NotNull(message = "Choose what this was for.") Long categoryId, Boolean refund, Boolean always) {}

    @GetMapping("/api/transactions/to-check")
    CheckService.ToCheck list() {
        return checks.list();
    }

    @PostMapping("/api/transactions/{id}/answer")
    void answer(@PathVariable long id, @Valid @RequestBody Answer b) {
        checks.answer(id, b.categoryId(), Boolean.TRUE.equals(b.refund()), Boolean.TRUE.equals(b.always()));
    }

    @PostMapping("/api/transactions/{id}/same-as/{typedId}")
    void sameAs(@PathVariable long id, @PathVariable long typedId) {
        checks.sameAs(id, typedId);
    }

    @PostMapping("/api/sms/messages/{id}/done")
    void done(@PathVariable long id) {
        inbox.done(id);
    }
}
