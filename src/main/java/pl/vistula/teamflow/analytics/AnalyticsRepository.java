package pl.vistula.teamflow.analytics;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pl.vistula.teamflow.task.TaskStatus;

/** Reports are calculated by PostgreSQL, not in Java. */
@Repository
public class AnalyticsRepository {

    public record Summary(long total, long todo, long inProgress, long done, long overdue, long remainingHours) {
    }

    public record Workload(Long userId, String name, long openTasks, long openHours, BigDecimal sharePercent) {
    }

    public record Week(LocalDate weekStart, long created, long completed, long openAtEnd) {
    }

    public record PlanTask(Long id, String title, TaskStatus status, int estimateHours, String assigneeName) {
    }

    private final JdbcClient jdbc;

    public AnalyticsRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** FILTER counts several groups in a single pass over the table. */
    public Summary summary(Long projectId) {
        return jdbc.sql("""
                        SELECT count(*)                                         AS total,
                               count(*) FILTER (WHERE status = 'TODO')          AS todo,
                               count(*) FILTER (WHERE status = 'IN_PROGRESS')   AS in_progress,
                               count(*) FILTER (WHERE status = 'DONE')          AS done,
                               count(*) FILTER (WHERE status <> 'DONE' AND due_date < current_date) AS overdue,
                               coalesce(sum(estimate_hours) FILTER (WHERE status <> 'DONE'), 0) AS remaining_hours
                        FROM tasks WHERE project_id = :project
                        """)
                .param("project", projectId).query(Summary.class).single();
    }

    /** The window function sum(...) OVER () adds up all rows, which gives everyone's share of the work. */
    public List<Workload> workload(Long projectId) {
        return jdbc.sql("""
                        WITH per_person AS (
                            SELECT t.assignee_id, count(*) AS open_tasks, sum(t.estimate_hours) AS open_hours
                            FROM tasks t
                            WHERE t.project_id = :project AND t.status <> 'DONE'
                            GROUP BY t.assignee_id
                        )
                        SELECT p.assignee_id AS user_id, coalesce(u.display_name, 'Unassigned') AS name,
                               p.open_tasks, p.open_hours,
                               round(100.0 * p.open_hours / sum(p.open_hours) OVER (), 1) AS share_percent
                        FROM per_person p
                        LEFT JOIN users u ON u.id = p.assignee_id
                        ORDER BY p.open_hours DESC, name
                        """)
                .param("project", projectId).query(Workload.class).list();
    }

    /** generate_series makes a row for every week, so weeks without any work are shown as zero. */
    public List<Week> weeks(Long projectId) {
        return jdbc.sql("""
                        WITH weeks AS (
                            SELECT generate_series(date_trunc('week', now()) - interval '7 weeks',
                                                   date_trunc('week', now()), interval '1 week') AS start
                        )
                        SELECT cast(w.start AS date) AS week_start,
                               count(t.id) FILTER (WHERE t.created_at >= w.start)   AS created,
                               count(t.id) FILTER (WHERE t.completed_at >= w.start
                                                     AND t.completed_at < w.start + interval '1 week') AS completed,
                               count(t.id) FILTER (WHERE t.completed_at IS NULL
                                                      OR t.completed_at >= w.start + interval '1 week') AS open_at_end
                        FROM weeks w
                        LEFT JOIN tasks t ON t.project_id = :project
                                         AND t.created_at < w.start + interval '1 week'
                        GROUP BY w.start
                        ORDER BY w.start
                        """)
                .param("project", projectId).query(Week.class).list();
    }

    public List<PlanTask> planTasks(Long projectId) {
        return jdbc.sql("""
                        SELECT t.id, t.title, t.status, t.estimate_hours, u.display_name AS assignee_name
                        FROM tasks t LEFT JOIN users u ON u.id = t.assignee_id
                        WHERE t.project_id = :project ORDER BY t.id
                        """)
                .param("project", projectId).query(PlanTask.class).list();
    }
}
