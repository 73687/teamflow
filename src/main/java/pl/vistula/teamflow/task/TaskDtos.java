package pl.vistula.teamflow.task;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class TaskDtos {

    private TaskDtos() {
    }

    /** version is ignored when a task is created and required when it is updated. */
    public record TaskRequest(
            @NotBlank @Size(max = 160) String title,
            @Size(max = 4000) String description,
            @NotNull TaskPriority priority,
            @NotNull @Min(1) @Max(500) Integer estimateHours,
            LocalDate dueDate,
            Long assigneeId,
            Long version) {
    }

    public record StatusRequest(@NotNull TaskStatus status, @NotNull Long version) {
    }

    public record TaskView(Long id, Long projectId, String title, String description, TaskStatus status,
            TaskPriority priority, int estimateHours, LocalDate dueDate, boolean overdue, Long assigneeId,
            String assigneeName, int openBlockers, int commentCount, long version, Instant createdAt,
            Instant completedAt) {
    }

    public record TaskFilter(TaskStatus status, TaskPriority priority, Long assigneeId, Boolean overdue, String q) {
    }

    public record TaskPage(List<TaskView> items, long total, int page, int size) {
    }

    public record LinkedTask(Long id, String title, TaskStatus status) {
    }

    public record TaskDetails(TaskView task, List<LinkedTask> blockedBy, List<LinkedTask> blocks) {
    }

    public record CommentRequest(@NotBlank @Size(max = 2000) String body) {
    }

    public record CommentView(Long id, Long authorId, String authorName, String body, Instant createdAt) {
    }
}
