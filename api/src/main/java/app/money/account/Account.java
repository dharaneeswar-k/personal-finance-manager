package app.money.account;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import java.time.LocalDate;

@Entity
public class Account {
    public enum Type { BANK, CASH, CARD, WALLET, INVESTMENT }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    @Enumerated(EnumType.STRING)
    private Type type;
    private String bankCode;
    private String last4;
    private Long bankBalance;
    private Instant bankBalanceAt;
    private long openingBalance;
    private LocalDate openingDate;
    private int sort;
    private boolean active = true;

    protected Account() {}

    public Account(String name, Type type, int sort) {
        this.name = name;
        this.type = type;
        this.sort = sort;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Type getType() { return type; }
    public String getBankCode() { return bankCode; }
    public String getLast4() { return last4; }
    public void setLast4(String digits) { this.last4 = digits; }
    public Long getBankBalance() { return bankBalance; }
    public Instant getBankBalanceAt() { return bankBalanceAt; }

    /** The balance in the newest bank message. A late, older message does not replace it. */
    public void bankSays(Long balance, Instant at) {
        if (balance == null || bankBalanceAt != null && at.isBefore(bankBalanceAt)) return;
        bankBalance = balance;
        bankBalanceAt = at;
    }

    public long getOpeningBalance() { return openingBalance; }
    public void setOpening(long balance, LocalDate date) { this.openingBalance = balance; this.openingDate = date; }
    public LocalDate getOpeningDate() { return openingDate; }
    public int getSort() { return sort; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    /** "Cash" reads as "cash" inside a line such as "Today, cash". */
    public String inSentence() {
        return type == Type.CASH ? name.toLowerCase() : name;
    }
}
