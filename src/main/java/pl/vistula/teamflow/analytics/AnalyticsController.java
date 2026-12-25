package pl.vistula.teamflow.analytics;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pl.vistula.teamflow.activity.ActivityLog;
import pl.vistula.teamflow.analytics.AnalyticsService.PlanView;
import pl.vistula.teamflow.analytics.AnalyticsService.Stats;

@RestController
@RequestMapping("/api/projects/{projectId}")
@Tag(name = "4. Analytics")
public class AnalyticsController {

    private final AnalyticsService analytics;

    public AnalyticsController(AnalyticsService analytics) {
        this.analytics = analytics;
    }

    @GetMapping("/stats")
    Stats stats(@PathVariable Long projectId) {
        return analytics.stats(projectId);
    }

    @GetMapping("/plan")
    PlanView plan(@PathVariable Long projectId) {
        return analytics.plan(projectId);
    }

    @GetMapping("/activity")
    List<ActivityLog.Entry> activity(@PathVariable Long projectId) {
        return analytics.activity(projectId);
    }
}
