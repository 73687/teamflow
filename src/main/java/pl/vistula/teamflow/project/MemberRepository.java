package pl.vistula.teamflow.project;

import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pl.vistula.teamflow.project.ProjectDtos.MemberView;
import pl.vistula.teamflow.project.ProjectDtos.ProjectView;

/** SQL for the project_members link table. */
@Repository
public class MemberRepository {

    private final JdbcClient jdbc;

    public MemberRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Role> findRole(Long projectId, Long userId) {
        return jdbc.sql("SELECT role FROM project_members WHERE project_id = :project AND user_id = :user")
                .param("project", projectId).param("user", userId)
                .query(String.class).optional().map(Role::valueOf);
    }

    public List<ProjectView> findProjects(Long userId) {
        return jdbc.sql("""
                        SELECT p.id, p.name, p.description, m.role,
                               count(t.id)                                  AS total_tasks,
                               count(t.id) FILTER (WHERE t.status = 'DONE') AS done_tasks
                        FROM project_members m
                        JOIN projects p ON p.id = m.project_id
                        LEFT JOIN tasks t ON t.project_id = p.id
                        WHERE m.user_id = :user
                        GROUP BY p.id, m.role
                        ORDER BY p.id
                        """)
                .param("user", userId)
                .query(ProjectView.class).list();
    }

    public List<MemberView> findMembers(Long projectId) {
        return jdbc.sql("""
                        SELECT u.id AS user_id, u.display_name, u.email, m.role
                        FROM project_members m
                        JOIN users u ON u.id = m.user_id
                        WHERE m.project_id = :project
                        ORDER BY u.display_name, u.id
                        """)
                .param("project", projectId)
                .query(MemberView.class).list();
    }

    public void add(Long projectId, Long userId, Role role) {
        jdbc.sql("INSERT INTO project_members (project_id, user_id, role) VALUES (:project, :user, :role)")
                .param("project", projectId).param("user", userId).param("role", role.name())
                .update();
    }

    public void changeRole(Long projectId, Long userId, Role role) {
        jdbc.sql("UPDATE project_members SET role = :role WHERE project_id = :project AND user_id = :user")
                .param("project", projectId).param("user", userId).param("role", role.name())
                .update();
    }

    /** Removes the person and frees the tasks they had in this project. */
    public void remove(Long projectId, Long userId) {
        jdbc.sql("""
                        UPDATE tasks SET assignee_id = NULL, version = version + 1
                        WHERE project_id = :project AND assignee_id = :user
                        """)
                .param("project", projectId).param("user", userId).update();
        jdbc.sql("DELETE FROM project_members WHERE project_id = :project AND user_id = :user")
                .param("project", projectId).param("user", userId).update();
    }

    public int countOwners(Long projectId) {
        return jdbc.sql("SELECT count(*) FROM project_members WHERE project_id = :project AND role = 'OWNER'")
                .param("project", projectId).query(Integer.class).single();
    }
}
