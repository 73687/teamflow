package pl.vistula.teamflow.task;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pl.vistula.teamflow.task.TaskDtos.CommentView;

@Repository
public class CommentRepository {

    private final JdbcClient jdbc;

    public CommentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<CommentView> findByTask(Long taskId) {
        return jdbc.sql("""
                        SELECT c.id, c.author_id, u.display_name AS author_name, c.body, c.created_at
                        FROM comments c JOIN users u ON u.id = c.author_id
                        WHERE c.task_id = :task ORDER BY c.id
                        """)
                .param("task", taskId).query(CommentView.class).list();
    }

    public void add(Long taskId, Long authorId, String body) {
        jdbc.sql("INSERT INTO comments (task_id, author_id, body) VALUES (:task, :author, :body)")
                .param("task", taskId).param("author", authorId).param("body", body).update();
    }

    /** Only the author can delete a comment. Returns false when there was nothing to delete. */
    public boolean delete(Long taskId, Long commentId, Long authorId) {
        return jdbc.sql("DELETE FROM comments WHERE id = :id AND task_id = :task AND author_id = :author")
                .param("id", commentId).param("task", taskId).param("author", authorId).update() == 1;
    }
}
