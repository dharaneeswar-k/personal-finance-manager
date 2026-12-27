package app.money.transaction;

import app.money.common.ApiException;
import app.money.rules.TxnType;
import app.money.transaction.TransactionService.Changes;
import app.money.transaction.TransactionService.NewTxn;
import app.money.transaction.TxnView.PartView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transactions")
class TransactionController {
    private static final long MAX = 100_000_000_000L; // 100 crore rupees
    private static final String TOO_SMALL = "Type an amount above ₹0.";
    private static final String TOO_LARGE = "This amount is too large.";
    private static final String LONG_NOTE = "Use a shorter note.";

    private final TransactionService service;
    private final HistoryService history;

    TransactionController(TransactionService service, HistoryService history) {
        this.service = service;
        this.history = history;
    }

    record Add(@NotNull(message = "Choose expense, income or transfer.") TxnType type,
               @Min(value = 1, message = TOO_SMALL) @Max(value = MAX, message = TOO_LARGE) long amountPaise,
               @NotNull(message = "Choose an account.") Long accountId, Long toAccountId, Long categoryId,
               @Size(max = 200, message = LONG_NOTE) String merchant, @Size(max = 200, message = LONG_NOTE) String note,
               LocalDate date, Long refundOf, @Size(max = 64) String clientKey) {}

    record Change(@Min(value = 1, message = TOO_SMALL) @Max(value = MAX, message = TOO_LARGE) Long amountPaise,
                  Long accountId, Long toAccountId, Long categoryId, @Size(max = 200, message = LONG_NOTE) String note, LocalDate date) {}

    record Split(@NotNull @Size(max = 20) List<PartView> parts) {}

    record Link(Long outId, Long inId, Long id, Long otherAccountId) {}

    @GetMapping
    HistoryService.Page list(@RequestParam(required = false) Long accountId, @RequestParam(required = false) Long categoryId,
                             @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to,
                             @RequestParam(required = false) String direction, @RequestParam(required = false) String q,
                             @RequestParam(required = false) LocalDate before) {
        return history.page(new HistoryService.Filter(accountId, categoryId, from, to, direction, q, before));
    }

    @GetMapping("/to-check")
    List<TxnView> toCheck() {
        return service.toCheck();
    }

    @GetMapping("/{id}")
    TxnView one(@PathVariable long id) {
        return service.one(id);
    }

    @PostMapping
    TxnView add(@Valid @RequestBody Add b) {
        return service.add(new NewTxn(b.type(), b.amountPaise(), b.accountId(), b.toAccountId(), b.categoryId(),
                b.merchant(), b.note(), b.date(), b.refundOf(), b.clientKey()));
    }

    @PatchMapping("/{id}")
    TxnView change(@PathVariable long id, @Valid @RequestBody Change b) {
        return service.change(id, new Changes(b.amountPaise(), b.accountId(), b.toAccountId(), b.categoryId(), b.note(), b.date()));
    }

    @DeleteMapping("/{id}")
    void delete(@PathVariable long id) {
        service.delete(id);
    }

    @PostMapping("/{id}/restore")
    TxnView restore(@PathVariable long id) {
        return service.restore(id);
    }

    @PostMapping("/{id}/split")
    TxnView split(@PathVariable long id, @Valid @RequestBody Split b) {
        return service.split(id, b.parts());
    }

    /** Either two entries (outId, inId), or one entry and the other account (id, otherAccountId). */
    @PostMapping("/link-transfer")
    TxnView link(@RequestBody Link b) {
        if (b.outId() != null && b.inId() != null) return service.linkTransfer(b.outId(), b.inId());
        if (b.id() != null && b.otherAccountId() != null) return service.markAsTransfer(b.id(), b.otherAccountId());
        throw ApiException.bad("INVALID", "Choose the account on the other side.");
    }
}
