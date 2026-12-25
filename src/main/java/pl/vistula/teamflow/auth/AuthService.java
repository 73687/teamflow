package pl.vistula.teamflow.auth;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.vistula.teamflow.auth.AuthDtos.AuthResponse;
import pl.vistula.teamflow.auth.AuthDtos.LoginRequest;
import pl.vistula.teamflow.auth.AuthDtos.RegisterRequest;
import pl.vistula.teamflow.auth.AuthDtos.UserView;
import pl.vistula.teamflow.common.ApiException;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwtEncoder;
    private final DemoData demoData;
    private final Duration tokenLifetime;
    private final int maxGuests;
    private final int keepDays;

    public AuthService(UserRepository users, PasswordEncoder passwords, JwtEncoder jwtEncoder, DemoData demoData,
            @Value("${app.jwt.lifetime}") Duration tokenLifetime,
            @Value("${app.demo.max-guests}") int maxGuests,
            @Value("${app.demo.keep-days}") int keepDays) {
        this.users = users;
        this.passwords = passwords;
        this.jwtEncoder = jwtEncoder;
        this.demoData = demoData;
        this.tokenLifetime = tokenLifetime;
        this.maxGuests = maxGuests;
        this.keepDays = keepDays;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalize(request.email());
        // BCrypt reads only 72 bytes, and a non-English letter takes more than one.
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.badRequest("The password is too long");
        }
        if (users.existsByEmail(email)) {
            throw ApiException.conflict("An account with this email already exists");
        }
        User user = users.save(new User(email, request.displayName().trim(),
                passwords.encode(request.password()), false));
        return respond(user);
    }

    public AuthResponse login(LoginRequest request) {
        // One message for both cases, so the answer does not reveal which emails are registered.
        return users.findByEmail(normalize(request.email()))
                .filter(user -> passwords.matches(request.password(), user.getPasswordHash()))
                .map(this::respond)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Wrong email or password"));
    }

    /** Creates a private guest account with sample data, so a visitor can try the app without a password. */
    @Transactional
    public AuthResponse startDemo() {
        users.deleteGuestsCreatedBefore(Instant.now().minus(Duration.ofDays(keepDays)));
        if (users.countByGuestTrue() >= maxGuests) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many demo accounts. Please register instead.");
        }
        String key = UUID.randomUUID().toString();
        User guest = users.save(new User("guest-" + key + "@demo.invalid", "Demo user",
                passwords.encode(UUID.randomUUID().toString()), true));
        demoData.createFor(guest);
        return respond(guest);
    }

    private AuthResponse respond(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(tokenLifetime))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new AuthResponse(token, UserView.of(user));
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
