package pl.vistula.teamflow.task;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "tasks")
public class Task {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long projectId;
    private String title;
    private String description;
    @Enumerated(EnumType.STRING)
    private TaskStatus status = TaskStatus.TODO;
    @Enumerated(EnumType.STRING)
    private TaskPriority priority;
    private int estimateHours;
    private LocalDate dueDate;
    private Long assigneeId;
    /** Grows with every update. Hibernate refuses to save a row that changed in the meantime. */
    @Version
    private long version;
    private Instant createdAt = Instant.now();
    private Instant completedAt;

    protected Task() {
        // required by JPA
    }

    public Task(Long projectId) {
        this.projectId = projectId;
    }

    public void update(String title, String description, TaskPriority priority, int estimateHours,
            LocalDate dueDate, Long assigneeId) {
        this.title = title.trim();
        this.description = description == null ? "" : description.trim();
        this.priority = priority;
        this.estimateHours = estimateHours;
        this.dueDate = dueDate;
        this.assigneeId = assigneeId;
    }

    public void moveTo(TaskStatus newStatus) {
        this.status = newStatus;
        this.completedAt = newStatus == TaskStatus.DONE ? Instant.now() : null;
    }

    public Long getId() {
        return id;
    }

    public Long getProjectId() {
        return projectId;
    }

    public String getTitle() {
        return title;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public long getVersion() {
        return version;
    }
}
