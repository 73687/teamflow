package pl.vistula.teamflow.project;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ProjectDtos {

    private ProjectDtos() {
    }

    public record ProjectRequest(@NotBlank @Size(max = 100) String name, @Size(max = 1000) String description) {
    }

    public record ProjectView(Long id, String name, String description, Role role, long totalTasks, long doneTasks) {
    }

    public record MemberRequest(@NotBlank @Email String email, @NotNull Role role) {
    }

    public record RoleRequest(@NotNull Role role) {
    }

    public record MemberView(Long userId, String displayName, String email, Role role) {
    }
}
