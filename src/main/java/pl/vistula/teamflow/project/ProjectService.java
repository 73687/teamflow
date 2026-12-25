package pl.vistula.teamflow.project;

import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.vistula.teamflow.activity.ActivityLog;
import pl.vistula.teamflow.auth.CurrentUser;
import pl.vistula.teamflow.auth.User;
import pl.vistula.teamflow.auth.UserRepository;
import pl.vistula.teamflow.common.ApiException;
import pl.vistula.teamflow.project.ProjectDtos.MemberRequest;
import pl.vistula.teamflow.project.ProjectDtos.MemberView;
import pl.vistula.teamflow.project.ProjectDtos.ProjectRequest;
import pl.vistula.teamflow.project.ProjectDtos.ProjectView;

@Service
@Transactional
public class ProjectService {

    private final ProjectRepository projects;
    private final MemberRepository members;
    private final UserRepository users;
    private final ProjectAccess access;
    private final CurrentUser currentUser;
    private final ActivityLog activity;

    public ProjectService(ProjectRepository projects, MemberRepository members, UserRepository users,
            ProjectAccess access, CurrentUser currentUser, ActivityLog activity) {
        this.projects = projects;
        this.members = members;
        this.users = users;
        this.access = access;
        this.currentUser = currentUser;
        this.activity = activity;
    }

    @Transactional(readOnly = true)
    public List<ProjectView> list() {
        return members.findProjects(currentUser.id());
    }

    @Transactional(readOnly = true)
    public ProjectView get(Long id) {
        return list().stream().filter(p -> p.id().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.notFound("Project"));
    }

    public ProjectView create(ProjectRequest request) {
        Long userId = currentUser.get().getId();
        Project project = projects.saveAndFlush(new Project(request.name(), request.description(), userId));
        members.add(project.getId(), userId, Role.OWNER);
        activity.add(project.getId(), userId, "created the project");
        return get(project.getId());
    }

    public ProjectView update(Long id, ProjectRequest request) {
        Long userId = access.require(id, Role.OWNER);
        Project project = projects.findById(id).orElseThrow(() -> ApiException.notFound("Project"));
        project.update(request.name(), request.description());
        projects.saveAndFlush(project);
        activity.add(id, userId, "changed the project details");
        return get(id);
    }

    public void delete(Long id) {
        access.require(id, Role.OWNER);
        projects.deleteById(id);
    }

    @Transactional(readOnly = true)
    public List<MemberView> members(Long projectId) {
        access.require(projectId, Role.VIEWER);
        return members.findMembers(projectId);
    }

    public List<MemberView> addMember(Long projectId, MemberRequest request) {
        Long userId = access.require(projectId, Role.OWNER);
        User user = users.findByEmail(request.email().trim().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "Nobody is registered with this email. Ask them to create an account first."));
        if (members.findRole(projectId, user.getId()).isPresent()) {
            throw ApiException.conflict("This person is already in the project");
        }
        members.add(projectId, user.getId(), request.role());
        activity.add(projectId, userId, "added " + user.getDisplayName() + " as " + request.role());
        return members.findMembers(projectId);
    }

    public List<MemberView> changeRole(Long projectId, Long memberId, Role role) {
        Long userId = access.require(projectId, Role.OWNER);
        lock(projectId);
        Role current = roleOf(projectId, memberId);
        if (current == Role.OWNER && role != Role.OWNER) {
            requireAnotherOwner(projectId);
        }
        members.changeRole(projectId, memberId, role);
        activity.add(projectId, userId, "changed a member's role from " + current + " to " + role);
        return members.findMembers(projectId);
    }

    /** An owner can remove anybody; everybody can leave on their own. */
    public void removeMember(Long projectId, Long memberId) {
        boolean leaving = memberId.equals(currentUser.id());
        Long userId = access.require(projectId, leaving ? Role.VIEWER : Role.OWNER);
        lock(projectId);
        if (roleOf(projectId, memberId) == Role.OWNER) {
            requireAnotherOwner(projectId);
        }
        members.remove(projectId, memberId);
        activity.add(projectId, userId, leaving ? "left the project" : "removed a member");
    }

    private void lock(Long projectId) {
        projects.lockById(projectId).orElseThrow(() -> ApiException.notFound("Project"));
    }

    private Role roleOf(Long projectId, Long memberId) {
        return members.findRole(projectId, memberId).orElseThrow(() -> ApiException.notFound("Member"));
    }

    private void requireAnotherOwner(Long projectId) {
        if (members.countOwners(projectId) < 2) {
            throw ApiException.conflict("A project must keep at least one owner");
        }
    }
}
