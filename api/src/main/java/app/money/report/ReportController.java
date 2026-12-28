package app.money.report;

import app.money.report.ReportService.Report;
import app.money.rules.ReportPeriod;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ReportController {
    private final ReportService reports;
    private final NetWorth netWorth;
    private final YearAhead ahead;

    ReportController(ReportService reports, NetWorth netWorth, YearAhead ahead) {
        this.reports = reports;
        this.netWorth = netWorth;
        this.ahead = ahead;
    }

    /** date is any day of the week, month or year he wants. */
    @GetMapping("/api/reports")
    Report report(@RequestParam(defaultValue = "MONTH") ReportPeriod.Kind period, @RequestParam(required = false) LocalDate date) {
        return reports.report(period, date);
    }

    @GetMapping("/api/net-worth")
    NetWorth.View netWorth() {
        return netWorth.view();
    }

    @GetMapping("/api/net-worth/year")
    YearAhead.View yearAhead() {
        return ahead.view();
    }
}
