package pl.vistula.teamflow.auth;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Fills the project of a guest with a small, realistic example. Dates are relative to today. */
@Component
class DemoData {

    private final JdbcClient jdbc;

    DemoData(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    void createFor(User guest) {
        long project = jdbc.sql("""
                        INSERT INTO projects (name, description, created_by)
                        VALUES ('Online bookshop', 'Launch the first version of the shop', :user) RETURNING id
                        """)
                .param("user", guest.getId()).query(Long.class).single();
        jdbc.sql("INSERT INTO project_members (project_id, user_id, role) VALUES (:project, :user, 'OWNER')")
                .param("project", project).param("user", guest.getId()).update();

        long schema = task(project, guest, "Design the database schema", "DONE", "HIGH", 6, -20, 24, 19);
        long wireframes = task(project, guest, "Draw page wireframes", "DONE", "MEDIUM", 5, -14, 23, 13);
        long catalogue = task(project, guest, "Build the book catalogue API", "DONE", "HIGH", 12, -6, 18, 5);
        long pages = task(project, guest, "Create catalogue pages", "IN_PROGRESS", "HIGH", 10, 2, 12, null);
        long cart = task(project, guest, "Add the shopping cart", "TODO", "HIGH", 14, 6, 10, null);
        long payment = task(project, guest, "Connect sandbox payments", "TODO", "MEDIUM", 16, 12, 10, null);
        long texts = task(project, null, "Write delivery and returns pages", "TODO", "LOW", 3, -1, 9, null);
        long testing = task(project, null, "Test the whole purchase", "TODO", "MEDIUM", 8, 15, 6, null);
        long launch = task(project, guest, "Launch the shop", "TODO", "HIGH", 2, 18, 6, null);

        dependency(project, catalogue, schema);
        dependency(project, pages, catalogue);
        dependency(project, pages, wireframes);
        dependency(project, cart, pages);
        dependency(project, payment, cart);
        dependency(project, testing, payment);
        dependency(project, launch, testing);
        dependency(project, launch, texts);

        jdbc.sql("INSERT INTO comments (task_id, author_id, body) VALUES (:task, :user, :body)")
                .param("task", pages).param("user", guest.getId())
                .param("body", "The list page is ready, the book page is next.").update();
        jdbc.sql("INSERT INTO activity_log (project_id, user_id, message) VALUES (:project, :user, :message)")
                .param("project", project).param("user", guest.getId())
                .param("message", "created the project").update();
    }

    private long task(long project, User assignee, String title, String status, String priority, int hours,
            int dueInDays, int createdDaysAgo, Integer completedDaysAgo) {
        return jdbc.sql("""
                        INSERT INTO tasks (project_id, title, status, priority, estimate_hours, assignee_id,
                                           due_date, created_at, completed_at)
                        VALUES (:project, :title, :status, :priority, :hours, :assignee,
                                current_date + cast(:due AS int),
                                now() - make_interval(days => cast(:created AS int)),
                                now() - make_interval(days => cast(:completed AS int)))
                        RETURNING id
                        """)
                .param("project", project).param("title", title).param("status", status)
                .param("priority", priority).param("hours", hours)
                .param("assignee", assignee == null ? null : assignee.getId(), java.sql.Types.BIGINT)
                .param("due", dueInDays).param("created", createdDaysAgo)
                .param("completed", completedDaysAgo, java.sql.Types.INTEGER)
                .query(Long.class).single();
    }

    private void dependency(long project, long task, long blocker) {
        jdbc.sql("INSERT INTO task_dependencies (project_id, task_id, depends_on_id) VALUES (:p, :t, :b)")
                .param("p", project).param("t", task).param("b", blocker).update();
    }
}
