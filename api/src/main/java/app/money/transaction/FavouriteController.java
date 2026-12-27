package app.money.transaction;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

interface Favourites extends JpaRepository<Favourite, Long> {}

@RestController
@RequestMapping("/api/favourites")
class FavouriteController {
    private final Favourites favourites;

    FavouriteController(Favourites favourites) {
        this.favourites = favourites;
    }

    record View(long id, String name, long amountPaise, long categoryId, long accountId) {}

    record Add(@NotBlank(message = "Give the favourite a name, in the note.") @Size(max = 30, message = "Use a shorter name.") String name,
               @Min(value = 1, message = "Type an amount above ₹0.") @Max(value = 100_000_000_000L, message = "This amount is too large.") long amountPaise,
               @NotNull(message = "Choose a category.") Long categoryId, @NotNull(message = "Choose an account.") Long accountId) {}

    @GetMapping
    List<View> list() {
        return favourites.findAll(Sort.by("id")).stream()
                .map(f -> new View(f.getId(), f.getName(), f.getAmount(), f.getCategoryId(), f.getAccountId())).toList();
    }

    @PostMapping
    List<View> add(@Valid @RequestBody Add b) {
        favourites.save(new Favourite(b.name().strip(), b.amountPaise(), b.categoryId(), b.accountId()));
        return list();
    }

    @DeleteMapping("/{id}")
    List<View> remove(@PathVariable long id) {
        favourites.deleteById(id);
        return list();
    }
}
