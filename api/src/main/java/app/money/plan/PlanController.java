package app.money.plan;

import app.money.common.Money;
import app.money.rules.Repeat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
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
@RequestMapping("/api")
class PlanController {
    private static final String NAME = "Give it a name.", SHORTER = "Use a shorter name.", DATE = "Choose a date.";
    private final BillService bills;
    private final GoalService goals;
    private final AffordService afford;
    private final EmiCheckService emiCheck;

    PlanController(BillService bills, GoalService goals, AffordService afford, EmiCheckService emiCheck) {
        this.afford = afford;
        this.emiCheck = emiCheck;
        this.bills = bills;
        this.goals = goals;
    }

    record Bill(@NotBlank(message = NAME) @Size(max = 40, message = SHORTER) String name,
                @Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise,
                @NotNull(message = "Choose a category.") Long categoryId, @NotNull(message = "Choose an account.") Long accountId,
                @NotNull(message = "Choose how often it comes.") Repeat repeats, @NotNull(message = DATE) LocalDate nextDue,
                @Min(0) @Max(30) int remindDays) {
        BillService.Edit edit() {
            return new BillService.Edit(name, amountPaise, categoryId, accountId, repeats, nextDue, remindDays);
        }
    }

    record Paid(@NotNull LocalDate due, @Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) Long amountPaise, Long txnId) {}

    record Goal(@NotBlank(message = NAME) @Size(max = 40, message = SHORTER) String name,
                @Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long targetPaise,
                @NotNull(message = DATE) LocalDate targetDate, Boolean emergency) {}

    record Save(@Min(-Money.MAX) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise) {}

    record Cost(@NotBlank(message = NAME) @Size(max = 40, message = SHORTER) String name,
                @Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise,
                @NotNull(message = DATE) LocalDate dueOn, Boolean done) {}

    record Id(long id) {}

    @GetMapping("/bills")
    List<BillService.BillView> bills() {
        return bills.list();
    }

    @PostMapping("/bills")
    Id addBill(@Valid @RequestBody Bill b) {
        return new Id(bills.add(b.edit()));
    }

    @PutMapping("/bills/{id}")
    void changeBill(@PathVariable long id, @Valid @RequestBody Bill b) {
        bills.change(id, b.edit());
    }

    @DeleteMapping("/bills/{id}")
    void removeBill(@PathVariable long id) {
        bills.remove(id);
    }

    @PostMapping("/bills/{id}/restore")
    void restoreBill(@PathVariable long id) {
        bills.restore(id);
    }

    @PostMapping("/bills/{id}/paid")
    void paid(@PathVariable long id, @Valid @RequestBody Paid b) {
        bills.paid(id, b.due(), b.amountPaise(), b.txnId());
    }

    @PostMapping("/bills/{id}/skip")
    void skip(@PathVariable long id, @Valid @RequestBody Paid b) {
        bills.skip(id, b.due());
    }

    @PostMapping("/bills/{id}/undo")
    void undo(@PathVariable long id) {
        bills.undo(id);
    }

    @GetMapping("/goals")
    List<GoalService.GoalView> goals() {
        return goals.goals();
    }

    @PostMapping("/goals")
    void addGoal(@Valid @RequestBody Goal b) {
        goals.add(b.name(), b.targetPaise(), b.targetDate(), Boolean.TRUE.equals(b.emergency()));
    }

    @PutMapping("/goals/{id}")
    void changeGoal(@PathVariable long id, @Valid @RequestBody Goal b) {
        goals.change(id, b.name(), b.targetPaise(), b.targetDate(), Boolean.TRUE.equals(b.emergency()));
    }

    @DeleteMapping("/goals/{id}")
    void removeGoal(@PathVariable long id) {
        goals.remove(id);
    }

    @PostMapping("/goals/{id}/entries")
    Id save(@PathVariable long id, @Valid @RequestBody Save b) {
        if (b.amountPaise() == 0) throw app.money.common.ApiException.bad("INVALID", Money.TOO_SMALL);
        return new Id(goals.save(id, b.amountPaise()));
    }

    @DeleteMapping("/goals/{id}/entries/{entryId}")
    void removeEntry(@PathVariable long id, @PathVariable long entryId) {
        goals.removeEntry(id, entryId);
    }

    @GetMapping("/year")
    GoalService.Year year() {
        return goals.year();
    }

    @PostMapping("/year")
    void addCost(@Valid @RequestBody Cost b) {
        goals.addCost(b.name(), b.amountPaise(), b.dueOn());
    }

    @PutMapping("/year/{id}")
    void changeCost(@PathVariable long id, @Valid @RequestBody Cost b) {
        goals.changeCost(id, b.name(), b.amountPaise(), b.dueOn(), Boolean.TRUE.equals(b.done()));
    }

    @DeleteMapping("/year/{id}")
    void removeCost(@PathVariable long id) {
        goals.removeCost(id);
    }

    @GetMapping("/afford")
    AffordService.View afford() {
        return afford.view();
    }

    @GetMapping("/emi-check")
    EmiCheckService.View emiCheck(@RequestParam @Min(0) @Max(value = Money.MAX, message = Money.TOO_LARGE) long emiPaise,
                                  @RequestParam(defaultValue = "0") @Min(0) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise) {
        return emiCheck.check(emiPaise, amountPaise);
    }
}
