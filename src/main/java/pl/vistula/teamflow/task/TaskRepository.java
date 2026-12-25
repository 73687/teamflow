package pl.vistula.teamflow.task;

import org.springframework.data.jpa.repository.JpaRepository;

/** Saves and deletes single tasks (JPA). Lists and joins are in TaskQueries (SQL). */
public interface TaskRepository extends JpaRepository<Task, Long> {
}
