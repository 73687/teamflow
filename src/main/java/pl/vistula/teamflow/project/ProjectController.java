package pl.vistula.teamflow.project;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pl.vistula.teamflow.project.ProjectDtos.MemberRequest;
import pl.vistula.teamflow.project.ProjectDtos.MemberView;
import pl.vistula.teamflow.project.ProjectDtos.ProjectRequest;
import pl.vistula.teamflow.project.ProjectDtos.ProjectView;
import pl.vistula.teamflow.project.ProjectDtos.RoleRequest;

@RestController
@RequestMapping("/api/projects")
@Tag(name = "2. Projects and members")
public class ProjectController {

    private final ProjectService projects;

    public ProjectController(ProjectService projects) {
        this.projects = projects;
    }

    @GetMapping
    List<ProjectView> list() {
        return projects.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ProjectView create(@Valid @RequestBody ProjectRequest request) {
        return projects.create(request);
    }

    @GetMapping("/{id}")
    ProjectView get(@PathVariable Long id) {
        return projects.get(id);
    }

    @PutMapping("/{id}")
    ProjectView update(@PathVariable Long id, @Valid @RequestBody ProjectRequest request) {
        return projects.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable Long id) {
        projects.delete(id);
    }

    @GetMapping("/{id}/members")
    List<MemberView> members(@PathVariable Long id) {
        return projects.members(id);
    }

    @PostMapping("/{id}/members")
    @ResponseStatus(HttpStatus.CREATED)
    List<MemberView> addMember(@PathVariable Long id, @Valid @RequestBody MemberRequest request) {
        return projects.addMember(id, request);
    }

    @PutMapping("/{id}/members/{userId}")
    List<MemberView> changeRole(@PathVariable Long id, @PathVariable Long userId,
            @Valid @RequestBody RoleRequest request) {
        return projects.changeRole(id, userId, request.role());
    }

    @DeleteMapping("/{id}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeMember(@PathVariable Long id, @PathVariable Long userId) {
        projects.removeMember(id, userId);
    }
}
