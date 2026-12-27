package app.money.category;

import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.transaction.Ledger;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/categories")
class CategoryController {
    private final Categories categories;
    private final Ledger ledger;
    private final IndiaTime time;

    CategoryController(Categories categories, Ledger ledger, IndiaTime time) {
        this.categories = categories;
        this.ledger = ledger;
        this.time = time;
    }

    /** uses = how often he used it in the last 90 days, so Add can show his most used first. */
    record CategoryView(long id, String name, Category.Kind kind, String icon, String colour,
                        boolean countsInDailyLimit, boolean active, long uses) {}

    record Add(@NotBlank(message = "Give it a name.") @Size(max = 30, message = "Use a shorter name.") String name,
               @NotNull(message = "Choose expense or income.") Category.Kind kind, Boolean countsInDailyLimit) {}

    record Change(@Size(max = 30, message = "Use a shorter name.") String name, Boolean countsInDailyLimit, Boolean active) {}

    @GetMapping
    List<CategoryView> list() {
        Map<Long, Long> uses = ledger.usesByCategorySince(time.today().minusDays(90));
        return categories.findAllByOrderBySortAscIdAsc().stream()
                .map(c -> new CategoryView(c.getId(), c.getName(), c.getKind(), c.getIcon(), c.getColour(),
                        c.isCountsInDailyLimit(), c.isActive(), uses.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    @PostMapping
    @Transactional
    public List<CategoryView> add(@Valid @RequestBody Add body) {
        checkName(body.name(), body.kind(), null);
        boolean expense = body.kind() == Category.Kind.EXPENSE;
        categories.saveAndFlush(new Category(body.name().strip(), body.kind(), expense ? "other" : "income",
                expense ? "#514E78" : "#0B6B3F", expense && !Boolean.FALSE.equals(body.countsInDailyLimit())));
        return list();
    }

    @PatchMapping("/{id}")
    @Transactional
    public List<CategoryView> change(@PathVariable long id, @Valid @RequestBody Change body) {
        Category category = categories.findById(id).orElseThrow(() -> ApiException.notFound("category"));
        if (body.name() != null && !body.name().isBlank()) {
            checkName(body.name(), category.getKind(), id);
            category.setName(body.name().strip());
        }
        if (body.countsInDailyLimit() != null) category.setCountsInDailyLimit(body.countsInDailyLimit());
        if (body.active() != null) category.setActive(body.active());
        categories.flush();
        return list();
    }

    private void checkName(String name, Category.Kind kind, Long self) {
        boolean taken = categories.findAll().stream()
                .anyMatch(c -> c.getKind() == kind && !c.getId().equals(self) && c.getName().equalsIgnoreCase(name.strip()));
        if (taken) throw ApiException.bad("NAME_TAKEN", "You already have one with this name.");
    }
}
