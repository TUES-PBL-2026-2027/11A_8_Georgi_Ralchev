package bg.tues.miniex.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/** Регистрация, вход и изход. */
public final class AuthService {

    private static final Duration SESSION_LENGTH = Duration.ofDays(7);
    private static final int TOKEN_BYTES = 32;
    private static final int SHORTEST_PASSWORD = 8;
    // BCrypt гледа само първите 72 байта. По-дълга парола би била отрязана тихо.
    private static final int LONGEST_PASSWORD_BYTES = 72;

    private final UserRepository users;
    private final SessionRepository sessions;
    private final PasswordHasher hasher;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final String hashOfNobody;

    public AuthService(UserRepository users, SessionRepository sessions, PasswordHasher hasher, Clock clock) {
        this.users = users;
        this.sessions = sessions;
        this.hasher = hasher;
        this.clock = clock;
        this.hashOfNobody = hasher.hash("nobody has this password");
    }

    public User register(String email, String password, String displayName) {
        String name = displayName.strip();
        if (!email.strip().matches("[^@\\s]+@[^@\\s]+") || email.length() > 254) {
            throw new IllegalArgumentException("invalid email");
        }
        if (name.isEmpty() || name.length() > 40) {
            throw new IllegalArgumentException("display name must have 1 to 40 characters");
        }
        if (password.length() < SHORTEST_PASSWORD
                || password.getBytes(StandardCharsets.UTF_8).length > LONGEST_PASSWORD_BYTES) {
            throw new IllegalArgumentException("password must have at least 8 characters and at most 72 bytes");
        }
        return users.add(email.strip(), hasher.hash(password), name)
                .orElseThrow(() -> new RefusedException(Refusal.EMAIL_TAKEN));
    }

    public Login login(String email, String password) {
        Optional<UserRepository.StoredUser> stored = users.findByEmail(email.strip());
        // Проверяваме парола и при непознат имейл. Иначе по-бързият отговор би издал кои имейли са регистрирани.
        boolean matches = hasher.matches(password, stored.map(UserRepository.StoredUser::passwordHash)
                .orElse(hashOfNobody));
        if (stored.isEmpty() || !matches) {
            throw new RefusedException(Refusal.WRONG_EMAIL_OR_PASSWORD);
        }
        String token = newToken();
        Instant now = clock.instant();
        User user = stored.get().user();
        sessions.add(hashOf(token), user.id(), now, now.plus(SESSION_LENGTH));
        return new Login(user, token, SESSION_LENGTH);
    }

    public Optional<User> userOf(String token) {
        return sessions.findUser(hashOf(token), clock.instant());
    }

    public void logout(String token) {
        sessions.remove(hashOf(token));
    }

    private String newToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hashOf(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("every Java has SHA-256", e);
        }
    }

    /** @param token тайната, с която браузърът доказва кой е; дава се само веднъж */
    public record Login(User user, String token, Duration validFor) {
    }
}
