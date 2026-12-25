package pl.vistula.teamflow.task;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pl.vistula.teamflow.task.TaskDtos.LinkedTask;

/** The graph of tasks: an edge means "task cannot start until blocker is done". */
@Repository
public class DependencyRepository {

    public record Edge(Long taskId, Long dependsOnId) {
    }

    private final JdbcClient jdbc;

    public DependencyRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<LinkedTask> blockersOf(Long taskId) {
        return jdbc.sql("""
                        SELECT b.id, b.title, b.status
                        FROM task_dependencies d JOIN tasks b ON b.id = d.depends_on_id
                        WHERE d.task_id = :task ORDER BY b.id
                        """)
                .param("task", taskId).query(LinkedTask.class).list();
    }

    public List<LinkedTask> blockedBy(Long taskId) {
        return jdbc.sql("""
                        SELECT t.id, t.title, t.status
                        FROM task_dependencies d JOIN tasks t ON t.id = d.task_id
                        WHERE d.depends_on_id = :task ORDER BY t.id
                        """)
                .param("task", taskId).query(LinkedTask.class).list();
    }

    public List<Edge> edges(Long projectId) {
        return jdbc.sql("SELECT task_id, depends_on_id FROM task_dependencies WHERE project_id = :project")
                .param("project", projectId).query(Edge.class).list();
    }

    /**
     * Walks from startId through everything it depends on and checks whether targetId is reachable.
     * UNION (not UNION ALL) drops tasks that were already visited, so the recursion always ends.
     */
    public boolean dependsOn(Long startId, Long targetId) {
        return jdbc.sql("""
                        WITH RECURSIVE reachable (id) AS (
                            SELECT cast(:start AS bigint)
                            UNION
                            SELECT d.depends_on_id
                            FROM task_dependencies d
                            JOIN reachable r ON d.task_id = r.id
                        )
                        SELECT EXISTS (SELECT 1 FROM reachable WHERE id = :target)
                        """)
                .param("start", startId).param("target", targetId)
                .query(Boolean.class).single();
    }

    public void add(Long projectId, Long taskId, Long blockerId) {
        jdbc.sql("""
                        INSERT INTO task_dependencies (project_id, task_id, depends_on_id)
                        VALUES (:project, :task, :blocker) ON CONFLICT DO NOTHING
                        """)
                .param("project", projectId).param("task", taskId).param("blocker", blockerId).update();
    }

    public void remove(Long taskId, Long blockerId) {
        jdbc.sql("DELETE FROM task_dependencies WHERE task_id = :task AND depends_on_id = :blocker")
                .param("task", taskId).param("blocker", blockerId).update();
    }
}
