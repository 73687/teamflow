package pl.vistula.teamflow.auth;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    long countByGuestTrue();

    /** Projects of the removed guests disappear too (ON DELETE CASCADE). */
    @Modifying
    @Query("delete from User u where u.guest = true and u.createdAt < :limit")
    int deleteGuestsCreatedBefore(Instant limit);
}
