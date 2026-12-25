package pl.vistula.teamflow.activity;

import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** History of a project. An entry is written in the same transaction as the change it describes. */
@Repository
public class ActivityLog {

    public record Entry(Long id, String userName, String message, Instant createdAt) {
    }

    private final JdbcClient jdbc;

    public ActivityLog(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void add(Long projectId, Long userId, String message) {
        jdbc.sql("INSERT INTO activity_log (project_id, user_id, message) VALUES (:project, :user, :message)")
                .param("project", projectId).param("user", userId).param("message", message)
                .update();
    }

    public List<Entry> latest(Long projectId, int limit) {
        return jdbc.sql("""
                        SELECT a.id, coalesce(u.display_name, 'Deleted user') AS user_name, a.message, a.created_at
                        FROM activity_log a
                        LEFT JOIN users u ON u.id = a.user_id
                        WHERE a.project_id = :project
                        ORDER BY a.id DESC
                        LIMIT :limit
                        """)
                .param("project", projectId).param("limit", limit)
                .query(Entry.class).list();
    }
}
