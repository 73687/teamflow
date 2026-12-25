package pl.vistula.teamflow.project;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import pl.vistula.teamflow.auth.CurrentUser;
import pl.vistula.teamflow.common.ApiException;

/** The single place that decides who may do what in a project. */
@Component
public class ProjectAccess {

    private final MemberRepository members;
    private final CurrentUser currentUser;

    public ProjectAccess(MemberRepository members, CurrentUser currentUser) {
        this.members = members;
        this.currentUser = currentUser;
    }

    /** Outsiders get 404 (they should not learn that the project exists), weak roles get 403. */
    public Long require(Long projectId, Role required) {
        Long userId = currentUser.id();
        Role role = members.findRole(projectId, userId).orElseThrow(() -> ApiException.notFound("Project"));
        if (!role.atLeast(required)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This action needs the role " + required);
        }
        return userId;
    }
}
