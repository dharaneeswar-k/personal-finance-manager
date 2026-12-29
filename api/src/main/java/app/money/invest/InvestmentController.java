package app.money.invest;

import app.money.common.ApiException;
import app.money.common.Money;
import app.money.invest.Holdings.Buy;
import app.money.invest.Holdings.Sip;
import app.money.invest.Holdings.Type;
import app.money.rules.FdMath;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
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
class InvestmentController {
    private static final String RATE = "Type a rate from 0 to 20.", MONTHS = "Type 1 to 120 months.", COUNT = "Type how many, above 0.", PRICE = "Type a price above ₹0.";
    private final Holdings holdings;
    private final InvestmentView views;
    private final FundMonths months;
    private final PriceService prices;

    InvestmentController(Holdings holdings, InvestmentView views, PriceService prices, FundMonths months) {
        this.months = months;
        this.holdings = holdings;
        this.views = views;
        this.prices = prices;
    }

    /** A bank that is not in the app yet. balancePaise: what is in it now, null when he does not know. */
    record NewBank(@NotBlank(message = "Type the bank's name.") @Size(max = 40, message = "Use a shorter name.") String name,
                   @Min(value = 0, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) Long balancePaise) {}

    /** Either one of his accounts, or a new bank. */
    record AddFd(Long accountId, @Valid NewBank newBank,
                 @Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise,
                 @NotNull(message = RATE) @DecimalMin(value = "0", message = RATE) @DecimalMax(value = "20", message = RATE) @Digits(integer = 2, fraction = 3, message = RATE) BigDecimal rate,
                 @Min(value = 1, message = MONTHS) @Max(value = 120, message = MONTHS) int months, @NotNull(message = "Choose a date.") LocalDate startDate, Boolean remind) {}

    record Preview(long maturityPaise, long interestPaise, LocalDate maturityDate) {}
    record ChangeFd(@Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) Long bankMaturityPaise, Boolean interestPaidOut, Boolean remind) {}
    record Close(@Min(value = 0, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long receivedPaise,
                 @NotNull(message = "Choose a date.") LocalDate date, @NotNull(message = "Choose an account.") Long accountId) {}
    record Renew(@Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise,
                 @NotNull(message = RATE) @DecimalMin(value = "0", message = RATE) @DecimalMax(value = "20", message = RATE) BigDecimal rate,
                 @Min(value = 1, message = MONTHS) @Max(value = 120, message = MONTHS) int months) {}

    record BuyBody(@NotNull(message = COUNT) @DecimalMin(value = "0.0001", message = COUNT) @Digits(integer = 12, fraction = 4, message = COUNT) BigDecimal quantity,
                   @Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long costPaise,
                   @NotNull(message = "Choose a date.") LocalDate date, @NotNull(message = "Choose an account.") Long accountId) {
        Buy buy() {
            return new Buy(quantity, costPaise, date, accountId);
        }
    }

    record SipBody(@Min(value = 1, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long amountPaise,
                   @Min(value = 1, message = "Choose a day from 1 to 31.") @Max(value = 31, message = "Choose a day from 1 to 31.") int day,
                   @NotNull(message = "Choose an account.") Long accountId, @NotNull(message = "Choose a date.") LocalDate nextDue) {
        Sip sip() {
            return new Sip(amountPaise, day, accountId, nextDue);
        }
    }

    record AddHolding(@NotNull Type type, @NotBlank(message = "Give it a name.") @Size(max = 200, message = "Use a shorter name.") String name, @Size(max = 30) String code,
                      @Min(1) @Max(24) Integer purity, @Valid BuyBody buy, @Valid SipBody sip,
                      @DecimalMin(value = "0.0001", message = PRICE) @Digits(integer = 12, fraction = 4, message = PRICE) BigDecimal priceToday) {}

    record Sell(@NotNull(message = COUNT) @DecimalMin(value = "0.0001", message = COUNT) @Digits(integer = 12, fraction = 4, message = COUNT) BigDecimal quantity,
                @Min(value = 0, message = Money.TOO_SMALL) @Max(value = Money.MAX, message = Money.TOO_LARGE) long receivedPaise,
                @NotNull(message = "Choose a date.") LocalDate date, @NotNull(message = "Choose an account.") Long accountId) {}
    record Quantity(@NotNull(message = COUNT) @DecimalMin(value = "0.0001", message = COUNT) @Digits(integer = 12, fraction = 4, message = COUNT) BigDecimal quantity) {}
    record Price(@NotNull(message = PRICE) @DecimalMin(value = "0.0001", message = PRICE) @Digits(integer = 12, fraction = 4, message = PRICE) BigDecimal price) {}
    record SipDone(@NotNull LocalDate due, @DecimalMin(value = "0.0001", message = COUNT) @Digits(integer = 12, fraction = 4, message = COUNT) BigDecimal units) {}
    record Right(boolean right) {}
    record Id(long id) {}
    record Profit(long profitPaise) {}

    @GetMapping("/investments")
    InvestmentView.Overview overview() {
        return views.overview();
    }

    @PostMapping("/investments/fd/preview")
    Preview preview(@Valid @RequestBody AddFd b) {
        long maturity = FdMath.maturity(b.amountPaise(), b.rate(), b.months());
        return new Preview(maturity, maturity - b.amountPaise(), FdMath.maturityDate(b.startDate(), b.months()));
    }

    @PostMapping("/investments/fd")
    Holdings.AddedFd addFd(@Valid @RequestBody AddFd b) {
        boolean remind = !Boolean.FALSE.equals(b.remind());
        if (b.newBank() != null) return holdings.addFdInBank(b.newBank().name(), b.newBank().balancePaise(), b.amountPaise(), b.rate(), b.months(), b.startDate(), remind);
        if (b.accountId() == null) throw ApiException.bad("INVALID", "Choose a bank.");
        return new Holdings.AddedFd(holdings.addFd(b.accountId(), b.amountPaise(), b.rate(), b.months(), b.startDate(), remind), null);
    }

    @GetMapping("/investments/fd/{id}")
    InvestmentView.FdView fd(@PathVariable long id) {
        return views.fd(id);
    }

    @PutMapping("/investments/fd/{id}")
    void changeFd(@PathVariable long id, @Valid @RequestBody ChangeFd b) {
        holdings.changeFd(id, b.bankMaturityPaise(), Boolean.TRUE.equals(b.interestPaidOut()), !Boolean.FALSE.equals(b.remind()));
    }

    @PostMapping("/investments/fd/{id}/close")
    void closeFd(@PathVariable long id, @Valid @RequestBody Close b) {
        holdings.closeFd(id, b.receivedPaise(), b.date(), b.accountId());
    }

    @PostMapping("/investments/fd/{id}/renew")
    Id renewFd(@PathVariable long id, @Valid @RequestBody Renew b) {
        return new Id(holdings.renewFd(id, b.amountPaise(), b.rate(), b.months()));
    }

    @PostMapping("/investments")
    Id add(@Valid @RequestBody AddHolding b) {
        if (b.type() == Type.FD || b.type() == Type.GOLD && b.purity() == null) throw ApiException.bad("INVALID", "Choose the purity.");
        return new Id(holdings.add(b.type(), b.name(), b.code(), b.purity(), b.buy() == null ? null : b.buy().buy(), b.sip() == null ? null : b.sip().sip(), b.priceToday()));
    }

    @GetMapping("/investments/sips")
    InvestmentView.Sips sips() {
        return views.sips();
    }

    @GetMapping("/investments/{id}")
    InvestmentView.Detail detail(@PathVariable long id) {
        return views.detail(id);
    }

    @GetMapping("/investments/{id}/past")
    FundMonths.Past past(@PathVariable long id) {
        return months.past(id);
    }

    @DeleteMapping("/investments/{id}")
    void remove(@PathVariable long id) {
        holdings.remove(id);
    }

    @PostMapping("/investments/{id}/restore")
    void restore(@PathVariable long id) {
        holdings.restore(id);
    }

    @PostMapping("/investments/{id}/buy")
    void buy(@PathVariable long id, @Valid @RequestBody BuyBody b) {
        holdings.buyMore(id, b.buy());
    }

    @PostMapping("/investments/{id}/sell")
    Profit sell(@PathVariable long id, @Valid @RequestBody Sell b) {
        return new Profit(holdings.sell(id, b.quantity(), b.receivedPaise(), b.date(), b.accountId()));
    }

    @PutMapping("/investments/{id}/quantity")
    void quantity(@PathVariable long id, @Valid @RequestBody Quantity b) {
        holdings.changeQuantity(id, b.quantity());
    }

    @PutMapping("/investments/{id}/price")
    void price(@PathVariable long id, @Valid @RequestBody Price b) {
        holdings.typePrice(id, b.price());
    }

    @PutMapping("/investments/{id}/sip")
    void sip(@PathVariable long id, @Valid @RequestBody SipBody b) {
        holdings.setSip(id, b.sip());
    }

    @DeleteMapping("/investments/{id}/sip")
    void stopSip(@PathVariable long id) {
        holdings.stopSip(id);
    }

    @PostMapping("/investments/{id}/sip/done")
    void sipDone(@PathVariable long id, @Valid @RequestBody SipDone b) {
        holdings.sipDone(id, b.due(), b.units());
    }

    @GetMapping("/funds/search")
    List<PriceService.Scheme> search(@RequestParam @Size(max = 100) String q) {
        return prices.search(q);
    }

    @PostMapping("/prices/refresh")
    PriceService.Fetched refresh() {
        return prices.refresh();
    }

    @PostMapping("/prices/{id}/answer")
    void answer(@PathVariable long id, @RequestBody Right b) {
        prices.answer(id, b.right());
    }
}
