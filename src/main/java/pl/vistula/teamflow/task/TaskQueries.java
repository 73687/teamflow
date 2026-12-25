package pl.vistula.teamflow.task;

import java.sql.Types;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;
import pl.vistula.teamflow.task.TaskDtos.TaskFilter;
import pl.vistula.teamflow.task.TaskDtos.TaskPage;
import pl.vistula.teamflow.task.TaskDtos.TaskView;

/** Reads tasks with everything the screen needs in one query (no N+1 problem). */
@Repository
public class TaskQueries {

    private static final String SELECT = """
            SELECT t.id, t.project_id, t.title, t.description, t.status, t.priority, t.estimate_hours, t.due_date,
                   (t.status <> 'DONE' AND coalesce(t.due_date < current_date, FALSE)) AS overdue,
                   t.assignee_id, u.display_name AS assignee_name,
                   (SELECT count(*) FROM task_dependencies d JOIN tasks b ON b.id = d.depends_on_id
                     WHERE d.task_id = t.id AND b.status <> 'DONE') AS open_blockers,
                   (SELECT count(*) FROM comments c WHERE c.task_id = t.id) AS comment_count,
                   t.version, t.created_at, t.completed_at
            FROM tasks t
            LEFT JOIN users u ON u.id = t.assignee_id
            """;

    /** A filter that is NULL is switched off. */
    private static final String WHERE = """
            WHERE t.project_id = :project
              AND (cast(:status AS text) IS NULL OR t.status = :status)
              AND (cast(:priority AS text) IS NULL OR t.priority = :priority)
              AND (cast(:assignee AS bigint) IS NULL OR t.assignee_id = :assignee)
              AND (NOT :overdue OR (t.status <> 'DONE' AND t.due_date < current_date))
              AND (cast(:q AS text) IS NULL
                   OR position(lower(:q) IN lower(t.title || ' ' || t.description)) > 0)
            """;

    private static final String ORDER = """
            ORDER BY CASE t.priority WHEN 'HIGH' THEN 1 WHEN 'MEDIUM' THEN 2 ELSE 3 END,
                     t.due_date NULLS LAST, t.id
            LIMIT :size OFFSET :offset
            """;

    private final JdbcClient jdbc;

    public TaskQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<TaskView> find(Long taskId) {
        return jdbc.sql(SELECT + "WHERE t.id = :id").param("id", taskId).query(TaskView.class).optional();
    }

    public TaskPage search(Long projectId, TaskFilter filter, int page, int size) {
        long total = filtered("SELECT count(*) FROM tasks t " + WHERE, projectId, filter)
                .query(Long.class).single();
        List<TaskView> items = filtered(SELECT + WHERE + ORDER, projectId, filter)
                .param("size", size).param("offset", (long) page * size)
                .query(TaskView.class).list();
        return new TaskPage(items, total, page, size);
    }

    private StatementSpec filtered(String sql, Long projectId, TaskFilter filter) {
        String q = filter.q() == null || filter.q().isBlank() ? null : filter.q().trim();
        return jdbc.sql(sql)
                .param("project", projectId)
                .param("status", filter.status() == null ? null : filter.status().name(), Types.VARCHAR)
                .param("priority", filter.priority() == null ? null : filter.priority().name(), Types.VARCHAR)
                .param("assignee", filter.assigneeId(), Types.BIGINT)
                .param("overdue", Boolean.TRUE.equals(filter.overdue()))
                .param("q", q, Types.VARCHAR);
    }
}
