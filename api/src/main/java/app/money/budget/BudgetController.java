package app.money.budget;

import app.money.budget.BudgetService.BudgetView;
import app.money.common.Money;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/budgets")
class BudgetController {
    private final BudgetService service;

    BudgetController(BudgetService service) {
        this.service = service;
    }

    record Limit(@Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise) {}

    record Add(@NotBlank(message = "Give it a name.") @Size(max = 30, message = "Use a shorter name.") String name,
               @NotNull(message = "Choose a picture.") String icon,
               @Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise,
               Boolean countsInDailyLimit) {}

    record Added(long categoryId) {}

    @GetMapping
    List<BudgetView> list() {
        return service.thisMonth();
    }

    @PostMapping
    Added add(@Valid @RequestBody Add b) {
        return new Added(service.add(b.name(), b.icon(), b.amountPaise(), !Boolean.FALSE.equals(b.countsInDailyLimit())));
    }

    @PutMapping("/{categoryId}")
    void set(@PathVariable long categoryId, @Valid @RequestBody Limit b) {
        service.set(categoryId, b.amountPaise());
    }

    @DeleteMapping("/{categoryId}")
    void remove(@PathVariable long categoryId) {
        service.set(categoryId, 0);
    }
}
