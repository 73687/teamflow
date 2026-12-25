package pl.vistula.teamflow.project;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ProjectRepository extends JpaRepository<Project, Long> {

    /**
     * SELECT ... FOR UPDATE: a second transaction waits here until the first one ends.
     * Used where a rule spans several rows (dependencies, last owner), so two
     * simultaneous requests cannot both pass the check and break the rule together.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Project p where p.id = :id")
    Optional<Project> lockById(Long id);
}
