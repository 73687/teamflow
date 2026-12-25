package pl.vistula.teamflow.project;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "projects")
public class Project {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String description;
    private Long createdBy;
    private Instant createdAt = Instant.now();

    protected Project() {
        // required by JPA
    }

    public Project(String name, String description, Long createdBy) {
        this.createdBy = createdBy;
        update(name, description);
    }

    public void update(String name, String description) {
        this.name = name.trim();
        this.description = description == null ? "" : description.trim();
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }
}
