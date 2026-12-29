package app.money.rules.coach;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * One payment he made, as the coach sees it. amount: after refunds. daily: its category counts in the daily limit.
 * bill: it was one of his bills or EMIs, so it is not a habit he can change. at: the time in India.
 */
public record Paid(long id, LocalDate date, LocalTime at, String shop, Long category, long amount, boolean daily, boolean bill) {}
