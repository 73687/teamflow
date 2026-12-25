package pl.vistula.teamflow.task;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pl.vistula.teamflow.task.TaskDtos.CommentRequest;
import pl.vistula.teamflow.task.TaskDtos.CommentView;
import pl.vistula.teamflow.task.TaskDtos.StatusRequest;
import pl.vistula.teamflow.task.TaskDtos.TaskDetails;
import pl.vistula.teamflow.task.TaskDtos.TaskFilter;
import pl.vistula.teamflow.task.TaskDtos.TaskPage;
import pl.vistula.teamflow.task.TaskDtos.TaskRequest;

@RestController
@RequestMapping("/api")
@Tag(name = "3. Tasks")
public class TaskController {

    private final TaskService tasks;

    public TaskController(TaskService tasks) {
        this.tasks = tasks;
    }

    @GetMapping("/projects/{projectId}/tasks")
    TaskPage search(@PathVariable Long projectId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(required = false) Long assigneeId,
            @RequestParam(required = false) Boolean overdue,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100000) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return tasks.search(projectId, new TaskFilter(status, priority, assigneeId, overdue, q), page, size);
    }

    @PostMapping("/projects/{projectId}/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    TaskDetails create(@PathVariable Long projectId, @Valid @RequestBody TaskRequest request) {
        return tasks.create(projectId, request);
    }

    @GetMapping("/tasks/{id}")
    TaskDetails get(@PathVariable Long id) {
        return tasks.get(id);
    }

    @PutMapping("/tasks/{id}")
    TaskDetails update(@PathVariable Long id, @Valid @RequestBody TaskRequest request) {
        return tasks.update(id, request);
    }

    @PatchMapping("/tasks/{id}/status")
    TaskDetails changeStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        return tasks.changeStatus(id, request);
    }

    @DeleteMapping("/tasks/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable Long id) {
        tasks.delete(id);
    }

    @PutMapping("/tasks/{id}/dependencies/{blockerId}")
    TaskDetails addDependency(@PathVariable Long id, @PathVariable Long blockerId) {
        return tasks.addDependency(id, blockerId);
    }

    @DeleteMapping("/tasks/{id}/dependencies/{blockerId}")
    TaskDetails removeDependency(@PathVariable Long id, @PathVariable Long blockerId) {
        return tasks.removeDependency(id, blockerId);
    }

    @GetMapping("/tasks/{id}/comments")
    List<CommentView> comments(@PathVariable Long id) {
        return tasks.comments(id);
    }

    @PostMapping("/tasks/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    List<CommentView> addComment(@PathVariable Long id, @Valid @RequestBody CommentRequest request) {
        return tasks.addComment(id, request.body());
    }

    @DeleteMapping("/tasks/{id}/comments/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteComment(@PathVariable Long id, @PathVariable Long commentId) {
        tasks.deleteComment(id, commentId);
    }
}
