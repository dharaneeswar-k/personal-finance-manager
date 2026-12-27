package app.money.insight;

import app.money.insight.InsightService.Forecast;
import app.money.insight.InsightService.Learning;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/insights")
class InsightController {
    private final InsightService insights;

    InsightController(InsightService insights) {
        this.insights = insights;
    }

    @GetMapping("/forecast")
    Forecast forecast() {
        return insights.forecast();
    }

    @GetMapping("/learning")
    Learning learning() {
        return insights.learning();
    }
}
