package app.money.card;

import app.money.common.Money;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cards")
class CardController {
    private static final String DAY = "Type a day from 1 to 31.";
    private final CardService cards;

    CardController(CardService cards) {
        this.cards = cards;
    }

    record Card(@NotBlank(message = "Give the card a name.") @Size(max = 40, message = "Use a shorter name.") String name,
                @Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long limitPaise,
                @Min(value = 0, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) Long owedPaise,
                @Min(value = 0, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) Long billPaise,
                @Min(value = 1, message = DAY) @Max(value = 31, message = DAY) int statementDay, @Min(value = 1, message = DAY) @Max(value = 31, message = DAY) int dueDay,
                @Min(0) @Max(15) int remindDays, Long fdId) {
        CardService.Edit edit() {
            return new CardService.Edit(name, limitPaise, owedPaise, billPaise, statementDay, dueDay, remindDays, fdId);
        }
    }

    record Pay(@NotNull(message = "Choose an account.") Long accountId,
               @Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise, @Size(max = 64) String clientKey) {}
    record Id(long id) {}

    @GetMapping
    List<CardService.CardView> list() {
        return cards.list();
    }

    @PostMapping
    Id add(@Valid @RequestBody Card b) {
        return new Id(cards.add(b.edit()));
    }

    @PutMapping("/{id}")
    void change(@PathVariable long id, @Valid @RequestBody Card b) {
        cards.change(id, b.edit());
    }

    @PostMapping("/{id}/pay")
    CardService.Paid pay(@PathVariable long id, @Valid @RequestBody Pay b) {
        return cards.pay(id, b.accountId(), b.amountPaise(), b.clientKey());
    }
}
