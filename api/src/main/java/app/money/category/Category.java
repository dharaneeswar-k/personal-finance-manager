package app.money.category;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

@Entity
public class Category {
    public enum Kind { EXPENSE, INCOME }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    @Enumerated(EnumType.STRING)
    private Kind kind;
    private String icon;
    private String colour;
    private boolean countsInDailyLimit = true;
    private int sort;
    private boolean active = true;

    protected Category() {}

    public Category(String name, Kind kind, String icon, String colour, boolean countsInDailyLimit) {
        this.name = name;
        this.kind = kind;
        this.icon = icon;
        this.colour = colour;
        this.countsInDailyLimit = countsInDailyLimit;
        this.sort = 100;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Kind getKind() { return kind; }
    /** One of the eight categories of the approved Home screen. */
    public boolean isStarting() { return kind == Kind.EXPENSE && sort <= 8; }
    public String getIcon() { return icon; }
    public String getColour() { return colour; }
    public boolean isCountsInDailyLimit() { return countsInDailyLimit; }
    public void setCountsInDailyLimit(boolean counts) { this.countsInDailyLimit = counts; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
