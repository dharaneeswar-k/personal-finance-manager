package app.money.undiyal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class UndiyalController {
    private final UndiyalService service;

    UndiyalController(UndiyalService service) {
        this.service = service;
    }

    record Move(@Min(value = 1, message = "Type an amount above ₹0.") long amountPaise, Long accountId) {}

    record Moved(long id) {}

    record Limit(@Min(value = 0, message = "The limit cannot be below ₹0.")
                 @Max(value = 1_000_000_000L, message = "This limit is too large.") long amountPaise) {}

    @GetMapping("/undiyal")
    UndiyalService.View view() {
        return service.view();
    }

    @PostMapping("/undiyal/moves")
    Moved move(@Valid @RequestBody Move b) {
        return new Moved(service.moveOut(b.amountPaise(), b.accountId()));
    }

    @DeleteMapping("/undiyal/moves/{id}")
    void undo(@PathVariable long id) {
        service.undoMove(id);
    }

    @PutMapping("/daily-limit")
    void limit(@Valid @RequestBody Limit b) {
        service.setLimit(b.amountPaise());
    }
}
