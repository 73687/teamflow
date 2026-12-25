package pl.vistula.teamflow.analytics;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import pl.vistula.teamflow.activity.ActivityLog;
import pl.vistula.teamflow.analytics.AnalyticsRepository.PlanTask;
import pl.vistula.teamflow.analytics.AnalyticsRepository.Summary;
import pl.vistula.teamflow.analytics.AnalyticsRepository.Week;
import pl.vistula.teamflow.analytics.AnalyticsRepository.Workload;
import pl.vistula.teamflow.project.ProjectAccess;
import pl.vistula.teamflow.project.Role;
import pl.vistula.teamflow.task.DependencyRepository;
import pl.vistula.teamflow.task.TaskStatus;

/** REPEATABLE_READ: all queries of one report see the same moment, even if somebody edits tasks meanwhile. */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class AnalyticsService {

    public record Stats(Summary summary, List<Workload> workload, List<Week> weeks) {
    }

    public record PlanRow(Long id, String title, TaskStatus status, String assigneeName, int hours,
            int earliestStart, int earliestFinish, int slack, boolean critical) {
    }

    public record PlanView(int totalHours, List<PlanRow> rows) {
    }

    private final AnalyticsRepository analytics;
    private final DependencyRepository dependencies;
    private final ActivityLog activity;
    private final ProjectAccess access;

    public AnalyticsService(AnalyticsRepository analytics, DependencyRepository dependencies,
            ActivityLog activity, ProjectAccess access) {
        this.analytics = analytics;
        this.dependencies = dependencies;
        this.activity = activity;
        this.access = access;
    }

    public Stats stats(Long projectId) {
        access.require(projectId, Role.VIEWER);
        return new Stats(analytics.summary(projectId), analytics.workload(projectId), analytics.weeks(projectId));
    }

    public PlanView plan(Long projectId) {
        access.require(projectId, Role.VIEWER);
        List<PlanTask> tasks = analytics.planTasks(projectId);
        Map<Long, PlanTask> byId = tasks.stream().collect(Collectors.toMap(PlanTask::id, Function.identity()));
        ExecutionPlanner.Plan plan = ExecutionPlanner.plan(
                tasks.stream().map(t -> new ExecutionPlanner.Input(t.id(), remainingHours(t))).toList(),
                dependencies.edges(projectId));
        List<PlanRow> rows = plan.steps().stream()
                .filter(step -> byId.get(step.id()).status() != TaskStatus.DONE)
                .map(step -> {
                    PlanTask task = byId.get(step.id());
                    return new PlanRow(task.id(), task.title(), task.status(), task.assigneeName(),
                            task.estimateHours(), step.earliestStart(), step.earliestFinish(), step.slack(),
                            step.critical());
                })
                .toList();
        return new PlanView(plan.totalHours(), rows);
    }

    public List<ActivityLog.Entry> activity(Long projectId) {
        access.require(projectId, Role.VIEWER);
        return activity.latest(projectId, 50);
    }

    private static int remainingHours(PlanTask task) {
        return task.status() == TaskStatus.DONE ? 0 : task.estimateHours();
    }
}
