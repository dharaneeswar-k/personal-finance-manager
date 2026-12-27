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

    ReportController(ReportService reports) {
        this.reports = reports;
    }

    /** date is any day of the week, month or year he wants. */
    @GetMapping("/api/reports")
    Report report(@RequestParam(defaultValue = "MONTH") ReportPeriod.Kind period, @RequestParam(required = false) LocalDate date) {
        return reports.report(period, date);
    }
}
