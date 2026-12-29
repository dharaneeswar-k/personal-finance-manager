package app.money.account;

import app.money.account.AccountService.AccountView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/accounts")
class AccountController {
    private static final long MAX = 100_000_000_000L;
    private final AccountService service;

    AccountController(AccountService service) {
        this.service = service;
    }

    record Add(@NotBlank(message = "Give the account a name.") @Size(max = 40, message = "Use a shorter name.") String name,
               @NotNull(message = "Choose the kind of account.") Account.Type type,
               @Min(value = -MAX, message = "This amount is too large.") @Max(value = MAX, message = "This amount is too large.") long openingBalancePaise) {}

    record Change(@Size(max = 40, message = "Use a shorter name.") String name,
                  @Min(value = -MAX, message = "This amount is too large.") @Max(value = MAX, message = "This amount is too large.") Long openingBalancePaise,
                  @Min(value = -MAX, message = "This amount is too large.") @Max(value = MAX, message = "This amount is too large.") Long balancePaise,
                  Boolean active, @Pattern(regexp = "|\\d{3,6}", message = "Type 3 to 6 digits, or leave it empty.") String lastDigits) {}

    @GetMapping
    List<AccountView> list() {
        return service.list();
    }

    @PostMapping
    List<AccountView> add(@Valid @RequestBody Add body) {
        service.add(body.name(), body.type(), body.openingBalancePaise());
        return service.list();
    }

    @PatchMapping("/{id}")
    List<AccountView> change(@PathVariable long id, @Valid @RequestBody Change body) {
        service.change(id, body.name(), body.openingBalancePaise(), body.active(), body.lastDigits());
        if (body.balancePaise() != null) service.holds(id, body.balancePaise());
        return service.list();
    }
}
