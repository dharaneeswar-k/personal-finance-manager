package app.money.coach;

import app.money.coach.Outlook.Sure;
import app.money.common.ApiException;
import app.money.plan.UsualSpending;
import app.money.rules.Ahead;
import app.money.rules.Ahead.Spending;
import app.money.rules.coach.Replay;
import app.money.rules.coach.Replay.Flow;
import app.money.rules.coach.Replay.Past;
import app.money.undiyal.UndiyalService;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Component;

/** One year ahead, as it is now and with something changed. It only counts and saves nothing. */
@Component
class WhatIf {
    private static final int FULL = 100, MOST = 300;

    /**
     * salary: his regular income in percent, 100 is as now and 0 is none. spend: his daily spending in percent. prices: how much everything gets dearer in a year, in percent.
     * emiPaise for months: a new EMI. buyPaise: one big buy today.
     */
    record Ask(Integer salary, Integer spend, Integer prices, Long emiPaise, Integer months, Long buyPaise) {}

    record Step(LocalDate date, long amountPaise) {}
    /** steps: his accounts, today and after each month. lowest: the worst day of the year. emptyOn: the first day with less than nothing. safe: in how many of 100 runs it never goes below zero, null with too few weeks. */
    record Year(List<Step> steps, long endPaise, Step lowest, LocalDate emptyOn, Integer safe) {}
    /** perDayPaise: the usual spending it counts with. weeks: from how many weeks of entries, null when it is his daily limit. now and then are null when nothing is known about his spending. */
    record View(Year now, Year then, long perDayPaise, Integer weeks, long incomePaise, long billsPaise) {}

    private final Outlook outlook;
    private final UsualSpending usual;
    private final UndiyalService undiyal;
    private final app.money.plan.BillService bills;
    private final app.money.loan.LoanBook loans;

    WhatIf(Outlook outlook, UsualSpending usual, UndiyalService undiyal, app.money.plan.BillService bills, app.money.loan.LoanBook loans) {
        this.outlook = outlook;
        this.usual = usual;
        this.undiyal = undiyal;
        this.bills = bills;
        this.loans = loans;
    }

    View view(Story s, Ask a) {
        int salary = between(a.salary(), FULL), spend = between(a.spend(), FULL), prices = between(a.prices(), 0);
        LocalDate today = s.today(), end = today.plusMonths(Ahead.MONTHS);
        long have = outlook.have();
        var u = usual.of(today, undiyal.view().today().limitPaise());
        if (u == null) return new View(null, null, 0, null, 0, 0); // no daily limit and too few entries: there is nothing to count with
        List<Sure> comes = outlook.comes(end), goes = outlook.goes(end);
        List<Flow> then = new ArrayList<>();
        comes.forEach(c -> then.add(new Flow(Outlook.day(today, c.date()), c.amountPaise() * salary / FULL)));
        goes.forEach(g -> then.add(new Flow(Outlook.day(today, g.date()), -dearer(g.amountPaise(), g.kind().equals("BILL") ? prices : 0, Outlook.day(today, g.date())))));
        if (a.buyPaise() != null) then.add(new Flow(0, -a.buyPaise()));
        if (a.emiPaise() != null) for (int m = 1; m <= Math.min(Ahead.MONTHS, a.months() == null ? Ahead.MONTHS : a.months()); m++) then.add(new Flow(Outlook.day(today, today.plusMonths(m)), -a.emiPaise()));
        return new View(year(s, have, Outlook.flows(today, comes, goes), u.spending(), FULL, 0), year(s, have, then, u.spending(), spend, prices),
                u.spending().in(1), u.weeks(), bills.perMonth(true), bills.perMonth(false) + loans.perMonth());
    }

    private static int between(Integer percent, int otherwise) {
        if (percent == null) return otherwise;
        if (percent < 0 || percent > MOST) throw ApiException.bad("INVALID", "Choose between 0% and " + MOST + "%.");
        return percent;
    }

    /** Dearer bit by bit: after half a year, half of it. */
    private static long dearer(long amount, int prices, int day) {
        return prices == 0 ? amount : amount + amount * prices * day / (FULL * 365L);
    }

    private static Year year(Story s, long have, List<Flow> flows, Spending spending, int percent, int prices) {
        LocalDate today = s.today();
        int days = (int) ChronoUnit.DAYS.between(today, today.plusMonths(Ahead.MONTHS)) + 1;
        long[] at = new long[days];
        for (int d = 0; d < days; d++) {
            long used = spending.in(d) * percent / FULL;
            at[d] = have - dearer(used, prices, d / 2); // the days before were cheaper, so half of the rise
        }
        for (Flow f : flows) for (int d = f.day(); d < days; d++) at[d] += f.amount();
        int low = 0, empty = -1;
        for (int d = 0; d < days; d++) {
            if (at[d] < at[low]) low = d;
            if (empty < 0 && at[d] < 0) empty = d;
        }
        List<Step> steps = new ArrayList<>(List.of(new Step(today, at[0])));
        for (int m = 1; m <= Ahead.MONTHS; m++) steps.add(new Step(today.plusMonths(m), at[Outlook.day(today, today.plusMonths(m))]));
        Integer safe = null;
        if (s.ready()) {
            Past past = new Past(Arrays.stream(s.past().spent()).map(p -> dearer(p * percent / FULL, prices, days / 2)).toArray(), s.past().sinceSalary());
            safe = Replay.road(past, s.fit(), have, 0, flows, days, s.sinceSalary(), s.seed()).safe();
        }
        return new Year(steps, at[days - 1], new Step(today.plusDays(low), at[low]), empty < 0 ? null : today.plusDays(empty), safe);
    }
}
