package app.money.loan;

import app.money.common.ApiException;
import app.money.common.Money;
import app.money.common.Sheets;
import app.money.loan.Loans.Edit;
import app.money.loan.Loans.Kind;
import app.money.rules.LoanPlan.Keep;
import app.money.rules.NoCostEmi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
@RequestMapping("/api/loans")
class LoanController {
    private static final String RATE = "Type a rate from 0 to 60%.", MONTHS = "Type 1 to 480 months.", CHARGE = "Type a charge from 0 to 20%.", DATE = "Choose a date.", ACCOUNT = "Choose an account.";

    private final LoanService service;
    private final LoanView view;
    private final LoanPlanner planner;

    LoanController(LoanService service, LoanView view, LoanPlanner planner) {
        this.service = service;
        this.view = view;
        this.planner = planner;
    }

    record Came(@NotNull(message = ACCOUNT) Long accountId, @Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise) {}

    record Loan(@NotBlank(message = "Give the loan a name.") @Size(max = 40, message = "Use a shorter name.") String name, @NotNull(message = "Choose the kind of loan.") Kind kind,
                @Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise,
                @NotNull(message = RATE) @DecimalMin(value = "0", message = RATE) @DecimalMax(value = "60", message = RATE) BigDecimal rate, boolean floating,
                @Min(value = 1, message = MONTHS) @Max(value = 480, message = MONTHS) int months,
                @Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long emiPaise,
                @NotNull(message = DATE) LocalDate firstDue, @Min(value = 0, message = "Type how many EMIs you paid.") int paidBefore, @NotNull(message = ACCOUNT) Long accountId,
                @Min(value = 0, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long feePaise,
                @DecimalMin(value = "0", message = CHARGE) @DecimalMax(value = "20", message = CHARGE) BigDecimal closeCharge, @Min(0) @Max(15) int remindDays, @Valid Came money) {
        Edit edit() {
            return new Edit(name, kind, amountPaise, rate, floating, months, emiPaise, firstDue, paidBefore, accountId, feePaise, closeCharge, remindDays);
        }
    }

    record Paid(int number, @Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) Long amountPaise, Long txnId) {}
    record Part(@NotNull(message = DATE) LocalDate date, @Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise,
                @Min(value = 0, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long chargePaise, @NotNull(message = "Choose a shorter time or a smaller EMI.") Keep keep, Long accountId) {}
    record Rate(@NotNull(message = DATE) LocalDate date, @NotNull(message = RATE) @DecimalMin(value = "0", message = RATE) @DecimalMax(value = "60", message = RATE) BigDecimal rate, @NotNull(message = "Choose what stays the same.") Keep keep) {}
    record Emi(@Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long emiPaise) {}
    record Left(@NotNull(message = DATE) LocalDate date, @Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise) {}
    record Close(@Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise,
                 @Min(value = 0, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long chargePaise, Long accountId) {}
    record Early(@Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise, boolean everyMonth) {}

    record Ask(@Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise, @Min(value = 1, message = MONTHS) @Max(value = 480, message = MONTHS) int months,
               @DecimalMin(value = "0", message = RATE) @DecimalMax(value = "60", message = RATE) BigDecimal rate, @DecimalMin(value = "0", message = RATE) @DecimalMax(value = "60", message = RATE) BigDecimal flatRate,
               @Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) Long emiPaise, LocalDate firstDue) {}
    record NoCost(@Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long pricePaise, @Min(value = 1, message = "Type 1 to 60 months.") @Max(value = 60, message = "Type 1 to 60 months.") int months,
                  @NotNull(message = RATE) @DecimalMin(value = "0", message = RATE) @DecimalMax(value = "60", message = RATE) BigDecimal rate,
                  @Min(value = 0, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long feePaise, @Min(value = 0, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long lostPaise) {}
    record NoCostView(long emiPaise, long interestPaise, long gstPaise, long feePaise, long feeGstPaise, long lostPaise, long totalPaise, BigDecimal realRate) {}
    record Id(long id) {}

    @GetMapping
    LoanView.All all() {
        return view.all();
    }

    @GetMapping("/{id}")
    LoanView.Detail one(@PathVariable long id) {
        return view.one(id);
    }

    @PostMapping
    Id add(@Valid @RequestBody Loan b) {
        return new Id(service.add(b.edit(), b.money() == null ? null : new LoanService.Money(b.money().accountId(), b.money().amountPaise())));
    }

    @PutMapping("/{id}")
    void change(@PathVariable long id, @Valid @RequestBody Loan b) {
        service.change(id, b.edit());
    }

    @DeleteMapping("/{id}")
    void remove(@PathVariable long id) {
        service.remove(id);
    }

    @PostMapping("/{id}/restore")
    void restore(@PathVariable long id) {
        service.restore(id);
    }

    @PostMapping("/{id}/paid")
    LoanService.Done paid(@PathVariable long id, @Valid @RequestBody Paid b) {
        return service.paid(id, b.number(), b.amountPaise(), b.txnId());
    }

    @PostMapping("/{id}/undo")
    void undoPaid(@PathVariable long id) {
        service.undoPaid(id);
    }

    @PostMapping("/{id}/part")
    LoanService.Done part(@PathVariable long id, @Valid @RequestBody Part b) {
        return service.part(id, b.date(), b.amountPaise(), b.chargePaise(), b.keep(), b.accountId());
    }

    @PostMapping("/{id}/rate")
    LoanService.Done rate(@PathVariable long id, @Valid @RequestBody Rate b) {
        return service.rate(id, b.date(), b.rate(), b.keep());
    }

    @PostMapping("/{id}/emi")
    LoanService.Done emi(@PathVariable long id, @Valid @RequestBody Emi b) {
        return service.emi(id, b.emiPaise());
    }

    @PostMapping("/{id}/left")
    LoanService.Done left(@PathVariable long id, @Valid @RequestBody Left b) {
        return service.left(id, b.date(), b.amountPaise());
    }

    @PostMapping("/{id}/close")
    LoanService.Done close(@PathVariable long id, @Valid @RequestBody Close b) {
        return service.close(id, b.amountPaise(), b.chargePaise(), b.accountId());
    }

    @DeleteMapping("/{id}/changes/{change}")
    void undoChange(@PathVariable long id, @PathVariable long change) {
        service.undoChange(id, change);
    }

    @PostMapping("/{id}/early")
    LoanPlanner.Early early(@PathVariable long id, @Valid @RequestBody Early b) {
        return planner.early(id, b.amountPaise(), b.everyMonth());
    }

    @GetMapping("/{id}/table.xlsx")
    ResponseEntity<byte[]> table(@PathVariable long id) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("emi-table.xlsx").build().toString()).body(Sheets.toExcel("EMI table", view.rows(id)));
    }

    /** The EMI calculator. POST because it has a body; nothing is saved. */
    @PostMapping("/sum")
    LoanPlanner.Sum sum(@Valid @RequestBody Ask b) {
        if (b.rate() == null && b.flatRate() == null && b.emiPaise() == null) throw ApiException.bad("INVALID", "Type the rate or the EMI.");
        return planner.sum(new LoanPlanner.Ask(b.amountPaise(), b.months(), b.rate(), b.flatRate(), b.emiPaise(), b.firstDue()));
    }

    @PostMapping("/no-cost")
    NoCostView noCost(@Valid @RequestBody NoCost b) {
        NoCostEmi.Cost c = planner.noCost(b.pricePaise(), b.months(), b.rate(), b.feePaise(), b.lostPaise());
        return new NoCostView(c.emi(), c.interest(), c.gst(), c.fee(), c.feeGst(), c.lostDiscount(), c.total(), c.realRate());
    }

    @GetMapping("/order")
    LoanPlanner.Order order(@RequestParam @Min(0) @Max(value = Money.MAX, message = Money.TOO_LARGE) long extraPaise) {
        return planner.order(extraPaise);
    }
}
