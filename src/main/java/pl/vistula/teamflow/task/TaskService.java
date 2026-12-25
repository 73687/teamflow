package pl.vistula.teamflow.task;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.vistula.teamflow.activity.ActivityLog;
import pl.vistula.teamflow.common.ApiException;
import pl.vistula.teamflow.project.MemberRepository;
import pl.vistula.teamflow.project.ProjectAccess;
import pl.vistula.teamflow.project.ProjectRepository;
import pl.vistula.teamflow.project.Role;
import pl.vistula.teamflow.task.TaskDtos.CommentView;
import pl.vistula.teamflow.task.TaskDtos.LinkedTask;
import pl.vistula.teamflow.task.TaskDtos.StatusRequest;
import pl.vistula.teamflow.task.TaskDtos.TaskDetails;
import pl.vistula.teamflow.task.TaskDtos.TaskFilter;
import pl.vistula.teamflow.task.TaskDtos.TaskPage;
import pl.vistula.teamflow.task.TaskDtos.TaskRequest;

@Service
@Transactional
public class TaskService {

    private final TaskRepository tasks;
    private final TaskQueries queries;
    private final DependencyRepository dependencies;
    private final CommentRepository comments;
    private final ProjectRepository projects;
    private final MemberRepository members;
    private final ProjectAccess access;
    private final ActivityLog activity;

    public TaskService(TaskRepository tasks, TaskQueries queries, DependencyRepository dependencies,
            CommentRepository comments, ProjectRepository projects, MemberRepository members,
            ProjectAccess access, ActivityLog activity) {
        this.tasks = tasks;
        this.queries = queries;
        this.dependencies = dependencies;
        this.comments = comments;
        this.projects = projects;
        this.members = members;
        this.access = access;
        this.activity = activity;
    }

    @Transactional(readOnly = true)
    public TaskPage search(Long projectId, TaskFilter filter, int page, int size) {
        access.require(projectId, Role.VIEWER);
        return queries.search(projectId, filter, page, size);
    }

    @Transactional(readOnly = true)
    public TaskDetails get(Long taskId) {
        find(taskId, Role.VIEWER);
        return details(taskId);
    }

    public TaskDetails create(Long projectId, TaskRequest request) {
        Long userId = access.require(projectId, Role.MEMBER);
        Task task = new Task(projectId);
        apply(task, request);
        tasks.saveAndFlush(task);
        activity.add(projectId, userId, "created \"" + task.getTitle() + "\"");
        return details(task.getId());
    }

    public TaskDetails update(Long taskId, TaskRequest request) {
        Task task = find(taskId, Role.MEMBER);
        if (request.version() == null) {
            throw ApiException.badRequest("version is required");
        }
        checkVersion(task, request.version());
        apply(task, request);
        tasks.saveAndFlush(task);
        log(task, "edited \"" + task.getTitle() + "\"");
        return details(taskId);
    }

    public TaskDetails changeStatus(Long taskId, StatusRequest request) {
        Task task = findAndLockProject(taskId);
        checkVersion(task, request.version());
        TaskStatus target = request.status();
        if (task.getStatus() == target) {
            return details(taskId);
        }
        if (target != TaskStatus.TODO) {
            requireFinished(dependencies.blockersOf(taskId));
        }
        if (task.getStatus() == TaskStatus.DONE) {
            requireNotStarted(dependencies.blockedBy(taskId));
        }
        task.moveTo(target);
        tasks.saveAndFlush(task);
        log(task, "moved \"" + task.getTitle() + "\" to " + target.name().replace('_', ' ').toLowerCase());
        return details(taskId);
    }

    public void delete(Long taskId) {
        Task task = findAndLockProject(taskId);
        tasks.delete(task);
        tasks.flush();
        log(task, "deleted \"" + task.getTitle() + "\"");
    }

    public TaskDetails addDependency(Long taskId, Long blockerId) {
        Task task = findAndLockProject(taskId);
        Task blocker = tasks.findById(blockerId)
                .filter(b -> b.getProjectId().equals(task.getProjectId()))
                .orElseThrow(() -> ApiException.notFound("Blocking task"));
        if (dependencies.dependsOn(blockerId, taskId)) {
            throw ApiException.conflict("This would create a circle: the tasks would wait for each other forever");
        }
        if (task.getStatus() != TaskStatus.TODO && blocker.getStatus() != TaskStatus.DONE) {
            throw ApiException.conflict("The task has already started, so it cannot wait for an unfinished one");
        }
        dependencies.add(task.getProjectId(), taskId, blockerId);
        log(task, "made \"" + task.getTitle() + "\" wait for \"" + blocker.getTitle() + "\"");
        return details(taskId);
    }

    public TaskDetails removeDependency(Long taskId, Long blockerId) {
        findAndLockProject(taskId);
        dependencies.remove(taskId, blockerId);
        return details(taskId);
    }

    @Transactional(readOnly = true)
    public List<CommentView> comments(Long taskId) {
        find(taskId, Role.VIEWER);
        return comments.findByTask(taskId);
    }

    public List<CommentView> addComment(Long taskId, String body) {
        Task task = find(taskId, Role.MEMBER);
        comments.add(taskId, access.require(task.getProjectId(), Role.MEMBER), body.trim());
        return comments.findByTask(taskId);
    }

    public void deleteComment(Long taskId, Long commentId) {
        Task task = find(taskId, Role.MEMBER);
        if (!comments.delete(taskId, commentId, access.require(task.getProjectId(), Role.MEMBER))) {
            throw ApiException.notFound("Your comment");
        }
    }

    // ---- helpers ----

    private Task find(Long taskId, Role role) {
        Task task = tasks.findById(taskId).orElseThrow(() -> ApiException.notFound("Task"));
        access.require(task.getProjectId(), role);
        return task;
    }

    /** Status and dependency rules look at several tasks, so changes in one project go one at a time. */
    private Task findAndLockProject(Long taskId) {
        Long projectId = queries.find(taskId).orElseThrow(() -> ApiException.notFound("Task")).projectId();
        access.require(projectId, Role.MEMBER);
        projects.lockById(projectId).orElseThrow(() -> ApiException.notFound("Project"));
        // Read the task only after the lock: now nobody else can change it under our feet.
        return tasks.findById(taskId).orElseThrow(() -> ApiException.notFound("Task"));
    }

    private void apply(Task task, TaskRequest request) {
        if (request.assigneeId() != null) {
            members.findRole(task.getProjectId(), request.assigneeId())
                    .filter(role -> role.atLeast(Role.MEMBER))
                    .orElseThrow(() -> ApiException.badRequest("The assignee must be a member of the project"));
        }
        task.update(request.title(), request.description(), request.priority(), request.estimateHours(),
                request.dueDate(), request.assigneeId());
    }

    private static void checkVersion(Task task, long version) {
        if (task.getVersion() != version) {
            throw ApiException.conflict("Someone else changed this task. Reload it and try again.");
        }
    }

    private static void requireFinished(List<LinkedTask> blockers) {
        blockers.stream().filter(b -> b.status() != TaskStatus.DONE).findFirst().ifPresent(b -> {
            throw ApiException.conflict("Finish \"" + b.title() + "\" first");
        });
    }

    private static void requireNotStarted(List<LinkedTask> dependents) {
        dependents.stream().filter(d -> d.status() != TaskStatus.TODO).findFirst().ifPresent(d -> {
            throw ApiException.conflict("Cannot reopen: \"" + d.title() + "\" has already started");
        });
    }

    private TaskDetails details(Long taskId) {
        return new TaskDetails(queries.find(taskId).orElseThrow(() -> ApiException.notFound("Task")),
                dependencies.blockersOf(taskId), dependencies.blockedBy(taskId));
    }

    private void log(Task task, String message) {
        String text = message.length() > 400 ? message.substring(0, 400) : message;
        activity.add(task.getProjectId(), access.require(task.getProjectId(), Role.MEMBER), text);
    }
}
