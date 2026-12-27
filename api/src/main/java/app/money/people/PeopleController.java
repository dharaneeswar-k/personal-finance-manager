package app.money.people;

import app.money.common.Money;
import app.money.rules.TxnType;
import app.money.transaction.TxnView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/people")
class PeopleController {
    private final PeopleService people;

    PeopleController(PeopleService people) {
        this.people = people;
    }

    record Person(@NotBlank(message = "Type a name.") @Size(max = 40, message = "Use a shorter name.") String name,
                  @Min(value = -Money.MAX, message = Money.TOO_LARGE) @Max(value = Money.MAX, message = Money.TOO_LARGE) Long openingPaise) {
        long opening() {
            return openingPaise == null ? 0 : openingPaise;
        }
    }

    record Entry(@NotNull(message = "Choose what happened.") TxnType type,
                 @Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise,
                 @NotNull(message = "Choose an account.") Long accountId, LocalDate date, @Size(max = 200, message = "Use a shorter note.") String note,
                 @Size(max = 64) String clientKey) {}

    record Assign(@NotNull Long txnId, @NotNull(message = "Choose what happened.") TxnType type) {}
    record Id(long id) {}

    @GetMapping
    PeopleService.Totals all() {
        return people.all();
    }

    @PostMapping
    Id add(@Valid @RequestBody Person b) {
        return new Id(people.add(b.name(), b.opening()));
    }

    @PutMapping("/{id}")
    void change(@PathVariable long id, @Valid @RequestBody Person b) {
        people.change(id, b.name(), b.opening());
    }

    @DeleteMapping("/{id}")
    void hide(@PathVariable long id) {
        people.hide(id);
    }

    @PostMapping("/{id}/entries")
    TxnView entry(@PathVariable long id, @Valid @RequestBody Entry b) {
        return people.entry(id, b.type(), b.amountPaise(), b.accountId(), b.date(), b.note(), b.clientKey());
    }

    @PostMapping("/{id}/assign")
    void assign(@PathVariable long id, @Valid @RequestBody Assign b) {
        people.assign(b.txnId(), id, b.type());
    }
}
