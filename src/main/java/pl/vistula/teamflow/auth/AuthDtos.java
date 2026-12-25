package pl.vistula.teamflow.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 160) String email,
            @NotBlank @Size(max = 80) String displayName,
            @NotBlank @Size(min = 8, max = 72) String password) {
    }

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {
    }

    public record UserView(Long id, String email, String displayName, boolean guest) {

        static UserView of(User user) {
            return new UserView(user.getId(), user.getEmail(), user.getDisplayName(), user.isGuest());
        }
    }

    public record AuthResponse(String token, UserView user) {
    }
}
