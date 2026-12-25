package pl.vistula.teamflow.auth;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String email;
    private String displayName;
    private String passwordHash;
    private boolean guest;
    private Instant createdAt = Instant.now();

    protected User() {
        // required by JPA
    }

    public User(String email, String displayName, String passwordHash, boolean guest) {
        this.email = email;
        this.displayName = displayName;
        this.passwordHash = passwordHash;
        this.guest = guest;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public boolean isGuest() {
        return guest;
    }
}
