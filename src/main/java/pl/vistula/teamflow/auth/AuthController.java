package pl.vistula.teamflow.auth;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pl.vistula.teamflow.auth.AuthDtos.AuthResponse;
import pl.vistula.teamflow.auth.AuthDtos.LoginRequest;
import pl.vistula.teamflow.auth.AuthDtos.RegisterRequest;
import pl.vistula.teamflow.auth.AuthDtos.UserView;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "1. Authentication")
public class AuthController {

    private final AuthService auth;
    private final CurrentUser currentUser;

    public AuthController(AuthService auth, CurrentUser currentUser) {
        this.auth = auth;
        this.currentUser = currentUser;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirements
    AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return auth.register(request);
    }

    @PostMapping("/login")
    @SecurityRequirements
    AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return auth.login(request);
    }

    @PostMapping("/demo")
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirements
    AuthResponse demo() {
        return auth.startDemo();
    }

    @GetMapping("/me")
    UserView me() {
        return UserView.of(currentUser.get());
    }
}
