package app.money.auth;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.LocalDate;

@Entity
public class AppUser {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String username;
    private String passwordHash;
    private String hostPasswordHash;
    private String displayName;
    private int monthStartDay = 1;
    private boolean overspendUsesUndiyal = true;
    private LocalDate undiyalStart;

    protected AppUser() {}

    public AppUser(String username, String passwordHash, String displayName) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
    }

    public String getUsername() { return username; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    /** What the host's settings said last time. */
    String getHostPasswordHash() { return hostPasswordHash; }
    void setHostPasswordHash(String hash) { this.hostPasswordHash = hash; }
    public String getDisplayName() { return displayName; }
    public int getMonthStartDay() { return monthStartDay; }
    public void setMonthStartDay(int day) { this.monthStartDay = day; }
    public boolean isOverspendUsesUndiyal() { return overspendUsesUndiyal; }
    public void setOverspendUsesUndiyal(boolean on) { this.overspendUsesUndiyal = on; }
    public LocalDate getUndiyalStart() { return undiyalStart; }
    public void setUndiyalStart(LocalDate start) { this.undiyalStart = start; }
}
