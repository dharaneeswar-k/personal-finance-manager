package app.money.transaction;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** One tap saves it, such as "Tea ₹15". */
@Entity
class Favourite {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private long amount;
    private Long categoryId;
    private Long accountId;

    protected Favourite() {}

    Favourite(String name, long amount, long categoryId, long accountId) {
        this.name = name;
        this.amount = amount;
        this.categoryId = categoryId;
        this.accountId = accountId;
    }

    Long getId() { return id; }
    String getName() { return name; }
    long getAmount() { return amount; }
    Long getCategoryId() { return categoryId; }
    Long getAccountId() { return accountId; }
}
